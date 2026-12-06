package com.inndevs.reset.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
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
import androidx.glance.layout.fillMaxHeight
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
import com.inndevs.reset.MainActivity
import com.inndevs.reset.R
import com.inndevs.reset.data.ResetDatabase
import com.inndevs.reset.data.RoomResetRepository
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.Milestone
import com.inndevs.reset.domain.RecoveryArea
import com.inndevs.reset.domain.RecoveryStage
import com.inndevs.reset.domain.SECONDS_PER_DAY
import com.inndevs.reset.domain.TrackerProgress
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.progress
import com.inndevs.reset.domain.recentMilestone
import com.inndevs.reset.domain.recoveryProgress
import com.inndevs.reset.tracker.areaSymbol
import com.inndevs.reset.tracker.glyphBitmap
import com.inndevs.reset.tracker.recoveryText
import com.inndevs.reset.tracker.recoveryTitle
import com.inndevs.reset.tracker.ringBitmap
import com.inndevs.reset.tracker.stageTimeParts
import com.inndevs.reset.tracker.trackerColor
import com.inndevs.reset.tracker.trackerSymbol
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

internal val widgetTrackerKey = stringPreferencesKey("tracker_id")

/** A day and night colour pair that Glance and plain RemoteViews can both apply. */
private class Tone(val day: Color, val night: Color) {
    val provider: ColorProvider = AdaptiveColorProvider(day = day, night = night)
}

// Match the day and night resources used by the launcher previews and native clock.
private val foregroundTone = Tone(day = Color(0xFF172A23), night = Color(0xFFF4F6EC))
private val secondaryTone = Tone(day = Color(0xFF465950), night = Color(0xFFBACFC3))
private val widgetForeground = foregroundTone.provider
private val widgetSecondary = secondaryTone.provider
private val widgetAccent = AdaptiveColorProvider(day = Color(0xFF126752), night = Color(0xFFA2E8D0))
private val widgetTrack = AdaptiveColorProvider(day = Color(0xFFCDDDD1), night = Color(0xFF355346))

/** `SystemClock.elapsedRealtime()` read together with the `now` of the same refresh. */
private val LocalRealtime = staticCompositionLocalOf<Long> { error("No widget clock") }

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
            // Both clocks are read once per refresh. A resize recomposes with the same pair,
            // so the ticking clock is not re-based on a stale `now`.
            val stamp = remember(refresh, records, selected) { Instant.now() to SystemClock.elapsedRealtime() }
            val active = records.filter { it.tracker.archivedAt == null }
            CompositionLocalProvider(LocalRealtime provides stamp.second) {
                Render(active, selected, appWidgetId, stamp.first)
            }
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
        val scale = fontScale(context)
        val head = if (layout.stacked) TILE_MIN else ROW_MIN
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
                                if (record == null) {
                                    MoreCell(remaining, cell)
                                } else {
                                    // Height beyond the tracker's own line goes to its recovery stages.
                                    val stages = stageViews(
                                        context, record, now, layout.rowHeight - head - CELL_STAGE_INSET,
                                        cellWidth.value - inset.value * 2, scale,
                                    )
                                    TrackerCell(record, now, cell, layout.stacked, head.dp, ring, inset, clockSize, stages)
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
private const val TILE_MIN = 42f
private const val CELL_STAGE_INSET = 6f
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
        // Cells share the whole height, so a widget with few trackers has no empty band.
        val rowHeight = ((available - gap * (usedLines - 1)) / usedLines)
            .coerceAtLeast(if (stacked) TILE_MIN else ROW_MIN)
        return OverviewLayout(columns, shown, rowHeight, heading, stacked)
    }
    // The heading gives way before a tracker does.
    val titled = plan(inner - OVERVIEW_HEADING.value, heading = true)
    return if (titled.shown == count && inner - OVERVIEW_HEADING.value >= ROW_MIN) titled else {
        val plain = plan(inner, heading = false)
        if (plain.shown > titled.shown) plain else titled
    }
}

/**
 * One tracker in the overview. A short cell is a single line, or a name above its
 * clock when [stacked]. A taller cell keeps that line at the top and lists the
 * tracker's recovery stages underneath.
 */
@Composable
private fun TrackerCell(
    record: TrackerRecord,
    now: Instant,
    modifier: GlanceModifier,
    stacked: Boolean,
    head: Dp,
    ring: Dp,
    inset: Dp,
    clockSize: Float,
    stages: RemoteViews?,
) {
    val context = LocalContext.current
    val cell = modifier.background(ImageProvider(R.drawable.widget_row))
        .clickable(actionStartActivity(trackerIntent(context, record)))
    val line = GlanceModifier.fillMaxWidth().padding(horizontal = inset)
    if (stages == null) {
        TrackerLine(record, now, cell.padding(horizontal = inset), stacked, ring, inset, clockSize)
        return
    }
    Column(cell) {
        TrackerLine(record, now, line.height(head), stacked, ring, inset, clockSize)
        AndroidRemoteViews(
            stages,
            GlanceModifier.fillMaxWidth().defaultWeight()
                .padding(start = inset, end = inset, bottom = CELL_STAGE_INSET.dp),
        )
    }
}

@Composable
private fun TrackerLine(
    record: TrackerRecord,
    now: Instant,
    modifier: GlanceModifier,
    stacked: Boolean,
    ring: Dp,
    inset: Dp,
    clockSize: Float,
) {
    Row(modifier, verticalAlignment = Alignment.Vertical.CenterVertically) {
        ProgressGlyph(record, record.progress(now), ring, milestoneDay(record, now) != null)
        Spacer(GlanceModifier.width(inset))
        if (stacked) {
            Column(GlanceModifier.defaultWeight()) {
                Text(
                    record.tracker.name,
                    style = TextStyle(color = widgetSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
                ElapsedClock(record, now, clockSize)
            }
        } else {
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
    // One row for flat cells, and for wide ones that would leave half a panel empty.
    val strip = size.height < 76.dp || (size.height < 130.dp && size.width >= 300.dp)
    if (strip) TrackerStrip(record, progress, now, base, size)
    else TrackerPanel(record, progress, now, base, size)
}

/**
 * One row for the shortest cells: progress ring, name and clock. A strip wider than
 * its clock needs shows the recovery stages beside it.
 */
@Composable
private fun TrackerStrip(
    record: TrackerRecord,
    progress: TrackerProgress,
    now: Instant,
    modifier: GlanceModifier,
    size: DpSize
) {
    val context = LocalContext.current
    val scale = fontScale(context)
    val padding = 10.dp
    val ring = (size.height.value - 20).coerceIn(26f, 40f).dp
    val full = size.width.value - padding.value * 2
    val beside = full - ring.value - 9
    val maxSp = ((size.height.value - 14 - 16) / LINE_HEIGHT).coerceIn(13f, 30f)
    // A ring is worth its width only while the clock beside it stays readable.
    val showRing = clockSp(context, record, now, beside, maxSp) >= 15f
    val clockRoom = if (showRing) beside else full
    val em = clockEm(context, record, now)
    var clockSize = clockSp(context, record, now, clockRoom, maxSp)
    fun stageRoom(clock: Float) = clockRoom - (em * clock * scale + 6).coerceAtLeast(STRIP_NAME_MIN) - STRIP_STAGE_GAP
    if (stageRoom(clockSize) < STRIP_STAGE_MIN && hasStages(record, progress)) {
        // A slightly smaller clock is a fair price for a line of stages beside it.
        val smaller = (clockRoom - STRIP_STAGE_GAP - STRIP_STAGE_MIN - 6) / em / scale
        if (smaller >= maxOf(15f, clockSize * 0.62f)) clockSize = smaller
    }
    val clockWidth = (em * clockSize * scale + 6).coerceAtLeast(STRIP_NAME_MIN)
    val stageWidth = stageRoom(clockSize)
    val stages = if (stageWidth < STRIP_STAGE_MIN) null else
        stageViews(context, record, now, size.height.value - STRIP_STAGE_INSET * 2, stageWidth, scale)
    val reached = milestoneDay(record, now) != null
    Row(modifier.padding(horizontal = padding), verticalAlignment = Alignment.Vertical.CenterVertically) {
        if (showRing) {
            ProgressGlyph(record, progress, ring, reached)
            Spacer(GlanceModifier.width(9.dp))
        }
        Column(if (stages == null) GlanceModifier.defaultWeight() else GlanceModifier.width(clockWidth.dp)) {
            Text(
                record.tracker.name,
                style = TextStyle(color = widgetSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            ElapsedClock(record, now, clockSize)
        }
        if (stages != null) {
            Spacer(GlanceModifier.width(STRIP_STAGE_GAP.dp))
            AndroidRemoteViews(
                stages,
                GlanceModifier.defaultWeight().fillMaxHeight().padding(vertical = STRIP_STAGE_INSET.dp),
            )
        }
    }
}

private const val STRIP_NAME_MIN = 76f
private const val STRIP_STAGE_GAP = 12f
private const val STRIP_STAGE_MIN = 150f
private const val STRIP_STAGE_INSET = 7f

/**
 * Taller cells give the clock the size its width allows, then add one line of
 * recovery stages, the milestone bar and its label while the clock stays readable.
 * The stages take whatever height is left.
 */
@Composable
private fun TrackerPanel(
    record: TrackerRecord,
    progress: TrackerProgress,
    now: Instant,
    modifier: GlanceModifier,
    size: DpSize
) {
    val context = LocalContext.current
    val scale = fontScale(context)
    val horizontal = if (size.width < 150.dp) 11.dp else 14.dp
    val vertical = if (size.height < 110.dp) 9.dp else 12.dp
    val ring = (size.height.value * 0.19f).coerceIn(24f, 40f).dp
    val width = size.width.value - horizontal.value * 2
    val hasMilestones = record.milestones.isNotEmpty()
    val reached = milestoneDay(record, now)
    val scheduledStart = record.activeSession?.startedAt?.takeIf { it > now }
    val scheduled = scheduledStart != null

    // Heights in dp. The clock keeps at least `floor` whatever else is shown.
    val wanted = clockSp(context, record, now, width, PANEL_CLOCK_MAX) * scale * LINE_HEIGHT
    val floor = maxOf(24f, wanted * 0.62f)
    var free = size.height.value - vertical.value * 2 - ring.value - 4
    fun take(cost: Float): Boolean = (free - cost >= floor).also { if (it) free -= cost }
    val stageLine = STAGE_LINE * scale + STAGE_GAP
    val roomForStages = hasStages(record, progress) && take(stageLine)
    val showBar = hasMilestones && take(13f)
    val showLabel = take(18f)
    val stages = if (!roomForStages) null else {
        val clock = minOf(wanted, free)
        stageViews(context, record, now, stageLine - STAGE_GAP + free - clock, width, scale).also { free = clock }
    }
    // Without stages the clock keeps the whole height, as far as its width allows.
    val clockSize = if (stages != null) free / LINE_HEIGHT / scale
    else clockSp(context, record, now, width, (free / LINE_HEIGHT).coerceIn(14f, 46f))

    Column(modifier.padding(horizontal = horizontal, vertical = vertical)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            ProgressGlyph(record, progress, ring, reached != null)
            Spacer(GlanceModifier.width(8.dp))
            Text(
                record.tracker.name,
                GlanceModifier.defaultWeight(),
                TextStyle(color = widgetSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            if (hasMilestones && !showLabel && progress.nextMilestone != null && !scheduled) {
                Spacer(GlanceModifier.width(6.dp))
                PercentLabel(progress)
            }
        }
        if (stages == null) Spacer(GlanceModifier.defaultWeight()) else Spacer(GlanceModifier.height(2.dp))
        ElapsedClock(record, now, clockSize)
        if (stages == null) Spacer(GlanceModifier.defaultWeight())
        if (showBar) {
            if (stages != null) Spacer(GlanceModifier.height(5.dp))
            LinearProgressIndicator(
                // Full on the milestone day, like the ring: an empty bar above "Reached …" would read as nothing reached.
                if (reached != null) 1f else progress.milestoneFraction,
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
                        scheduledStart != null -> context.getString(R.string.tracker_starts_at, startLabel(context, scheduledStart))
                        reached != null -> context.getString(R.string.event_milestone, milestoneLabel(context, reached))
                        next != null -> context.getString(R.string.widget_next, milestoneLabel(context, next))
                        hasMilestones -> context.getString(R.string.widget_milestones_complete)
                        else -> context.getString(R.string.widget_no_milestones)
                    },
                    GlanceModifier.defaultWeight(),
                    TextStyle(color = widgetSecondary, fontSize = 11.sp),
                    maxLines = 1
                )
                if (next != null && reached == null && !scheduled) {
                    Spacer(GlanceModifier.width(5.dp))
                    PercentLabel(progress)
                }
            }
        }
        if (stages != null) {
            AndroidRemoteViews(stages, GlanceModifier.fillMaxWidth().defaultWeight().padding(top = STAGE_GAP.dp))
        }
    }
}

private const val PANEL_CLOCK_MAX = 40f
private const val STAGE_LINE = 19f
private const val STAGE_TEXT_LINE = 14.5f
private const val STAGE_GAP = 5f
private const val STAGE_TEXT_MIN_WIDTH = 150f
private const val STAGE_NEXT_MIN_WIDTH = 190f
private const val STAGE_TEXT_MAX_LINES = 4

/**
 * Which recovery stages a block shows: [pages] the launcher turns, each with [rows]
 * rows, and each stage with [textLines] of description.
 */
internal data class StagePlan(val pages: List<List<RecoveryStage>>, val rows: Int, val textLines: Int)

/**
 * Fits the stages reached so far and the one due next into [height] dp. When they do
 * not fit on one page they are split into equal pages, newest first. Rows that end up
 * with height to spare add lines of description.
 */
internal fun stagePlan(stages: List<RecoveryStage>, reached: Int, height: Float, width: Float, scale: Float): StagePlan? {
    val capacity = (height / (STAGE_LINE * scale)).toInt()
    // The coming stage needs a second line and room for its time to stand apart from
    // the reached ones. Without that the block turns through the reached stages alone.
    val reachedOnly = reached > 0 && (capacity == 1 || width < STAGE_NEXT_MIN_WIDTH)
    val items = stages.take(if (reachedOnly) reached else reached + 1)
    if (items.isEmpty() || capacity < 1) return null
    val pageCount = (items.size + capacity - 1) / capacity
    val rows = (items.size + pageCount - 1) / pageCount
    val spare = height / rows - STAGE_LINE * scale
    // A single line would cut nearly every description short, so text starts at two.
    val textLines = (spare / (STAGE_TEXT_LINE * scale)).toInt().coerceAtMost(STAGE_TEXT_MAX_LINES)
        .takeIf { it >= 2 && width >= STAGE_TEXT_MIN_WIDTH } ?: 0
    val pages = items.asReversed().chunked(rows) { it.asReversed().toList() }
    return StagePlan(pages, rows, textLines)
}

private fun hasStages(record: TrackerRecord, progress: TrackerProgress): Boolean =
    record.activeSession != null && recoveryProgress(record.tracker.category, progress.elapsedSeconds).stages.isNotEmpty()

/**
 * The recovery stages of [record] as launcher views, or null when [height] dp cannot
 * hold a line. Reached stages take the tracker colour. The stage due next is muted
 * and says when it comes.
 */
private fun stageViews(
    context: Context,
    record: TrackerRecord,
    now: Instant,
    height: Float,
    width: Float,
    scale: Float,
): RemoteViews? {
    val progress = record.progress(now)
    if (!hasStages(record, progress)) return null
    val recovery = recoveryProgress(record.tracker.category, progress.elapsedSeconds)
    val plan = stagePlan(recovery.stages, recovery.reachedCount, height, width, scale) ?: return null
    val accent = accentTone(record)
    val icons = RecoveryArea.entries.associateWith { glyphBitmap(areaSymbol(it), pixels(context, 15.dp)) }
    val layout = if (plan.textLines > 0) R.layout.widget_stage_detail else R.layout.widget_stage_row
    fun row(stage: RecoveryStage): RemoteViews {
        val reached = stage.afterSeconds <= progress.elapsedSeconds
        return RemoteViews(context.packageName, layout).apply {
            setImageViewBitmap(R.id.widget_stage_icon, icons.getValue(stage.area))
            setTone(context, R.id.widget_stage_icon, "setColorFilter", if (reached) accent else secondaryTone)
            setTextViewText(R.id.widget_stage_title, context.getString(recoveryTitle(stage)))
            setTone(context, R.id.widget_stage_title, "setTextColor", if (reached) foregroundTone else secondaryTone)
            if (reached) {
                setViewVisibility(R.id.widget_stage_time, View.GONE)
            } else {
                val (quantity, plural) = stageTimeParts(stage.afterSeconds)
                setTextViewText(R.id.widget_stage_time, widgetQuantity(context, plural, quantity))
            }
            if (plan.textLines > 0) {
                setTextViewText(R.id.widget_stage_text, context.getString(recoveryText(stage)))
                setInt(R.id.widget_stage_text, "setMaxLines", plan.textLines)
            }
        }
    }
    // The launcher applies an update to the views it already holds, so each container
    // is emptied before it is filled. Otherwise every refresh would add the rows again.
    fun page(stages: List<RecoveryStage>) = RemoteViews(context.packageName, R.layout.widget_stage_page).apply {
        removeAllViews(R.id.widget_stage_page)
        stages.forEach { addView(R.id.widget_stage_page, row(it)) }
        // Empty rows keep a shorter last page on the same lines as the full ones.
        repeat(plan.rows - stages.size) {
            val blank = RemoteViews(context.packageName, layout)
            blank.setViewVisibility(R.id.widget_stage_row, View.INVISIBLE)
            addView(R.id.widget_stage_page, blank)
        }
    }
    // A flipper with one page would fade that page out and in again, so one page is shown as it is.
    val single = plan.pages.singleOrNull()
    if (single != null) return page(single)
    return RemoteViews(context.packageName, R.layout.widget_stage_flipper).apply {
        removeAllViews(R.id.widget_stage_flipper)
        plan.pages.forEach { addView(R.id.widget_stage_flipper, page(it)) }
    }
}

/** Applies a colour that follows the launcher's light or dark theme where the platform supports it. */
private fun RemoteViews.setTone(context: Context, viewId: Int, method: String, tone: Tone) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColorInt(viewId, method, tone.day.toArgb(), tone.night.toArgb())
    } else {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        setInt(viewId, method, (if (night) tone.night else tone.day).toArgb())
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

/**
 * The milestone a widget marks for a day after it was reached. The first 72 hours of
 * an alcohol period stay plain, as they do in the app.
 */
private fun milestoneDay(record: TrackerRecord, now: Instant): Milestone? {
    val reached = record.recentMilestone(now) ?: return null
    val start = record.activeSession?.startedAt ?: return null
    val sober = record.tracker.category == Category.ALCOHOL && Duration.between(start, now).seconds < 72 * 3_600
    return reached.takeUnless { sober }
}

/**
 * The tracker icon inside a ring that fills toward the next milestone. On a milestone
 * day ([reached]) the ring is full and holds the milestone mark instead.
 */
@Composable
private fun ProgressGlyph(record: TrackerRecord, progress: TrackerProgress, size: Dp, reached: Boolean) {
    val context = LocalContext.current
    val side = pixels(context, size)
    val stroke = side * 0.105f
    val accent = accentColor(record)
    val fraction = when {
        reached -> 1f
        record.milestones.isEmpty() -> 0f
        else -> progress.milestoneFraction
    }
    val symbol = if (reached) "milestone" else trackerSymbol(record.tracker.icon, record.tracker.category)
    val glyph = size * 0.56f
    Box(GlanceModifier.size(size), contentAlignment = Alignment.Center) {
        TintedBitmap(ringBitmap(side, stroke, 1f), size, widgetTrack)
        TintedBitmap(ringBitmap(side, stroke, fraction), size, accent)
        TintedBitmap(glyphBitmap(symbol, pixels(context, glyph)), glyph, accent)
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
    // A scheduled period counts down to its start. No refresh is due before the start, so
    // the count stays whole: a day count would be stale after the first day boundary.
    val untilStart = if (start > now) Duration.between(now, start) else null
    val duration = if (untilStart == null) Duration.between(start, now) else Duration.ZERO
    val days = duration.toDays()
    val remainderMillis = duration.minusDays(days).toMillis()
    val realtime = LocalRealtime.current
    val elapsedClock = RemoteViews(context.packageName, R.layout.widget_elapsed_clock).apply {
        // Monotonic clock ticks in the launcher. No one-second app refresh is needed.
        // The launcher reuses the view, so the direction is set either way.
        setChronometerCountDown(R.id.widget_elapsed, untilStart != null)
        setChronometer(R.id.widget_elapsed, realtime + (untilStart?.toMillis() ?: -remainderMillis), null, true)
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
    val scale = fontScale(context)
    return minOf(maxSp / scale, availableWidth / clockEm(context, record, now) / scale).coerceAtLeast(9f)
}

/** Width of the day count and the ticking clock, in multiples of the text size. */
private fun clockEm(context: Context, record: TrackerRecord, now: Instant): Float {
    val start = record.activeSession?.startedAt ?: now
    if (start > now) {
        // The countdown to a scheduled start writes its hours out and only gets narrower.
        val hours = Duration.between(now, start).seconds / 3_600
        return if (hours == 0L) 4 * DIGIT_EM + 0.3f else (hours.toString().length + 4) * DIGIT_EM + 0.6f
    }
    val seconds = Duration.between(start, now).seconds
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
    return em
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

private fun accentTone(record: TrackerRecord): Tone {
    val accent = trackerColor(record.tracker.color)
    return Tone(day = lerp(accent, Color.Black, 0.12f), night = lerp(accent, Color.White, 0.38f))
}

private fun accentColor(record: TrackerRecord): ColorProvider = accentTone(record).provider

private fun fontScale(context: Context): Float = context.resources.configuration.fontScale.coerceAtLeast(0.5f)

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

/** Date and time of a scheduled start, short enough for the label line. */
private fun startLabel(context: Context, start: Instant): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.SHORT)
    .withLocale(context.resources.configuration.locales[0])
    .format(start.atZone(ZoneId.systemDefault()))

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
