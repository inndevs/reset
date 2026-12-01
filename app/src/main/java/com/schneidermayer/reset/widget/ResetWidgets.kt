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
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.progress
import com.schneidermayer.reset.tracker.trackerColor
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant

internal val widgetTrackerKey = stringPreferencesKey("tracker_id")
// Match the day and night resources used by the launcher previews and native clock.
private val widgetForeground = AdaptiveColorProvider(day = Color(0xFF172A23), night = Color(0xFFF4F6EC))
private val widgetSecondary = AdaptiveColorProvider(day = Color(0xFF465950), night = Color(0xFFBACFC3))
private val widgetAccent = AdaptiveColorProvider(day = Color(0xFF126752), night = Color(0xFFA2E8D0))
private val widgetTrack = AdaptiveColorProvider(day = Color(0xFFDBE8DE), night = Color(0xFF355346))

internal abstract class ResetWidget : GlanceAppWidget() {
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
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(106.dp, 50.dp), DpSize(168.dp, 76.dp)))

    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        SingleTracker(records, selected, appWidgetId, now, showProgress = false)
    }
}

internal object SingleProgressWidget : ResetWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(155.dp, 93.dp), DpSize(216.dp, 119.dp)))

    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        SingleTracker(records, selected, appWidgetId, now, showProgress = true)
    }
}

internal object MultiOverviewWidget : ResetWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(150.dp, 80.dp), DpSize(215.dp, 106.dp), DpSize(215.dp, 147.dp), DpSize(255.dp, 195.dp))
    )

    @Composable
    override fun Render(records: List<TrackerRecord>, selected: String?, appWidgetId: Int, now: Instant) {
        val context = LocalContext.current
        if (records.isEmpty()) {
            EmptyWidget(R.string.widget_empty, trackerIntent(context))
            return
        }
        val size = LocalSize.current
        val showHeading = size.height >= 106.dp
        val maxRows = when {
            size.height >= 195.dp -> if (records.size <= 6) 6 else 5
            size.height >= 147.dp -> if (records.size <= 4) 4 else 3
            else -> 2
        }
        val shown = records.take(maxRows)
        val remaining = records.size - shown.size
        Column(
            widgetSurface().padding(horizontal = if (showHeading) 12.dp else 8.dp, vertical = 6.dp)
                .clickable(actionStartActivity(trackerIntent(context))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            if (showHeading) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    BrandMark(17.dp)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        context.getString(R.string.your_trackers),
                        style = TextStyle(color = widgetForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.height(4.dp))
            }
            shown.forEachIndexed { index, record ->
                if (index > 0) Spacer(GlanceModifier.height(3.dp))
                Row(
                    GlanceModifier.fillMaxWidth().height(24.dp)
                        .background(ImageProvider(R.drawable.widget_row))
                        .padding(horizontal = 8.dp)
                        .clickable(actionStartActivity(trackerIntent(context, record))),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Accent(record)
                    Spacer(GlanceModifier.width(5.dp))
                    Text(
                        record.tracker.name,
                        GlanceModifier.defaultWeight(),
                        TextStyle(color = widgetForeground, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    ElapsedClock(record, now, if (size.width >= 215.dp) 13f else 11f)
                }
            }
            if (remaining > 0) {
                Text(
                    widgetQuantity(context, R.plurals.widget_more, remaining.toLong()),
                    GlanceModifier.fillMaxWidth().padding(start = 8.dp, top = 3.dp),
                    TextStyle(color = widgetSecondary, fontSize = 11.sp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SingleTracker(
    records: List<TrackerRecord>,
    selected: String?,
    appWidgetId: Int,
    now: Instant,
    showProgress: Boolean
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
    val large = LocalSize.current.width >= (if (showProgress) 216.dp else 168.dp)
    val surface = if (showProgress) R.drawable.widget_surface else R.drawable.widget_feature_surface
    val clockSize = when {
        showProgress && large -> 30f
        showProgress -> 22f
        large -> 25f
        else -> 14f
    }
    Column(
        widgetSurface(surface).padding(
            horizontal = if (large || showProgress) 13.dp else 9.dp,
            vertical = if (showProgress) 10.dp else 6.dp
        )
            .clickable(actionStartActivity(trackerIntent(context, record))),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Accent(record)
            Spacer(GlanceModifier.width(6.dp))
            Text(
                record.tracker.name,
                GlanceModifier.defaultWeight(),
                TextStyle(color = widgetSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            if (large || showProgress) {
                Spacer(GlanceModifier.width(6.dp))
                BrandMark(if (large) 22.dp else 17.dp)
            }
        }
        if (showProgress) Spacer(GlanceModifier.defaultWeight())
        else Spacer(GlanceModifier.height(if (large) 3.dp else 1.dp))
        ElapsedClock(record, now, clockSize)
        if (showProgress) {
            Spacer(GlanceModifier.defaultWeight())
            MilestoneProgress(record, now)
        }
    }
}

@Composable
private fun MilestoneProgress(record: TrackerRecord, now: Instant) {
    val context = LocalContext.current
    val progress = record.progress(now)
    val next = progress.nextMilestone
    Column(GlanceModifier.fillMaxWidth()) {
        if (record.milestones.isNotEmpty()) {
            LinearProgressIndicator(
                progress.milestoneFraction,
                GlanceModifier.fillMaxWidth().height(5.dp).cornerRadius(3.dp),
                accentColor(record),
                widgetTrack
            )
            Spacer(GlanceModifier.height(4.dp))
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                when {
                    next != null -> context.getString(R.string.widget_next, milestoneLabel(context, next))
                    record.milestones.isEmpty() -> context.getString(R.string.widget_no_milestones)
                    else -> context.getString(R.string.widget_milestones_complete)
                },
                GlanceModifier.defaultWeight(),
                TextStyle(color = widgetSecondary, fontSize = 11.sp),
                maxLines = 1
            )
            if (next != null) {
                Spacer(GlanceModifier.width(5.dp))
                Text(
                    milestonePercent(context, progress.milestoneFraction),
                    style = TextStyle(color = widgetAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun Accent(record: TrackerRecord) {
    Image(
        ImageProvider(R.drawable.widget_accent_dot),
        contentDescription = null,
        modifier = GlanceModifier.size(7.dp),
        colorFilter = ColorFilter.tint(accentColor(record))
    )
}

@Composable
private fun BrandMark(size: Dp) {
    Image(ImageProvider(R.drawable.reset_icon), contentDescription = null, modifier = GlanceModifier.size(size))
}

@Composable
private fun ElapsedClock(record: TrackerRecord, now: Instant, textSize: Float) {
    val context = LocalContext.current
    val start = record.activeSession?.startedAt ?: now
    val duration = if (start <= now) Duration.between(start, now) else Duration.ZERO
    val days = duration.toDays()
    val remainderMillis = duration.minusDays(days).toMillis()
    val fontSize = when {
        days >= 1_000 -> textSize * 0.74f
        days >= 100 -> textSize * 0.82f
        days >= 10 -> textSize * 0.90f
        else -> textSize
    }
    val elapsedClock = RemoteViews(context.packageName, R.layout.widget_elapsed_clock).apply {
        // Monotonic clock ticks in the launcher. No one-second app refresh is needed.
        setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - remainderMillis, null, start <= now)
        setTextViewTextSize(R.id.widget_elapsed, TypedValue.COMPLEX_UNIT_SP, fontSize)
        setViewVisibility(R.id.widget_elapsed_day_count, if (days == 0L) View.GONE else View.VISIBLE)
        if (days > 0) {
            setTextViewText(R.id.widget_elapsed_day_count, context.getString(R.string.widget_days, days))
            setTextViewTextSize(R.id.widget_elapsed_day_count, TypedValue.COMPLEX_UNIT_SP, fontSize)
            setContentDescription(R.id.widget_elapsed_day_count, widgetQuantity(context, R.plurals.widget_elapsed_days, days))
        }
    }
    Row(GlanceModifier.wrapContentSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
        AndroidRemoteViews(elapsedClock, modifier = GlanceModifier.wrapContentSize())
    }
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
