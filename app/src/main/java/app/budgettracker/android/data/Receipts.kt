package app.budgettracker.android.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Receipt pictures, kept just for reference.
 *
 * They live in a hidden app folder in the person's OWN Google Drive ("appDataFolder"): free, private
 * to them, counted against their Drive storage, and there on every phone signed in to the same account.
 * The app only asks for the drive.appdata permission, so it can't see any of their other Drive files.
 * The entry in Firestore stores only the file's id.
 *
 * Photos are kept at full resolution, saved as JPEG at quality 90 (light compression: small print
 * stays sharp, the file is roughly half of what the camera wrote). PDFs are kept exactly as they are.
 * A copy is kept in the app's cache on each phone so a receipt opens instantly after the first time.
 */
object Receipts {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val FILES = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    const val JPEG_QUALITY = 90
    const val MAX_PDF_BYTES = 25L * 1024 * 1024

    /** Google needs the person to tap "Allow" once (per account) before the app can use its Drive folder. */
    class NeedsPermission(val intent: PendingIntent) : Exception("Drive permission needed")

    /** The person said no to Google's "Allow" screen, or Google gave no token. */
    class Denied : Exception("Drive access not allowed")

    /** Drive answered with an error status. */
    class DriveError(val code: Int, val body: String) : IOException("Drive error $code")

    // ---------- files on this phone ----------

    fun dir(context: Context): File = File(context.cacheDir, "receipts").apply { mkdirs() }

    /** Where this receipt's copy lives on this phone (it may not be downloaded yet). */
    fun cached(context: Context, r: Receipt): File = File(dir(context), r.id + if (r.pdf) ".pdf" else ".jpg")

    /** A new empty file for the camera to write into. */
    fun newCameraFile(context: Context): File = File(dir(context), "camera-${UUID.randomUUID()}.jpg")

    /** After an upload: the prepared file becomes the cached copy, so it never needs downloading here. */
    fun keepAsCached(context: Context, prepared: File, r: Receipt) {
        val dest = cached(context, r)
        if (!prepared.renameTo(dest)) {
            runCatching { prepared.copyTo(dest, overwrite = true) }
            prepared.delete()
        }
    }

    /** Removes every receipt copy from this phone (sign-out). The Drive copies stay. */
    fun clearCache(context: Context) {
        runCatching { File(context.cacheDir, "receipts").deleteRecursively() }
    }

    // ---------- preparing what was picked ----------

    /**
     * Turns a photo (camera or gallery) into a JPEG at full resolution, turned upright, at quality 90.
     * The original's hidden details (like where it was taken) aren't copied.
     * Only a very large photo (e.g. a 50 MP shot) that wouldn't fit in the app's memory is halved.
     */
    suspend fun prepareImage(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (cr.openInputStream(uri) ?: throw IOException("Can't open the picture")).use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) throw IOException("That file isn't a picture")
        val orientation = runCatching {
            cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        // full size unless two copies (decode + turn upright) wouldn't fit comfortably in memory
        val budget = Runtime.getRuntime().maxMemory() * 0.45
        var sample = 1
        while ((w.toLong() / sample) * (h.toLong() / sample) * 4L * 2L > budget && sample < 16) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = (cr.openInputStream(uri) ?: throw IOException("Can't open the picture")).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("Can't read the picture")
        orientationMatrix(orientation)?.let { m ->
            val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (turned !== bmp) bmp.recycle()
            bmp = turned
        }
        // a see-through PNG would turn black in a JPEG: put it on white first
        if (bmp.hasAlpha()) {
            val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
            bmp.recycle()
            bmp = flat
        }
        val out = File(dir(context), "new-${UUID.randomUUID()}.jpg")
        try {
            out.outputStream().buffered().use { stream ->
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) throw IOException("Couldn't save the picture")
            }
        } catch (e: Exception) {
            out.delete(); throw e
        } finally {
            bmp.recycle()
        }
        out
    }

    /** Copies a picked PDF (e.g. an emailed receipt) as it is. */
    suspend fun preparePdf(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val out = File(dir(context), "new-${UUID.randomUUID()}.pdf")
        try {
            (context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open the file")).use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_PDF_BYTES) throw TooBig()
                        output.write(buf, 0, n)
                    }
                }
            }
            val head = out.inputStream().use { s -> ByteArray(5).also { s.read(it) } }
            if (String(head, Charsets.US_ASCII) != "%PDF-") throw IOException("That file isn't a PDF")
            out
        } catch (e: Exception) {
            out.delete(); throw e
        }
    }

    class TooBig : IOException("File too big")

    private fun orientationMatrix(o: Int): Matrix? {
        val m = Matrix()
        when (o) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return null
        }
        return m
    }

    /** A picture sized for the screen (never larger than [maxSide] pixels on its long side). */
    fun decodeForScreen(file: File, maxSide: Int): Bitmap? = runCatching {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0 || b.outHeight <= 0) return@runCatching null
        var s = 1
        while (maxOf(b.outWidth, b.outHeight) / s > maxSide) s *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()

    /** How many pages a PDF has (0 if it can't be read). */
    fun pdfPageCount(file: File): Int = runCatching {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val r = PdfRenderer(pfd)
            try { r.pageCount } finally { r.close() }
        } finally {
            runCatching { pfd.close() }
        }
    }.getOrDefault(0)

    /** One PDF page drawn on white, [widthPx] wide. */
    fun renderPdfPage(file: File, index: Int, widthPx: Int): Bitmap? = runCatching {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val r = PdfRenderer(pfd)
            try {
                if (index !in 0 until r.pageCount) return@runCatching null
                val page = r.openPage(index)
                try {
                    val w = widthPx.coerceIn(1, 2400)
                    val h = (w.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(1, 6000)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                } finally {
                    page.close()
                }
            } finally {
                r.close()
            }
        } finally {
            runCatching { pfd.close() }
        }
    }.getOrNull()

    // ---------- Google permission ----------

    private fun request(withAccount: Boolean): AuthorizationRequest {
        val b = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
        // use the same Google account the person signed in with, so receipts go to the right Drive
        val email = Firebase.auth.currentUser?.email
        if (withAccount && !email.isNullOrBlank()) b.setAccount(Account(email, "com.google"))
        return b.build()
    }

    /**
     * A short-lived Drive token. Throws [NeedsPermission] when the person still has to tap "Allow"
     * (the first time on each account); Google remembers it after that.
     */
    suspend fun token(context: Context): String {
        val client = Identity.getAuthorizationClient(context)
        val result = try {
            client.authorize(request(withAccount = true)).await()
        } catch (e: Exception) {
            // the signed-in account wasn't usable for some reason: let Google pick
            client.authorize(request(withAccount = false)).await()
        }
        if (result.hasResolution()) throw NeedsPermission(result.pendingIntent ?: throw Denied())
        return result.accessToken ?: throw Denied()
    }

    /** The token from Google's "Allow" screen, after the person answered it. */
    fun tokenFromAllowScreen(context: Context, data: Intent?): String {
        val intent = data ?: throw Denied()
        return Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent).accessToken ?: throw Denied()
    }

    /** A token only if the person already allowed Drive; never shows anything. */
    suspend fun tokenIfAllowed(context: Context): String? = try {
        token(context)
    } catch (e: NeedsPermission) {
        null
    } catch (e: Denied) {
        null
    }

    // ---------- Drive ----------

    private fun open(url: String, token: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("Authorization", "Bearer $token")
            connectTimeout = 20_000
            readTimeout = 60_000
        }

    private fun ensureOk(c: HttpURLConnection) {
        val code = c.responseCode
        if (code !in 200..299) {
            val body = runCatching { c.errorStream?.bufferedReader()?.use { it.readText().take(2000) } }.getOrNull().orEmpty()
            throw DriveError(code, body)
        }
    }

    /** Uploads [file] to the hidden app folder and returns its Drive id. Resumable upload, so big files are fine. */
    suspend fun upload(token: String, file: File, pdf: Boolean): String = withContext(Dispatchers.IO) {
        val mime = if (pdf) "application/pdf" else "image/jpeg"
        val meta = JSONObject()
            .put("name", "receipt-${System.currentTimeMillis()}.${if (pdf) "pdf" else "jpg"}")
            .put("parents", JSONArray().put("appDataFolder"))
            .put("mimeType", mime)
            .toString().toByteArray(Charsets.UTF_8)
        val start = open("$UPLOAD?uploadType=resumable&fields=id", token, "POST").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", mime)
            setRequestProperty("X-Upload-Content-Length", file.length().toString())
            setFixedLengthStreamingMode(meta.size)
        }
        val session = try {
            start.outputStream.use { it.write(meta) }
            ensureOk(start)
            start.getHeaderField("Location") ?: throw IOException("Drive gave no upload address")
        } finally {
            start.disconnect()
        }
        val put = open(session, token, "PUT").apply {
            doOutput = true
            setRequestProperty("Content-Type", mime)
            setFixedLengthStreamingMode(file.length())
        }
        try {
            put.outputStream.use { out -> file.inputStream().use { it.copyTo(out, 64 * 1024) } }
            ensureOk(put)
            JSONObject(put.inputStream.bufferedReader().use { it.readText() }).getString("id")
        } finally {
            put.disconnect()
        }
    }

    /** Downloads a receipt into this phone's cache (if it isn't there yet) and returns the file. */
    suspend fun download(context: Context, token: String, r: Receipt): File = withContext(Dispatchers.IO) {
        val dest = cached(context, r)
        if (dest.length() > 0) return@withContext dest
        val c = open("$FILES/${r.id}?alt=media", token, "GET")
        val part = File(dest.path + ".part")
        try {
            ensureOk(c)
            c.inputStream.use { input -> part.outputStream().use { input.copyTo(it, 64 * 1024) } }
            if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
            dest
        } finally {
            part.delete()
            c.disconnect()
        }
    }

    /** Deletes one receipt from Drive. Already gone counts as done. */
    suspend fun delete(token: String, id: String) {
        val code = withContext(Dispatchers.IO) {
            val c = open("$FILES/$id", token, "DELETE")
            try { c.responseCode } finally { c.disconnect() }
        }
        if (code != 404 && code !in 200..299) throw DriveError(code, "")
    }

    /** Best effort, never shows anything: deletes these receipts from Drive and from this phone. */
    suspend fun deleteQuietly(context: Context, list: List<Receipt>) {
        list.forEach { runCatching { cached(context, it).delete() } }
        val token = runCatching { tokenIfAllowed(context) }.getOrNull() ?: return
        list.forEach { r -> runCatching { delete(token, r.id) }.onFailure { Report.problem("delete receipt", it) } }
    }

    /** Deletes every receipt in the person's hidden app folder (used when they delete their account). */
    suspend fun deleteAll(context: Context) {
        clearCache(context)
        val token = tokenIfAllowed(context) ?: return
        val ids = withContext(Dispatchers.IO) {
            val found = mutableListOf<String>()
            var page: String? = null
            do {
                val fields = URLEncoder.encode("nextPageToken,files(id)", "UTF-8")
                val url = "$FILES?spaces=appDataFolder&pageSize=1000&fields=$fields" +
                    (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
                val c = open(url, token, "GET")
                try {
                    ensureOk(c)
                    val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    val files = j.optJSONArray("files") ?: JSONArray()
                    for (i in 0 until files.length()) files.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(found::add)
                    page = j.optString("nextPageToken").takeIf { it.isNotBlank() }
                } finally {
                    c.disconnect()
                }
            } while (page != null)
            found
        }
        ids.forEach { delete(token, it) }
    }

    /** A short, friendly reason a receipt couldn't be saved or opened. */
    fun describe(t: Throwable): String = when {
        t is Denied -> "Drive access wasn’t allowed"
        t is TooBig -> "That PDF is over 25 MB"
        t is DriveError && t.code == 403 && (t.body.contains("storageQuotaExceeded") || t.body.contains("quotaExceeded") && t.body.contains("storage")) ->
            "Your Google Drive is full"
        t is DriveError && t.code == 403 && (t.body.contains("accessNotConfigured") || t.body.contains("SERVICE_DISABLED")) ->
            "Receipts aren’t switched on for the app yet"
        t is DriveError && t.code == 404 -> "This receipt was deleted from Drive"
        t is DriveError -> "Drive problem (${t.code}). Try again."
        t is java.net.UnknownHostException || t is java.net.SocketTimeoutException || t is java.net.ConnectException ->
            "No connection. Try again."
        t is OutOfMemoryError -> "That picture is too large"
        t is IOException && t.message != null && t !is DriveError -> t.message!!
        else -> "Couldn’t save the receipt. Try again."
    }
}
