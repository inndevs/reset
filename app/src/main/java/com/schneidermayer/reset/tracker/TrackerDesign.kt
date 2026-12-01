package com.schneidermayer.reset.tracker

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.ui.appLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val trackerPalette = listOf(
    "#087A68", "#3269BA", "#7655A9", "#B0503A",
    "#A16618", "#984C77", "#566C35", "#455976",
)

internal val categoryIcons = listOf(
    "nicotine", "alcohol", "cannabis", "caffeine", "sugar", "social", "gambling", "custom",
)
internal const val SECONDS_PER_MINUTE = 60L
internal const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_YEAR = 365 * SECONDS_PER_DAY

@StringRes
internal fun categoryResource(category: Category): Int = when (category) {
    Category.NICOTINE -> R.string.tracker_cat_nicotine
    Category.ALCOHOL -> R.string.tracker_cat_alcohol
    Category.CANNABIS -> R.string.tracker_cat_cannabis
    Category.CAFFEINE -> R.string.tracker_cat_caffeine
    Category.SUGAR -> R.string.tracker_cat_sugar
    Category.SOCIAL_MEDIA -> R.string.tracker_cat_social
    Category.GAMBLING -> R.string.tracker_cat_gambling
    Category.CUSTOM -> R.string.tracker_cat_custom
}

@Composable
fun categoryLabel(category: Category): String = stringResource(categoryResource(category))

internal fun categoryIcon(category: Category): String = categoryIcons[category.ordinal]

fun trackerColor(value: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrElse { Color(0xFF087A68) }

@Composable
fun trackerAccent(value: String): Color {
    val accent = trackerColor(value)
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.2f
    val contrastColor = if (dark) Color.White else Color.Black
    var accessible = accent
    repeat(12) {
        val lighter = maxOf(accessible.luminance(), surface.luminance())
        val darker = minOf(accessible.luminance(), surface.luminance())
        if ((lighter + 0.05f) / (darker + 0.05f) >= 4.5f) return accessible
        accessible = lerp(accessible, contrastColor, 0.18f)
    }
    return accessible
}

@Composable
fun TrackerGlyph(
    icon: String,
    category: Category,
    modifier: Modifier = Modifier,
    tint: Color = androidx.compose.material3.LocalContentColor.current,
) {
    val symbol = icon.takeIf { it in categoryIcons } ?: categoryIcon(category)
    Canvas(modifier.size(22.dp)) {
        val scale = minOf(size.width, size.height) / 24f
        val origin = Offset((size.width - scale * 24) / 2, (size.height - scale * 24) / 2)
        fun point(x: Float, y: Float) = origin + Offset(x * scale, y * scale)
        val outline = Stroke(1.65f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, point(x1, y1), point(x2, y2), outline.width, cap = StrokeCap.Round)
        }
        fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), tint, style = outline)
        fun Path.move(x: Float, y: Float) = point(x, y).let { moveTo(it.x, it.y) }
        fun Path.line(x: Float, y: Float) = point(x, y).let { lineTo(it.x, it.y) }
        fun Path.curve(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            val a = point(x1, y1)
            val b = point(x2, y2)
            val c = point(x3, y3)
            cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        }
        fun rect(x: Float, y: Float, width: Float, height: Float) = drawRoundRect(
            color = tint,
            topLeft = point(x, y),
            size = Size(width * scale, height * scale),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(scale * 1.5f),
            style = outline,
        )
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
                    move(5f, 4f); line(19f, 4f); line(18f, 10f)
                    curve(17f, 16f, 7f, 16f, 6f, 10f); line(5f, 4f)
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
                    move(4f, 8f); line(16f, 8f); line(16f, 13f)
                    curve(16f, 19f, 4f, 19f, 4f, 13f); close()
                }
                path { move(16f, 9f); curve(23f, 8f, 22f, 16f, 16f, 14f) }
                line(3f, 21f, 20f, 21f)
                line(8f, 3f, 8f, 5f)
                line(12f, 3f, 12f, 5f)
            }
            "sugar" -> {
                drawCircle(tint, radius = 4.7f * scale, center = point(12f, 12f), style = outline)
                path { move(7.5f, 10.5f); line(3f, 7.5f); line(3f, 16.5f); line(7.5f, 13.5f) }
                path { move(16.5f, 10.5f); line(21f, 7.5f); line(21f, 16.5f); line(16.5f, 13.5f) }
            }
            "social" -> {
                path {
                    move(4f, 5f); line(20f, 5f)
                    curve(21f, 5f, 21f, 5.8f, 21f, 6.5f)
                    line(21f, 15f)
                    curve(21f, 15.8f, 20.5f, 16.5f, 19.5f, 16.5f)
                    line(10f, 16.5f); line(6f, 20f); line(6f, 16.5f); line(4f, 16.5f)
                    curve(3.3f, 16.5f, 3f, 16f, 3f, 15f)
                    line(3f, 6.5f)
                    curve(3f, 5.5f, 3.4f, 5f, 4f, 5f)
                }
                listOf(8f, 12f, 16f).forEach { x ->
                    drawCircle(tint, radius = scale, center = point(x, 10.75f))
                }
            }
            "gambling" -> {
                rect(4f, 4f, 16f, 16f)
                listOf(8f to 8f, 8f to 16f, 12f to 12f, 16f to 8f, 16f to 16f).forEach { (x, y) ->
                    drawCircle(tint, 1f * scale, point(x, y))
                }
            }
            else -> {
                drawCircle(tint, radius = 8f * scale, center = point(12f, 12f), style = outline)
                path { move(8f, 12f); line(11f, 15f); line(16f, 10f) }
            }
        }
    }
}

@Composable
fun milestoneLabel(milestone: Milestone): String =
    milestone.title.ifBlank { milestoneDuration(milestone.durationSeconds) }

@Composable
internal fun milestoneDuration(seconds: Long): String {
    val (quantity, resource) = when {
        seconds % SECONDS_PER_YEAR == 0L -> seconds / SECONDS_PER_YEAR to R.plurals.tracker_years
        seconds % SECONDS_PER_DAY == 0L -> seconds / SECONDS_PER_DAY to R.plurals.tracker_days
        seconds % SECONDS_PER_HOUR == 0L -> seconds / SECONDS_PER_HOUR to R.plurals.tracker_hours
        seconds % SECONDS_PER_MINUTE == 0L -> seconds / SECONDS_PER_MINUTE to R.plurals.tracker_minutes
        else -> seconds to R.plurals.tracker_seconds
    }
    return pluralStringResource(resource, quantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), quantity)
}

@Composable
fun compactTrackerDuration(seconds: Long): String {
    val days = seconds / SECONDS_PER_DAY
    val hours = seconds / SECONDS_PER_HOUR % 24
    val minutes = seconds / SECONDS_PER_MINUTE % 60
    return when {
        days > 0 -> stringResource(R.string.tracker_days_hours, days, hours)
        hours > 0 -> stringResource(R.string.tracker_hours_mins, hours, minutes)
        minutes > 0 -> stringResource(R.string.tracker_mins, minutes)
        else -> pluralStringResource(R.plurals.tracker_seconds, seconds.toInt(), seconds)
    }
}

@Composable
internal fun formattedTrackerDate(value: Instant): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(appLocale())
    .format(value.atZone(ZoneId.systemDefault()))

@Composable
internal fun AlcoholWithdrawalNotice() {
    val uriHandler = LocalUriHandler.current
    val source = stringResource(R.string.tracker_withdrawal_source_url)
    Box(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Column {
            Text(stringResource(R.string.tracker_withdrawal_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.tracker_withdrawal_body),
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { runCatching { uriHandler.openUri(source) } }) {
                Text(stringResource(R.string.tracker_withdrawal_source))
            }
        }
    }
}
