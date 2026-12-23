package app.budgettracker.android.ui

import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Receipt
import app.budgettracker.android.data.Receipts
import app.budgettracker.android.data.Report
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

// ---------------------------------------------------------------------------------------------
// Google Drive permission
// ---------------------------------------------------------------------------------------------

/** Gets a Drive token for receipts; the first time on an account it shows Google's "Allow" screen. */
class DriveAccess(private val context: Context, private val askGoogle: suspend (PendingIntent) -> ActivityResult) {
    suspend fun token(): String = try {
        Receipts.token(context)
    } catch (e: Receipts.NeedsPermission) {
        val result = askGoogle(e.intent)
        if (result.resultCode != Activity.RESULT_OK) throw Receipts.Denied()
        Receipts.tokenFromAllowScreen(context, result.data)
    }
}

@Composable
fun rememberDriveAccess(): DriveAccess {
    val context = LocalContext.current.applicationContext
    // the one request waiting for Google's "Allow" screen to answer
    val waiting = remember { arrayOfNulls<CompletableDeferred<ActivityResult>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        waiting[0]?.complete(result)
        waiting[0] = null
    }
    DisposableEffect(Unit) { onDispose { waiting[0]?.cancel(); waiting[0] = null } }
    return remember(launcher) {
        DriveAccess(context) { pending ->
            val answer = CompletableDeferred<ActivityResult>()
            waiting[0]?.cancel()
            waiting[0] = answer
            AppLock.outForPicker = true
            launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
            answer.await()
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The receipts part of the add / edit form
// ---------------------------------------------------------------------------------------------

/**
 * Receipts in an add or edit form. A picked photo is prepared and uploaded straight away, so Save
 * only has to store the Drive ids. Uploads run in the ViewModel's scope, so closing the form can't
 * cut one off halfway; anything uploaded here that no entry ends up keeping is removed again.
 */
@Stable
class ReceiptEditor(
    initial: List<Receipt>,
    private val context: Context,
    private val scope: CoroutineScope,
    private val drive: DriveAccess,
    private val leftover: (List<Receipt>) -> Unit,
) {
    class Item(val key: String, val pdf: Boolean, val prepared: File?, saved: Receipt?) {
        /** set once it is in Drive */
        var saved by mutableStateOf(saved)
        var uploading by mutableStateOf(false)
        var error by mutableStateOf<String?>(null)
    }

    val items = mutableStateListOf<Item>().apply { initial.forEach { add(Item(it.id, it.pdf, null, it)) } }
    private var preparing by mutableIntStateOf(0)
    private val uploadedHere = mutableListOf<Receipt>()
    private var closed = false

    /** true while a receipt is still being prepared or uploaded */
    val busy: Boolean get() = preparing > 0 || items.any { it.uploading }
    /** a receipt that didn't upload is still in the list */
    val hasFailed: Boolean get() = items.any { it.saved == null && !it.uploading }
    val receipts: List<Receipt> get() = items.mapNotNull { it.saved }
    val canAdd: Boolean get() = items.size + preparing < Receipt.MAX_PER_ENTRY

    fun add(pdf: Boolean, onError: (String) -> Unit, prepare: suspend () -> File) {
        preparing += 1
        scope.launch {
            var file: File? = null
            try {
                file = prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                onError(Receipts.describe(t))
            } finally {
                preparing -= 1
            }
            val ready = file ?: return@launch
            if (closed) { ready.delete(); return@launch }
            val item = Item(UUID.randomUUID().toString(), pdf, ready, null)
            items.add(item)
            upload(item)
        }
    }

    fun upload(item: Item) {
        val file = item.prepared ?: return
        if (item.uploading || item.saved != null || !file.exists()) return
        item.uploading = true
        item.error = null
        scope.launch {
            try {
                val token = drive.token()
                val id = Receipts.upload(token, file, item.pdf)
                val r = Receipt(id, item.pdf)
                Receipts.keepAsCached(context, file, r)
                uploadedHere.add(r)
                item.saved = r
                if (closed) leftover(listOf(r))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                item.error = Receipts.describe(t)
                if (t is Receipts.DriveError) Report.problem("upload receipt", t)
            } finally {
                item.uploading = false
            }
        }
    }

    fun remove(item: Item) {
        items.remove(item)
        if (item.saved == null && !item.uploading) item.prepared?.delete()
    }

    /** The form closed (saved or not). Uploads the entry didn't keep are cleaned up by the ViewModel. */
    fun close() {
        if (closed) return
        closed = true
        items.filter { it.saved == null && !it.uploading }.forEach { it.prepared?.delete() }
        leftover(uploadedHere.toList())
    }
}

/** One [ReceiptEditor] per open form; [key] starts a fresh one (e.g. the entry being edited). */
@Composable
fun rememberReceiptEditor(vm: BudgetViewModel, initial: List<Receipt>, key: Any?): ReceiptEditor {
    val context = LocalContext.current.applicationContext
    val drive = rememberDriveAccess()
    val editor = remember(key) { ReceiptEditor(initial, context, vm.viewModelScope, drive) { vm.cleanupReceipts(it) } }
    DisposableEffect(editor) { onDispose { editor.close() } }
    return editor
}

/** "Receipts": thumbnails of what's attached, plus Add (take a photo, choose a photo, or a PDF). */
@Composable
fun ReceiptsField(editor: ReceiptEditor, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    // shown right here (a snackbar would be hidden behind the form)
    var problem by remember { mutableStateOf<String?>(null) }
    val onMessage: (String) -> Unit = { problem = it }
    var viewing by remember { mutableStateOf<Receipt?>(null) }
    // where the camera is writing; kept across a rotation while the camera app is open
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val shot = cameraPath?.let(::File)
        cameraPath = null
        if (ok && shot != null && shot.length() > 0) {
            editor.add(pdf = false, onError = onMessage) {
                try { Receipts.prepareImage(context, Uri.fromFile(shot)) } finally { shot.delete() }
            }
        } else shot?.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) editor.add(pdf = false, onError = onMessage) { Receipts.prepareImage(context, uri) }
    }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) editor.add(pdf = true, onError = onMessage) { Receipts.preparePdf(context, uri) }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SettingIcon(Icons24.RECEIPT, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text("Receipts", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Kept in your Google Drive", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (editor.canAdd) Box {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable(onClickLabel = "Add a receipt") { menu = true }.semantics { contentDescription = "Add a receipt" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (editor.busy && editor.items.none { it.uploading }) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        PathIcon(Icons24.PLUS, MaterialTheme.colorScheme.primary, 22.dp, 2.2f)
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Take a photo") }, onClick = {
                        menu = false
                        problem = null
                        val shot = Receipts.newCameraFile(context)
                        try {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shot)
                            cameraPath = shot.path
                            AppLock.outForPicker = true
                            camera.launch(uri)
                        } catch (e: ActivityNotFoundException) {
                            cameraPath = null; shot.delete(); onMessage("No camera app found")
                        } catch (e: IllegalArgumentException) {
                            cameraPath = null; shot.delete(); onMessage("Couldn’t open the camera")
                        }
                    })
                    DropdownMenuItem(text = { Text("Choose a photo") }, onClick = {
                        menu = false
                        problem = null
                        AppLock.outForPicker = true
                        runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            .onFailure { onMessage("Couldn’t open your photos") }
                    })
                    DropdownMenuItem(text = { Text("Choose a PDF") }, onClick = {
                        menu = false
                        problem = null
                        AppLock.outForPicker = true
                        runCatching { document.launch(arrayOf("application/pdf")) }
                            .onFailure { onMessage("Couldn’t open your files") }
                    })
                }
            }
        }
        if (editor.items.isNotEmpty()) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            editor.items.forEach { item ->
                key(item.key) {
                    ReceiptThumb(
                        item,
                        onOpen = {
                            val saved = item.saved
                            when {
                                saved != null -> viewing = saved
                                !item.uploading -> editor.upload(item)
                            }
                        },
                        onRemove = { editor.remove(item) },
                    )
                }
            }
        }
        val failed = editor.items.firstOrNull { it.error != null && it.saved == null && !it.uploading }
        val shown = failed?.let { "${it.error} · tap it to try again" } ?: problem
        if (shown != null) Text(shown, Modifier.padding(top = 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    }

    viewing?.let { r -> ReceiptViewer(r) { viewing = null } }
}

/** A small preview of one receipt, with a remove button. */
@Composable
private fun ReceiptThumb(item: ReceiptEditor.Item, onOpen: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val saved = item.saved
    val px = with(LocalDensity.current) { 72.dp.roundToPx() }
    val picture by produceState<ImageBitmap?>(null, saved?.id, item.prepared) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = saved?.let { Receipts.cached(context, it) }?.takeIf { it.length() > 0 }
                    ?: item.prepared?.takeIf { it.length() > 0 }
                    ?: saved?.let { r -> Receipts.tokenIfAllowed(context)?.let { Receipts.download(context, it, r) } }
                when {
                    file == null -> null
                    item.pdf -> Receipts.renderPdfPage(file, 0, px * 2)?.asImageBitmap()
                    else -> Receipts.decodeForScreen(file, px * 3)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    Box(Modifier.size(72.dp)) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            val p = picture
            if (p != null) Image(p, contentDescription = "Receipt", Modifier.size(72.dp), contentScale = ContentScale.Crop)
            else PathIcon(Icons24.RECEIPT, MaterialTheme.colorScheme.onSurfaceVariant, 26.dp, 1.8f)
            if (item.pdf) Text(
                "PDF", Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
                fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
            )
            if (item.uploading) Box(Modifier.size(72.dp).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.5.dp)
            } else if (item.saved == null) Box(
                Modifier.size(72.dp).background(MaterialTheme.colorScheme.error.copy(alpha = 0.55f)), contentAlignment = Alignment.Center,
            ) { Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
        // remove
        Box(
            Modifier.align(Alignment.TopEnd).padding(3.dp).size(22.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { Text("✕", fontSize = 11.sp, color = Color.White) }
    }
}

// ---------------------------------------------------------------------------------------------
// Full-screen viewer
// ---------------------------------------------------------------------------------------------

private sealed interface Loaded {
    data object Loading : Loaded
    class Ready(val file: File) : Loaded
    class Failed(val message: String) : Loaded
}

/** Shows one receipt full screen: pinch or double-tap to zoom a photo; a PDF's pages scroll. Share sends a copy. */
@Composable
fun ReceiptViewer(receipt: Receipt, onClose: () -> Unit) {
    val context = LocalContext.current
    val drive = rememberDriveAccess()
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<Loaded>(Loaded.Loading, receipt.id, attempt) {
        value = Loaded.Loading
        value = try {
            val have = Receipts.cached(context, receipt)
            Loaded.Ready(if (have.length() > 0) have else Receipts.download(context, drive.token(), receipt))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is Receipts.DriveError && t.code != 404) Report.problem("open receipt", t)
            Loaded.Failed(Receipts.describe(t))
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (val s = state) {
                is Loaded.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                is Loaded.Failed -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.message, color = Color.White, fontSize = 15.sp)
                    TextButton(onClick = { attempt += 1 }) { Text("Try again", color = Color.White) }
                }
                is Loaded.Ready -> if (receipt.pdf) PdfPages(s.file) else ZoomablePicture(s.file)
            }
            // top bar
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onClose) { Text("✕  Close", color = Color.White) }
                Box(Modifier.weight(1f))
                val ready = state as? Loaded.Ready
                if (ready != null) {
                    if (receipt.pdf) TextButton(onClick = { openElsewhere(context, ready.file, receipt.pdf) }) { Text("Open", color = Color.White) }
                    TextButton(onClick = { share(context, ready.file, receipt.pdf) }) { Text("Share", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePicture(file: File) {
    val maxSide = 4096
    val picture by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { Receipts.decodeForScreen(file, maxSide)?.asImageBitmap() }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset, s: Float): Offset {
        val mx = box.width * (s - 1f) / 2f
        val my = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    Box(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { tap ->
                    if (scale > 1.05f) { scale = 1f; offset = Offset.Zero } else {
                        scale = 3f
                        // zoom in toward where the finger tapped
                        offset = clamp(Offset((box.width / 2f - tap.x) * 2f, (box.height / 2f - tap.y) * 2f), 3f)
                    }
                })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val s = (scale * zoom).coerceIn(1f, 8f)
                    scale = s
                    offset = if (s <= 1f) Offset.Zero else clamp(offset + pan, s)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val p = picture
        if (p == null) CircularProgressIndicator(color = Color.White)
        else Image(
            p, contentDescription = "Receipt",
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
            contentScale = ContentScale.Fit,
        )
    }
}

/** Every page of a PDF, one under the other, drawn at twice the screen width so small print stays sharp. */
@Composable
private fun PdfPages(file: File) {
    val density = LocalDensity.current
    val widthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val pages by produceState(-1, file) { value = withContext(Dispatchers.IO) { Receipts.pdfPageCount(file) } }
    // pages are drawn one at a time
    val drawing = remember { Mutex() }
    when {
        pages < 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
        pages == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Can’t show this PDF here. Tap Open.", color = Color.White)
        }
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 56.dp, bottom = 24.dp, start = 8.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(pages.coerceAtMost(50)) { i ->
                val page by produceState<ImageBitmap?>(null, file, i) {
                    value = drawing.withLock { withContext(Dispatchers.IO) { Receipts.renderPdfPage(file, i, widthPx * 2)?.asImageBitmap() } }
                }
                val p = page
                if (p == null) Box(Modifier.fillMaxWidth().height(400.dp).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                } else Image(
                    p, contentDescription = "Page ${i + 1}",
                    Modifier.fillMaxWidth().aspectRatio(p.width.toFloat() / p.height.coerceAtLeast(1)),
                    contentScale = ContentScale.FillWidth,
                )
            }
        }
    }
}

private fun contentUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun share(context: Context, file: File, pdf: Boolean) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND)
            .setType(if (pdf) "application/pdf" else "image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, contentUri(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share receipt"))
    }
}

private fun openElsewhere(context: Context, file: File, pdf: Boolean) {
    runCatching {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(contentUri(context, file), if (pdf) "application/pdf" else "image/jpeg")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(view, "Open receipt"))
    }
}
