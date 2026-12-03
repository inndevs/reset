package com.schneidermayer.reset.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as AdaptiveColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.schneidermayer.reset.MainActivity
import com.schneidermayer.reset.R
import com.schneidermayer.reset.data.ResetDatabase
import com.schneidermayer.reset.data.RoomResetRepository
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.domain.TrackerProgress
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.progress
import com.schneidermayer.reset.domain.recoveryProgress
import com.schneidermayer.reset.tracker.areaSymbol
import com.schneidermayer.reset.tracker.glyphBitmap
import com.schneidermayer.reset.tracker.recoveryTitle
import com.schneidermayer.reset.tracker.ringBitmap
import com.schneidermayer.reset.tracker.trackerColor
import com.schneidermayer.reset.tracker.trackerSymbol
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

internal val widgetTrackerKey = stringPreferencesKey("tracker_id")
// Match the day and night resources used by the launcher previews and native clock.
private val widgetForeground = AdaptiveColorProvider(day = Color(0xFF172A23), night = Color(0xFFF4F6EC))
private val widgetSecondary = AdaptiveColorProvider(day = Color(0xFF465950), night = Color(0xFFBACFC3))
private val widgetAccent = AdaptiveColorProvider(day = Color(0xFF126752), night = Color(0xFFA2E8D0))
private val widgetTrack = AdaptiveColorProvider(day = Color(0xFFCDDDD1), night = Color(0xFF355346))

internal abstract class ResetWidget : GlanceAppWidget() {
    // Exact sizes let every layout fill the cells the launcher actually assigns.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = RoomResetRepository(ResetDatabase.get(context))
        val initial = repository.snapshot()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val records by repository.records.collectAsState(initial)
            val refresh by WidgetUpdates.refreshVersion.collectAsState()
            val selected = currentState(widgetTrackerKey)
            val now = remember(refresh, records, selected) { Instant.now() }
            val active = records.filter { it.tracker.archivedAt == null }
            Render(active, selected, appWidgetId, now)
        }
    }

    @Composable
    protected abstract fun Render(
        records: List<TrackerRecord>,
        selected: String?,
        appWidgetId: Int,
        now: Instant
    )
}

internal object SingleCompactWidget : ResetWidget() {
    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        SingleTracker(records, selected, appWidgetId, now, R.drawable.widget_feature_surface)
    }
}

internal object SingleProgressWidget : ResetWidget() {
    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        SingleTracker(records, selected, appWidgetId, now, R.drawable.widget_surface)
    }
}

internal object MultiOverviewWidget : ResetWidget() {
    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        val context = LocalContext.current
        if (records.isEmpty()) {
            EmptyWidget(R.string.widget_empty, trackerIntent(context))
            return
        }
        val size = LocalSize.current
        val layout = overviewLayout(records.size, size.width.value, size.height.value)
        val shown = records.take(layout.shown)
        val remaining = records.size - shown.size
        val cellWidth = (size.width - OVERVIEW_PADDING * 2 - OVERVIEW_GAP * (layout.columns - 1)) / layout.columns
        val tight = cellWidth < 140.dp
        val ring = if (layout.stacked && !tight) 26.dp else 22.dp
        val inset = if (tight) 6.dp else 8.dp
        val beside = cellWidth.value - inset.value * 2 - ring.value - inset.value
        val clockWidth = if (layout.stacked) beside else beside * 0.56f
        // One size for every clock, so the list reads as a column of equal entries.
        val clockSize = shown.minOf { clockSp(context, it, now, clockWidth, 14f) }
        Column(
            widgetSurface().padding(OVERVIEW_PADDING).clickable(actionStartActivity(trackerIntent(context))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            if (layout.heading) {
                Row(
                    GlanceModifier.fillMaxWidth().height(OVERVIEW_HEADING).padding(start = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    BrandMark(16.dp)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        context.getString(R.string.your_trackers),
                        style = TextStyle(color = widgetForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }
            // RemoteViews containers hold at most ten children, so rows are grouped.
            val cells: List<TrackerRecord?> = if (remaining > 0) shown + null else shown
            cells.chunked(layout.columns).chunked(4).forEachIndexed { groupIndex, group ->
                Column(GlanceModifier.fillMaxWidth()) {
                    group.forEachIndexed { rowIndex, row ->
                        val first = groupIndex == 0 && rowIndex == 0
                        Row(GlanceModifier.fillMaxWidth().padding(top = if (first) 0.dp else OVERVIEW_GAP)) {
                            row.forEachIndexed { column, record ->
                                if (column > 0) Spacer(GlanceModifier.width(OVERVIEW_GAP))
                                val cell = GlanceModifier.width(cellWidth).height(layout.rowHeight.dp)
                                when {
                                    record == null -> MoreCell(remaining, cell)
                                    layout.stacked -> TrackerTile(record, now, cell, ring, inset, clockSize)
                                    else -> TrackerRow(record, now, cell, ring, inset, clockSize)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val OVERVIEW_PADDING = 8.dp
private val OVERVIEW_GAP = 4.dp
private val OVERVIEW_HEADING = 24.dp
private const val ROW_MIN = 30f
private const val ROW_MAX = 40f
private const val TILE_MIN = 42f
private const val TILE_MAX = 52f
private const val TILE_MIN_WIDTH = 260f
private const val ROW_MIN_WIDTH = 230f

/** [stacked] cells put the name above the clock; otherwise the two share one line. */
internal data class OverviewLayout(
    val columns: Int,
    val shown: Int,
    val rowHeight: Float,
    val heading: Boolean,
    val stacked: Boolean,
)

/**
 * Chooses one-line rows while every tracker fits and two columns of stacked tiles
 * once they do not. A widget too narrow for a name beside a clock stacks them in one
 * column. When trackers remain, the last cell reports how many are hidden.
 */
internal fun overviewLayout(count: Int, width: Float, height: Float): OverviewLayout {
    val gap = OVERVIEW_GAP.value
    val inner = height - OVERVIEW_PADDING.value * 2
    fun plan(available: Float, heading: Boolean): OverviewLayout {
        fun capacity(minimum: Float) = ((available + gap) / (minimum + gap)).toInt().coerceAtLeast(1)
        val rows = capacity(ROW_MIN)
        val tileRows = capacity(TILE_MIN)
        val columns = if (count > rows && width >= TILE_MIN_WIDTH && tileRows * 2 > rows) 2 else 1
        val stacked = columns == 2 || width < ROW_MIN_WIDTH
        val cells = (if (stacked) tileRows else rows) * columns
        val shown = if (count <= cells) count else (cells - 1).coerceAtLeast(1)
        val usedLines = (minOf(count, cells) + columns - 1) / columns
        val rowHeight = ((available - gap * (usedLines - 1)) / usedLines)
            .coerceIn(if (stacked) TILE_MIN else ROW_MIN, if (stacked) TILE_MAX else ROW_MAX)
        return OverviewLayout(columns, shown, rowHeight, heading, stacked)
    }
    // The heading gives way before a tracker does.
    val titled = plan(inner - OVERVIEW_HEADING.value, heading = true)
    return if (titled.shown == count && inner - OVERVIEW_HEADING.value >= ROW_MIN) titled else {
        val plain = plan(inner, heading = false)
        if (plain.shown > titled.shown) plain else titled
    }
}

@Composable
private fun TrackerRow(
    record: TrackerRecord,
    now: Instant,
    modifier: GlanceModifier,
    ring: Dp,
    inset: Dp,
    clockSize: Float,
) {
    val context = LocalContext.current
    Row(
        modifier.background(ImageProvider(R.drawable.widget_row)).padding(horizontal = inset)
            .clickable(actionStartActivity(trackerIntent(context, record))),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        ProgressGlyph(record, record.progress(now), ring)
        Spacer(GlanceModifier.width(inset))
        Text(
            record.tracker.name,
            GlanceModifier.defaultWeight(),
            TextStyle(color = widgetForeground, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
        Spacer(GlanceModifier.width(6.dp))
        ElapsedClock(record, now, clockSize)
    }
}

@Composable
private fun TrackerTile(
    record: TrackerRecord,
    now: Instant,
    modifier: GlanceModifier,
    ring: Dp,
    inset: Dp,
    clockSize: Float,
) {
    val context = LocalContext.current
    Row(
        modifier.background(ImageProvider(R.drawable.widget_row)).padding(horizontal = inset)
            .clickable(actionStartActivity(trackerIntent(context, record))),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        ProgressGlyph(record, record.progress(now), ring)
        Spacer(GlanceModifier.width(inset))
        Column(GlanceModifier.defaultWeight()) {
            Text(
                record.tracker.name,
                style = TextStyle(color = widgetSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            ElapsedClock(record, now, clockSize)
        }
    }
}

@Composable
private fun MoreCell(remaining: Int, modifier: GlanceModifier) {
    val context = LocalContext.current
    Box(modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            widgetQuantity(context, R.plurals.widget_more, remaining.toLong()),
            style = TextStyle(color = widgetSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
    }
}

@Composable
private fun SingleTracker(
    records: List<TrackerRecord>,
    selected: String?,
    appWidgetId: Int,
    now: Instant,
    @DrawableRes surface: Int
) {
    val context = LocalContext.current
    val record = if (selected == null) records.firstOrNull()
    else records.firstOrNull { it.tracker.id.toString() == selected }
    if (record == null) {
        if (selected != null) {
            val intent = Intent(context, WidgetConfigurationActivity::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            EmptyWidget(R.string.widget_choose, intent)
        } else {
            EmptyWidget(R.string.widget_empty, trackerIntent(context))
        }
        return
    }
    val size = LocalSize.current
    val progress = record.progress(now)
    val base = widgetSurface(surface).clickable(actionStartActivity(trackerIntent(context, record)))
    if (size.height < 76.dp) TrackerStrip(record, progress, now, base, size)
    else TrackerPanel(record, progress, now, base, size)
}

/** One row for the shortest cells: progress ring, name, and a clock that fills the rest. */
@Composable
private fun TrackerStrip(
    record: TrackerRecord,
    progress: TrackerProgress,
    now: Instant,
    modifier: GlanceModifier,
    size: DpSize
) {
    val padding = 10.dp
    val ring = (size.height.value - 20).coerceIn(26f, 40f).dp
    val full = size.width.value - padding.value * 2
    val beside = full - ring.value - 9
    val maxSp = ((size.height.value - 14 - 16) / LINE_HEIGHT).coerceIn(13f, 30f)
    // A ring is worth its width only while the clock beside it stays readable.
    val showRing = clockSp(LocalContext.current, record, now, beside, maxSp) >= 15f
    Row(modifier.padding(horizontal = padding), verticalAlignment = Alignment.Vertical.CenterVertically) {
        if (showRing) {
            ProgressGlyph(record, progress, ring)
            Spacer(GlanceModifier.width(9.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            Text(
                record.tracker.name,
                style = TextStyle(color = widgetSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            ElapsedClock(record, now, if (showRing) beside else full, maxSp)
        }
    }
}

/** Taller cells add the milestone bar, its label, and the latest recovery stage as height allows. */
@Composable
private fun TrackerPanel(
    record: TrackerRecord,
    progress: TrackerProgress,
    now: Instant,
    modifier: GlanceModifier,
    size: DpSize
) {
    val context = LocalContext.current
    val horizontal = if (size.width < 150.dp) 11.dp else 14.dp
    val vertical = if (size.height < 110.dp) 9.dp else 12.dp
    val ring = (size.height.value * 0.19f).coerceIn(24f, 40f).dp
    val recovery = recoveryProgress(record.tracker.category, progress.elapsedSeconds)
    val stage = recovery.latest ?: recovery.next

    // Spend height in order of importance and leave the rest to the clock.
    var free = size.height.value - vertical.value * 2 - ring.value - 4
    fun take(cost: Float, clockFloor: Float): Boolean = (free - cost >= clockFloor).also { if (it) free -= cost }
    val hasMilestones = record.milestones.isNotEmpty()
    val showBar = hasMilestones && take(13f, 26f)
    val showLabel = take(18f, 30f)
    val showStage = stage != null && take(23f, 36f)
    val width = size.width.value - horizontal.value * 2
    val maxSp = (free / LINE_HEIGHT).coerceIn(14f, 46f)

    Column(modifier.padding(horizontal = horizontal, vertical = vertical)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            ProgressGlyph(record, progress, ring)
            Spacer(GlanceModifier.width(8.dp))
            Text(
                record.tracker.name,
                GlanceModifier.defaultWeight(),
                TextStyle(color = widgetSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            if (hasMilestones && !showLabel && progress.nextMilestone != null) {
                Spacer(GlanceModifier.width(6.dp))
                PercentLabel(progress)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        ElapsedClock(record, now, width, maxSp)
        Spacer(GlanceModifier.defaultWeight())
        if (showBar) {
            LinearProgressIndicator(
                progress.milestoneFraction,
                GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
                accentColor(record),
                widgetTrack
            )
        }
        if (showLabel) {
            Row(
                GlanceModifier.fillMaxWidth().padding(top = if (showBar) 4.dp else 0.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                val next = progress.nextMilestone
                Text(
                    when {
                        next != null -> context.getString(R.string.widget_next, milestoneLabel(context, next))
                        hasMilestones -> context.getString(R.string.widget_milestones_complete)
                        else -> context.getString(R.string.widget_no_milestones)
                    },
                    GlanceModifier.defaultWeight(),
                    TextStyle(color = widgetSecondary, fontSize = 11.sp),
                    maxLines = 1
                )
                if (next != null) {
                    Spacer(GlanceModifier.width(5.dp))
                    PercentLabel(progress)
                }
            }
        }
        if (showStage) {
            Row(
                GlanceModifier.fillMaxWidth().padding(top = 7.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                TintedBitmap(glyphBitmap(areaSymbol(stage.area), pixels(context, 14.dp)), 14.dp, accentColor(record))
                Spacer(GlanceModifier.width(5.dp))
                Text(
                    context.getString(recoveryTitle(stage)),
                    GlanceModifier.defaultWeight(),
                    TextStyle(
                        color = if (recovery.latest != null) widgetForeground else widgetSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PercentLabel(progress: TrackerProgress) {
    Text(
        milestonePercent(LocalContext.current, progress.milestoneFraction),
        style = TextStyle(color = widgetAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold),
        maxLines = 1
    )
}

/** The tracker icon inside a ring that fills toward the next milestone. */
@Composable
private fun ProgressGlyph(record: TrackerRecord, progress: TrackerProgress, size: Dp) {
    val context = LocalContext.current
    val side = pixels(context, size)
    val stroke = side * 0.105f
    val accent = accentColor(record)
    val fraction = if (record.milestones.isEmpty()) 0f else progress.milestoneFraction
    val glyph = size * 0.56f
    Box(GlanceModifier.size(size), contentAlignment = Alignment.Center) {
        TintedBitmap(ringBitmap(side, stroke, 1f), size, widgetTrack)
        TintedBitmap(ringBitmap(side, stroke, fraction), size, accent)
        TintedBitmap(
            glyphBitmap(trackerSymbol(record.tracker.icon, record.tracker.category), pixels(context, glyph)),
            glyph,
            accent
        )
    }
}

@Composable
private fun TintedBitmap(bitmap: android.graphics.Bitmap, size: Dp, tint: ColorProvider) {
    Image(
        ImageProvider(bitmap),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(tint)
    )
}

@Composable
private fun BrandMark(size: Dp) {
    Image(ImageProvider(R.drawable.reset_icon), contentDescription = null, modifier = GlanceModifier.size(size))
}

@Composable
private fun ElapsedClock(record: TrackerRecord, now: Instant, availableWidth: Float, maxSp: Float) =
    ElapsedClock(record, now, clockSp(LocalContext.current, record, now, availableWidth, maxSp))

@Composable
private fun ElapsedClock(record: TrackerRecord, now: Instant, fontSize: Float) {
    val context = LocalContext.current
    val start = record.activeSession?.startedAt ?: now
    val duration = if (start <= now) Duration.between(start, now) else Duration.ZERO
    val days = duration.toDays()
    val remainderMillis = duration.minusDays(days).toMillis()
    val elapsedClock = RemoteViews(context.packageName, R.layout.widget_elapsed_clock).apply {
        // Monotonic clock ticks in the launcher. No one-second app refresh is needed.
        setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - remainderMillis, null, start <= now)
        setTextViewTextSize(R.id.widget_elapsed, TypedValue.COMPLEX_UNIT_SP, fontSize)
        setViewVisibility(R.id.widget_elapsed_day_count, if (days == 0L) View.GONE else View.VISIBLE)
        if (days > 0) {
            setTextViewText(R.id.widget_elapsed_day_count, dayPrefix(context, days, remainderMillis))
            setTextViewTextSize(R.id.widget_elapsed_day_count, TypedValue.COMPLEX_UNIT_SP, fontSize)
            setContentDescription(R.id.widget_elapsed_day_count, widgetQuantity(context, R.plurals.widget_elapsed_days, days))
        }
    }
    Row(GlanceModifier.wrapContentSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
        AndroidRemoteViews(elapsedClock, modifier = GlanceModifier.wrapContentSize())
    }
}

/**
 * Day count shown before the ticking clock. The trailing space separates the two at
 * every text size. A clock under one hour reads minutes:seconds, which after a day
 * count looks like hours:minutes, so the zero hour is written out. The widget is
 * refreshed when that hour ends.
 */
private fun dayPrefix(context: Context, days: Long, remainderMillis: Long): String {
    val label = context.getString(R.string.widget_days, days) + " "
    val leftToRight = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_LTR
    return if (leftToRight && remainderMillis < 3_600_000) label + "0:" else label
}

private const val LINE_HEIGHT = 1.22f
private const val DIGIT_EM = 0.58f

/** Largest text size at which the day count and the ticking clock fit [availableWidth] dp. */
private fun clockSp(context: Context, record: TrackerRecord, now: Instant, availableWidth: Float, maxSp: Float): Float {
    val start = record.activeSession?.startedAt ?: now
    val seconds = if (start <= now) Duration.between(start, now).seconds else 0L
    val days = seconds / SECONDS_PER_DAY
    val remainder = seconds % SECONDS_PER_DAY
    // Reserve the width the clock grows into before the next scheduled refresh.
    val clockDigits = when {
        days > 0 || remainder >= 9 * 3_600 -> 6
        remainder >= 45 * 60 -> 5
        else -> 4
    }
    var em = clockDigits * DIGIT_EM + (if (clockDigits > 4) 2 else 1) * 0.3f
    if (days > 0) {
        em += 0.1f + dayPrefix(context, days, remainder * 1_000).sumOf { character ->
            when {
                character.isDigit() -> DIGIT_EM
                character == ':' -> 0.3f
                character.isWhitespace() -> 0.26f
                character.code >= 0x2E80 -> 1f
                else -> 0.66f
            }.toDouble()
        }.toFloat()
    }
    val scale = context.resources.configuration.fontScale.coerceAtLeast(0.5f)
    return minOf(maxSp / scale, availableWidth / em / scale).coerceAtLeast(9f)
}

@Composable
private fun EmptyWidget(label: Int, intent: Intent) {
    val context = LocalContext.current
    Column(
        widgetSurface(R.drawable.widget_feature_surface).padding(horizontal = 10.dp, vertical = 4.dp)
            .clickable(actionStartActivity(intent)),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
            BrandMark(17.dp)
            Spacer(GlanceModifier.width(6.dp))
            Text(
                context.getString(R.string.app_name),
                style = TextStyle(color = widgetForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(GlanceModifier.height(2.dp))
        Text(context.getString(label), style = TextStyle(color = widgetSecondary, fontSize = 11.sp), maxLines = 1)
    }
}

private fun widgetSurface(@DrawableRes drawable: Int = R.drawable.widget_surface) = GlanceModifier.fillMaxSize()
    .background(ImageProvider(drawable))
    .appWidgetBackground()
    .cornerRadius(22.dp)

private fun accentColor(record: TrackerRecord): ColorProvider {
    val accent = trackerColor(record.tracker.color)
    return AdaptiveColorProvider(day = lerp(accent, Color.Black, 0.12f), night = lerp(accent, Color.White, 0.38f))
}

private fun pixels(context: Context, size: Dp): Int =
    (size.value * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

private fun trackerIntent(context: Context, record: TrackerRecord? = null) =
    Intent(context, MainActivity::class.java).apply {
        if (record != null) putExtra(WidgetUpdates.EXTRA_TRACKER_ID, record.tracker.id.toString())
    }

private fun milestonePercent(context: Context, fraction: Float): String =
    NumberFormat.getPercentInstance(context.resources.configuration.locales[0])
        .format(fraction.toDouble().coerceAtMost(0.99))

private fun widgetQuantity(context: Context, @PluralsRes resource: Int, count: Long): String =
    context.resources.getQuantityString(resource, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), count)

private fun milestoneLabel(context: Context, milestone: Milestone): String {
    if (milestone.title.isNotBlank()) return milestone.title
    val seconds = milestone.durationSeconds
    return when {
        seconds % 86_400L == 0L -> context.getString(R.string.widget_days, seconds / 86_400L)
        seconds % 3_600L == 0L -> context.getString(R.string.widget_hours, seconds / 3_600L)
        seconds % 60L == 0L -> context.getString(R.string.widget_minutes, seconds / 60L)
        else -> context.getString(R.string.widget_seconds, seconds)
    }
}
