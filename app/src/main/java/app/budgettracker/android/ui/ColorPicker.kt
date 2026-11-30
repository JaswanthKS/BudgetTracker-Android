package app.budgettracker.android.ui

import app.budgettracker.android.data.money
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val QUICK = listOf(
    0xFFFF5252, 0xFFFF8A3D, 0xFFF5B83D, 0xFF7BD88F, 0xFF4DD0E1,
    0xFF4DA3FF, 0xFF8B7CFF, 0xFFC77DFF, 0xFFFF5FA2, 0xFFB0BEC5,
).map { Color(it) }

private val HUES = (0..6).map { Color.hsv((it * 60f).coerceAtMost(359.9f), 1f, 1f) }

/**
 * Bottom sheet for picking any accent color: a saturation/brightness pad, a hue bar, quick swatches
 * and a live preview of how buttons and progress bars will look with it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccentPickerSheet(initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }

    val raw = Color.hsv(hue.coerceIn(0f, 359.9f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val dark = isDarkAppearance()
    val use = shadesFor(raw).let { if (dark) it.dark else it.light }
    val shown by animateColorAsState(use, tween(140), label = "preview")
    val onShown = if (shown.luminance() > 0.42f) Color(0xFF111111) else Color.White

    fun setFrom(c: Color) {
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
        hue = hsv[0]; sat = hsv[1]; value = hsv[2]
    }
    fun close(then: () -> Unit) = scope.launch { sheetState.hide() }.invokeOnCompletion { then() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            // ---------- header with live swatch ----------
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(shown))
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text("Custom accent", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "#%06X".format(use.toArgb() and 0xFFFFFF),
                        fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            // ---------- saturation / brightness pad ----------
            SatValPad(hue, sat, value, raw) { s, v -> sat = s; value = v }
            Spacer(Modifier.height(18.dp))

            // ---------- hue bar ----------
            HueBar(hue) { hue = it }
            Spacer(Modifier.height(18.dp))

            // ---------- quick swatches ----------
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                QUICK.forEach { c ->
                    val selected = shadesFor(c).let { if (dark) it.dark else it.light }.toArgb() == use.toArgb()
                    val grow by animateFloatAsState(if (selected) 1.15f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "swatch")
                    Box(
                        Modifier.size(26.dp).scale(grow).clip(CircleShape).background(c)
                            .border(if (selected) 2.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { setFrom(c) },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            // ---------- live preview ----------
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background).padding(14.dp),
            ) {
                Column {
                    Text("Preview", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(shown).padding(horizontal = 18.dp, vertical = 9.dp),
                        ) { Text("Add", color = onShown, fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, shown, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) { Text("Coffee ${money(4.5)}", color = shown, fontSize = 14.sp) }
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { 0.64f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = shown, trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {}, gapSize = 0.dp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("${money(357.9)} left this month", fontSize = 13.sp, color = shown)
                }
            }
            if (use.toArgb() != raw.toArgb()) {
                Text(
                    "Adjusted slightly so it stays readable in ${if (dark) "dark" else "light"} mode.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.height(20.dp))

            // ---------- actions ----------
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { close(onDismiss) }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Cancel") }
                Button(
                    onClick = { close { onPick(raw) } },
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = shown, contentColor = onShown),
                ) { Text("Use this color", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Drag or tap anywhere: left→right is saturation, top→bottom is brightness. */
@Composable
private fun SatValPad(hue: Float, sat: Float, value: Float, current: Color, onChange: (Float, Float) -> Unit) {
    fun at(o: Offset, size: IntSize) = onChange(
        (o.x / size.width).coerceIn(0f, 1f),
        1f - (o.y / size.height).coerceIn(0f, 1f),
    )
    val pure = Color.hsv(hue.coerceIn(0f, 359.9f), 1f, 1f)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures { at(it, size) } }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { at(it, size) }) { change, _ -> change.consume(); at(change.position, size) }
            },
    ) {
        drawRect(pure)
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val c = Offset(sat * size.width, (1f - value) * size.height)
        drawCircle(Color.Black.copy(alpha = 0.25f), 15.dp.toPx(), c, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White, 13.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        drawCircle(current, 11.dp.toPx(), c)
    }
}

/** Rainbow bar; drag or tap to set the hue. */
@Composable
private fun HueBar(hue: Float, onChange: (Float) -> Unit) {
    fun at(x: Float, w: Int) = onChange((x / w).coerceIn(0f, 1f) * 359.9f)
    Canvas(
        Modifier.fillMaxWidth().height(30.dp)
            .pointerInput(Unit) { detectTapGestures { at(it.x, size.width) } }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { at(it.x, size.width) }) { change, _ -> change.consume(); at(change.position.x, size.width) }
            },
    ) {
        val r = size.height / 2
        drawRoundRect(Brush.horizontalGradient(HUES), cornerRadius = CornerRadius(r, r))
        val x = (hue / 359.9f).coerceIn(0f, 1f) * (size.width - 2 * r) + r
        val c = Offset(x, r)
        drawCircle(Color.Black.copy(alpha = 0.25f), r + 2.dp.toPx(), c, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White, r, c)
        drawCircle(Color.hsv(hue.coerceIn(0f, 359.9f), 1f, 1f), r - 4.dp.toPx(), c)
    }
}
