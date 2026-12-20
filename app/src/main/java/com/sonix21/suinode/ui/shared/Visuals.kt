package com.sonix21.suinode.ui.shared

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import com.sonix21.suinode.ui.glass.LocalGlass
import com.sonix21.suinode.core.Fmt
import kotlin.math.roundToInt
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.cos
import kotlin.math.sin

/** Half-donut gauge like the panel's Gauge tile. */
@Composable
fun Gauge(percent: Float, label: String, subLabel: String, color: Color, modifier: Modifier = Modifier) {
    val track = if (color == Color.Unspecified) Color.Gray else color.copy(alpha = 0.18f)
    Canvas(modifier.height(74.dp).fillMaxWidth()) {
        val strokeW = 15f
        val r = size.minDimension / 2f - strokeW / 2f
        val c = Offset(size.width / 2f, size.height - 6.dp.toPx() / 2f + strokeW)
        drawArc(
            color = track,
            startAngle = 180f, sweepAngle = 180f, useCenter = false,
            style = Stroke(strokeW, cap = StrokeCap.Round),
            topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
        )
        drawArc(
            brush = Brush.linearGradient(listOf(color.copy(alpha = 0.75f), color)),
            startAngle = 180f,
            sweepAngle = (percent.coerceIn(0f, 100f) / 100f) * 180f,
            useCenter = false,
            style = Stroke(strokeW, cap = StrokeCap.Round),
            topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
        )
    }
}

/** Values are samples, not cumulative counters. A tap inspects all series at one time. */
@Composable
fun LineChart(
    series: List<Pair<List<Float>, Color>>,
    modifier: Modifier = Modifier,
    maxOverride: Float? = null,
    labels: List<String>,
    unit: String,
    times: List<Long> = emptyList(),
) {
    val g = LocalGlass.current
    val count = series.minOfOrNull { it.first.size } ?: 0
    if (count == 0) {
        Text("Waiting for samples…", color = g.textFaint, fontSize = 12.sp)
        return
    }
    val lines = series.map { (values, color) ->
        values.takeLast(count).map { if (it.isFinite()) it.coerceAtLeast(0f) else 0f } to color
    }
    val peak = lines.maxOf { it.first.maxOrNull() ?: 0f }
    val top = maxOverride ?: peak.takeIf { it > 0 } ?: 1f
    var inspected by remember(times.lastOrNull(), count, unit) { mutableIntStateOf(-1) }
    val index = if (inspected < 0) count - 1 else inspected.coerceIn(0, count - 1)
    fun format(v: Float) = when (unit) {
        "bytes" -> Fmt.size(v.toLong())
        "rate" -> Fmt.size(v.toLong()) + "/s"
        else -> java.lang.String.format(java.util.Locale.US, "%.1f%s", v, unit)
    }
    fun time(i: Int) = times.takeLast(count).getOrNull(i)?.let {
        java.text.SimpleDateFormat(if (times.last() - times.first() >= 86400) "MMM d HH:mm" else "HH:mm:ss",
            java.util.Locale.getDefault()).format(java.util.Date(it * 1000))
    } ?: "Sample ${i + 1}"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(top, top / 2, 0f).forEach { Text(format(it), color = g.textFaint, fontSize = 10.sp, maxLines = 1) }
            }
            Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp).pointerInput(count) {
                detectTapGestures { point ->
                    val n = ((count - 1) * (point.x / size.width.coerceAtLeast(1))).roundToInt().coerceIn(0,count - 1)
                    inspected = if (inspected == n) -1 else n
                }
            }) {
                val dx = size.width / (count - 1).coerceAtLeast(1)
                for (i in 0..4) {
                    val y = size.height * i / 4
                    drawLine(g.textFaint.copy(alpha = .22f), Offset(0f,y), Offset(size.width,y), 1.dp.toPx())
                }
                drawLine(g.textFaint, Offset(index*dx,0f), Offset(index*dx,size.height))
                lines.forEach { (values, color) ->
                    fun pt(i: Int) = Offset(i * dx, size.height * (1f - (values[i] / top).coerceIn(0f,1f)))
                    val path = Path().apply {
                        moveTo(0f,pt(0).y)
                        for (i in 1 until count) lineTo(pt(i).x,pt(i).y)
                    }
                    drawPath(path, color, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round))
                    path.lineTo(size.width,size.height); path.lineTo(0f,size.height); path.close()
                    if (count > 1) drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha=.18f), Color.Transparent)))
                    drawCircle(color, 3.dp.toPx(), pt(index))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(0), color = g.textFaint, fontSize = 10.sp)
            if (count > 1) Text(time(count - 1), color = g.textFaint, fontSize = 10.sp)
        }
        Text(if (inspected < 0) "Latest · Tap chart to inspect" else time(index), color = g.textDim, fontSize = 11.sp)
        lines.forEachIndexed { n, (values, color) ->
            Text("${labels[n]}  ${format(values[index])}  ·  Peak ${format(values.maxOrNull() ?: 0f)}", color = color, fontSize = 12.sp)
        }
    }
}

object Qr {
    fun bitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        require(matrix.width == sizePx && matrix.height == sizePx)
        val pixels = IntArray(sizePx * sizePx) { index ->
            if (matrix.get(index % sizePx, index / sizePx)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }
}

@Composable
fun QrImage(content: String, sizeDp: Dp = 240.dp, modifier: Modifier = Modifier) {
    val bmp = remember(content) { runCatching { Qr.bitmap(content) }.getOrNull() }
    Box(modifier) {
        if (bmp != null) {
            Image(bitmap = bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(sizeDp))
        } else Text("This code is too large to display.", color = LocalGlass.current.warn)
    }
}
