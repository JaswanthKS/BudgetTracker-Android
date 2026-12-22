package app.budgettracker.android.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Report
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.buildRewind
import app.budgettracker.android.data.money
import app.budgettracker.android.data.rewindLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Full-screen "Rewind": a month (or the whole year) in a few big numbers, shareable as an image. */
@Composable
fun RewindDialog(items: List<Expense>, onClose: () -> Unit) {
    val today = rememberToday()
    val years = remember(items, today, MonthStart.day) {
        (items.flatMap { e -> LocalDate.parse(e.date).let { listOf(it.year, budgetMonthOf(it).year) } } + today.year).distinct().sortedDescending()
    }
    val now = budgetMonthOf(today)
    var year by remember { mutableIntStateOf(now.year) }
    var month by remember { mutableIntStateOf(now.monthValue) } // 0 = the whole year
    val data = remember(items, year, month, today) { buildRewind(items, year, month, today) }
    val yearMode = month == 0
    val label = rewindLabel(year, month, today)

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val primary = MaterialTheme.colorScheme.primary
    val bg = Brush.verticalGradient(listOf(lerp(primary, Color.Black, 0.30f), lerp(primary, Color.Black, 0.70f)))
    val pill = Color.White.copy(alpha = 0.16f)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Close", Modifier.clip(RoundedCornerShape(50)).background(pill).clickable(onClick = onClose)
                    .padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                var open by remember { mutableStateOf(false) }
                Box {
                    Text("$year ▾", Modifier.clip(RoundedCornerShape(50)).background(pill).clickable { open = true }
                        .padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        years.forEach { y -> DropdownMenuItem(text = { Text("$y") }, onClick = { year = y; open = false }) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text("Share", Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF4DB3FF)).clickable {
                    scope.launch {
                        runCatching {
                            val bmp = layer.toImageBitmap().asAndroidBitmap()
                            val file = withContext(Dispatchers.IO) {
                                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                                File(dir, "rewind_${year}_$month.png").also { f ->
                                    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                }
                            }
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share rewind"))
                        }.onFailure { Report.problem("rewind share", it) }
                    }
                }.padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(
                    Modifier.fillMaxWidth()
                        // the shared image gets its own background; on screen the page's single gradient shows through
                        .drawWithContent {
                            layer.record { drawRect(bg); this@drawWithContent.drawContent() }
                            this@drawWithContent.drawContent()
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        for (mm in 0..12) {
                            val sel = mm == month
                            Text(
                                if (mm == 0) "Year" else Month.of(mm).getDisplayName(TextStyle.SHORT, Locale.US),
                                Modifier.clickable { month = mm }.padding(vertical = 6.dp),
                                color = if (sel) Color.White else Color.White.copy(alpha = 0.6f),
                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium, fontSize = 16.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(if (yearMode) "$year in Review" else "Budget Rewind", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    if (data.count == 0) {
                        Spacer(Modifier.height(12.dp))
                        Text(if (yearMode || MonthStart.day == 1) "Nothing spent in $label." else "Nothing spent, $label.", color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text("You spent", color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp)
                        Text(money(data.total), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (yearMode) "across ${data.count} entries" else if (MonthStart.day == 1) "in $label" else label, color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp)
                        data.change?.let { pct ->
                            Spacer(Modifier.height(10.dp))
                            Text(
                                when { pct == 0 -> "Same as ${data.prevName}"; pct > 0 -> "▲ $pct% vs ${data.prevName}"; else -> "▼ ${-pct}% vs ${data.prevName}" },
                                Modifier.clip(RoundedCornerShape(50)).background(pill).padding(horizontal = 12.dp, vertical = 5.dp),
                                color = Color.White, fontSize = 13.sp,
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        data.stats.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                                row.forEach { (k, v) ->
                                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(k, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(v, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }

                        val bars = data.bars
                        if (bars != null) {
                            Text(if (MonthStart.day == 1) "Spending by month" else "Spending by calendar month", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            val max = (bars.maxOrNull() ?: 0.0).coerceAtLeast(0.01)
                            Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                bars.forEach { v ->
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                                        Box(
                                            Modifier.fillMaxWidth().fillMaxHeight((v / max).toFloat().coerceIn(0.03f, 1f))
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color.White.copy(alpha = if (v >= max - 0.001) 1f else 0.5f)),
                                        )
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (m in 1..12) Text(
                                    Month.of(m).getDisplayName(TextStyle.NARROW, Locale.US), Modifier.weight(1f),
                                    color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, textAlign = TextAlign.Center,
                                )
                            }
                        }

                        Text("Where it went", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                            data.cats.forEach { (c, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(catColor(c))) }
                        }
                        Spacer(Modifier.height(10.dp))
                        data.cats.take(5).forEach { (c, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(catColor(c)))
                                Text(c, Modifier.padding(start = 8.dp).weight(1f), color = Color.White, fontSize = 14.sp)
                                Text("${(v / data.total * 100).roundToInt()}%", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
