package com.schneidermayer.reset.tracker

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.RecoveryArea
import kotlin.math.min

internal val categoryIcons = listOf(
    "nicotine", "alcohol", "cannabis", "caffeine", "sugar", "social", "gambling", "custom",
)

internal fun categoryIcon(category: Category): String = categoryIcons[category.ordinal]

internal fun trackerSymbol(icon: String, category: Category): String =
    icon.takeIf { it in categoryIcons } ?: categoryIcon(category)

internal fun areaSymbol(area: RecoveryArea): String = when (area) {
    RecoveryArea.BODY -> "body"
    RecoveryArea.BRAIN -> "brain"
    RecoveryArea.MIND -> "mind"
}

@Composable
fun TrackerGlyph(
    icon: String,
    category: Category,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Glyph(trackerSymbol(icon, category), modifier, tint)
}

@Composable
internal fun Glyph(symbol: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val pen = remember { GlyphPen() }
    Canvas(modifier.size(22.dp)) {
        val side = min(size.width, size.height)
        drawIntoCanvas {
            pen.draw(it.nativeCanvas, symbol, side, tint.toArgb(), (size.width - side) / 2, (size.height - side) / 2)
        }
    }
}

/** White glyph on a transparent bitmap. Widgets tint it for the light and dark theme. */
internal fun glyphBitmap(symbol: String, sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx, sizePx)
    GlyphPen().draw(android.graphics.Canvas(bitmap), symbol, sizePx.toFloat(), android.graphics.Color.WHITE)
    return bitmap
}

/** White progress arc that starts at twelve o'clock. A [fraction] of one draws the full ring. */
internal fun ringBitmap(sizePx: Int, strokePx: Float, fraction: Float): Bitmap {
    val bitmap = createBitmap(sizePx, sizePx)
    val sweep = fraction.coerceIn(0f, 1f) * 360f
    if (sweep <= 0f) return bitmap
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }
    val inset = strokePx / 2
    android.graphics.Canvas(bitmap)
        .drawArc(RectF(inset, inset, sizePx - inset, sizePx - inset), -90f, sweep, false, paint)
    return bitmap
}

/** Draws the 24-unit line icons shared by the app and its widgets. */
internal class GlyphPen {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shape = Path()
    private lateinit var canvas: android.graphics.Canvas
    private var scale = 1f
    private var left = 0f
    private var top = 0f

    fun draw(target: android.graphics.Canvas, symbol: String, side: Float, color: Int, x: Float = 0f, y: Float = 0f) {
        canvas = target
        scale = side / 24f
        left = x
        top = y
        stroke.color = color
        stroke.strokeWidth = 1.65f * scale
        fill.color = color
        when (symbol) {
            "nicotine" -> {
                rect(2.5f, 14.5f, 19f, 4.5f)
                line(7f, 14.5f, 7f, 19f)
                path {
                    move(16.5f, 11f)
                    curve(16.5f, 8f, 12.5f, 8.5f, 12.5f, 5.5f)
                    curve(12.5f, 4.5f, 13f, 3.5f, 14f, 3f)
                }
                path {
                    move(21f, 11f)
                    curve(21f, 8.5f, 18f, 8.5f, 18f, 6.5f)
                }
            }
            "alcohol" -> {
                path {
                    move(5f, 4f); to(19f, 4f); to(18f, 10f)
                    curve(17f, 16f, 7f, 16f, 6f, 10f); to(5f, 4f)
                }
                line(6f, 9f, 18f, 9f)
                line(12f, 15f, 12f, 21f)
                line(8f, 21f, 16f, 21f)
            }
            "cannabis" -> {
                path {
                    move(12f, 18.5f)
                    curve(8f, 20f, 4.5f, 18.5f, 2.5f, 15.5f)
                    curve(5f, 15.2f, 7f, 15.4f, 9f, 16.3f)
                    curve(6f, 14.6f, 4.8f, 11.5f, 4.6f, 7.8f)
                    curve(7.4f, 8.6f, 9.4f, 10.7f, 10.3f, 13.2f)
                    curve(9.3f, 9.5f, 10f, 6.2f, 12f, 3f)
                    curve(14f, 6.2f, 14.7f, 9.5f, 13.7f, 13.2f)
                    curve(14.6f, 10.7f, 16.6f, 8.6f, 19.4f, 7.8f)
                    curve(19.2f, 11.5f, 18f, 14.6f, 15f, 16.3f)
                    curve(17f, 15.4f, 19f, 15.2f, 21.5f, 15.5f)
                    curve(19.5f, 18.5f, 16f, 20f, 12f, 18.5f)
                }
                line(12f, 21.5f, 12f, 16.5f)
            }
            "caffeine" -> {
                path {
                    move(4f, 8f); to(16f, 8f); to(16f, 13f)
                    curve(16f, 19f, 4f, 19f, 4f, 13f); close()
                }
                path { move(16f, 9f); curve(23f, 8f, 22f, 16f, 16f, 14f) }
                line(3f, 21f, 20f, 21f)
                line(8f, 3f, 8f, 5f)
                line(12f, 3f, 12f, 5f)
            }
            "sugar" -> {
                ring(12f, 12f, 4.7f)
                path { move(7.5f, 10.5f); to(3f, 7.5f); to(3f, 16.5f); to(7.5f, 13.5f) }
                path { move(16.5f, 10.5f); to(21f, 7.5f); to(21f, 16.5f); to(16.5f, 13.5f) }
            }
            "social" -> {
                path {
                    move(4f, 5f); to(20f, 5f)
                    curve(21f, 5f, 21f, 5.8f, 21f, 6.5f)
                    to(21f, 15f)
                    curve(21f, 15.8f, 20.5f, 16.5f, 19.5f, 16.5f)
                    to(10f, 16.5f); to(6f, 20f); to(6f, 16.5f); to(4f, 16.5f)
                    curve(3.3f, 16.5f, 3f, 16f, 3f, 15f)
                    to(3f, 6.5f)
                    curve(3f, 5.5f, 3.4f, 5f, 4f, 5f)
                }
                dot(8f, 10.75f, 1f)
                dot(12f, 10.75f, 1f)
                dot(16f, 10.75f, 1f)
            }
            "gambling" -> {
                rect(4f, 4f, 16f, 16f)
                dot(8f, 8f, 1f)
                dot(8f, 16f, 1f)
                dot(12f, 12f, 1f)
                dot(16f, 8f, 1f)
                dot(16f, 16f, 1f)
            }
            "body" -> {
                path {
                    move(12f, 20f)
                    curve(5.5f, 15.5f, 3f, 12f, 3f, 8.8f)
                    curve(3f, 6f, 5.1f, 4.2f, 7.5f, 4.2f)
                    curve(9.4f, 4.2f, 11f, 5.2f, 12f, 6.8f)
                    curve(13f, 5.2f, 14.6f, 4.2f, 16.5f, 4.2f)
                    curve(18.9f, 4.2f, 21f, 6f, 21f, 8.8f)
                    curve(21f, 12f, 18.5f, 15.5f, 12f, 20f)
                }
                path { move(6.2f, 11.5f); to(9.6f, 11.5f); to(11f, 9f); to(13f, 14f); to(14.4f, 11.5f); to(17.8f, 11.5f) }
            }
            "brain" -> {
                path {
                    move(12f, 5.6f)
                    curve(11f, 3.6f, 7.6f, 3.7f, 7.2f, 6.3f)
                    curve(4.6f, 6.5f, 3.6f, 9.4f, 5.2f, 11f)
                    curve(3.4f, 12.6f, 4.2f, 15.7f, 6.8f, 15.9f)
                    curve(7f, 18.8f, 10.8f, 19.6f, 12f, 17.6f)
                    curve(13.2f, 19.6f, 17f, 18.8f, 17.2f, 15.9f)
                    curve(19.8f, 15.7f, 20.6f, 12.6f, 18.8f, 11f)
                    curve(20.4f, 9.4f, 19.4f, 6.5f, 16.8f, 6.3f)
                    curve(16.4f, 3.7f, 13f, 3.6f, 12f, 5.6f)
                }
                line(12f, 5.6f, 12f, 17.6f)
                path { move(12f, 9.4f); curve(10.6f, 9.4f, 9.6f, 10.2f, 9.2f, 11.4f) }
                path { move(12f, 13.4f); curve(13.4f, 13.4f, 14.4f, 12.6f, 14.8f, 11.4f) }
            }
            "mind" -> {
                ring(12f, 12f, 8.6f)
                dot(9f, 10f, 1.05f)
                dot(15f, 10f, 1.05f)
                path { move(8.4f, 13.8f); curve(9.8f, 16.6f, 14.2f, 16.6f, 15.6f, 13.8f) }
            }
            else -> {
                ring(12f, 12f, 8f)
                path { move(8f, 12f); to(11f, 15f); to(16f, 10f) }
            }
        }
    }

    private fun px(x: Float) = left + x * scale
    private fun py(y: Float) = top + y * scale

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        canvas.drawLine(px(x1), py(y1), px(x2), py(y2), stroke)

    private fun rect(x: Float, y: Float, width: Float, height: Float) = canvas.drawRoundRect(
        px(x), py(y), px(x + width), py(y + height), 1.5f * scale, 1.5f * scale, stroke,
    )

    private fun ring(x: Float, y: Float, radius: Float) = canvas.drawCircle(px(x), py(y), radius * scale, stroke)

    private fun dot(x: Float, y: Float, radius: Float) = canvas.drawCircle(px(x), py(y), radius * scale, fill)

    private inline fun path(block: GlyphPen.() -> Unit) {
        shape.rewind()
        block()
        canvas.drawPath(shape, stroke)
    }

    private fun move(x: Float, y: Float) = shape.moveTo(px(x), py(y))
    private fun to(x: Float, y: Float) = shape.lineTo(px(x), py(y))
    private fun curve(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        shape.cubicTo(px(x1), py(y1), px(x2), py(y2), px(x3), py(y3))
    private fun close() = shape.close()
}
