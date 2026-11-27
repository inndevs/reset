package com.schneidermayer.reset.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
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
import java.time.Duration
import java.time.Instant

internal val widgetTrackerKey = stringPreferencesKey("tracker_id")
private val widgetForeground = AdaptiveColorProvider(day = Color(0xFF172523), night = Color(0xFFEFF5EF))
private val widgetSecondary = AdaptiveColorProvider(day = Color(0xFF465750), night = Color(0xFFB0C8BD))
private val widgetTrack = AdaptiveColorProvider(day = Color(0xFFD1E0D7), night = Color(0xFF3B5049))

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
        val height = LocalSize.current.height
        val maxRows = when {
            height >= 195.dp -> 6
            height >= 147.dp -> 4
            height >= 106.dp -> 3
            else -> 2
        }
        val shown = records.take(maxRows)
        val remaining = records.size - shown.size
        Column(
            widgetSurface().padding(horizontal = 12.dp, vertical = 6.dp)
                .clickable(actionStartActivity(trackerIntent(context))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            shown.forEach { record ->
                Row(
                    GlanceModifier.fillMaxWidth().height(24.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Accent(record)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        record.tracker.name,
                        GlanceModifier.defaultWeight(),
                        TextStyle(color = widgetForeground, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    ElapsedClock(record, now, 13f)
                }
            }
            if (remaining > 0) {
                Text(
                    context.resources.getQuantityString(R.plurals.widget_more, remaining, remaining),
                    GlanceModifier.fillMaxWidth().padding(top = 2.dp),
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
    val large = LocalSize.current.width >= 168.dp
    val padding = if (large) 14.dp else 9.dp
    Column(
        widgetSurface().padding(horizontal = padding, vertical = if (large) 9.dp else 5.dp)
            .clickable(actionStartActivity(trackerIntent(context, record))),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
            Accent(record)
            Spacer(GlanceModifier.width(6.dp))
            Text(
                record.tracker.name,
                style = TextStyle(color = widgetSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
        ElapsedClock(record, now, if (large) 25f else 16f)
        if (showProgress) {
            val progress = record.progress(now)
            val next = progress.nextMilestone
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress.milestoneFraction,
                GlanceModifier.fillMaxWidth().height(4.dp),
                accentColor(record),
                widgetTrack
            )
            Spacer(GlanceModifier.height(5.dp))
            Text(
                when {
                    next != null -> context.getString(R.string.widget_next, milestoneLabel(context, next))
                    record.milestones.isEmpty() -> context.getString(R.string.widget_no_milestones)
                    else -> context.getString(R.string.widget_milestones_complete)
                },
                style = TextStyle(color = widgetSecondary, fontSize = 11.sp),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Accent(record: TrackerRecord) {
    Box(GlanceModifier.size(6.dp).background(accentColor(record)).cornerRadius(3.dp)) { }
}

@Composable
private fun ElapsedClock(record: TrackerRecord, now: Instant, textSize: Float) {
    val context = LocalContext.current
    val start = record.activeSession?.startedAt ?: now
    val duration = if (start <= now) Duration.between(start, now) else Duration.ZERO
    val days = duration.toDays()
    val remainderMillis = duration.minusDays(days).toMillis()
    val elapsedClock = RemoteViews(context.packageName, R.layout.widget_elapsed_clock).apply {
        // Monotonic clock ticks in the launcher. No one-second app refresh is needed.
        setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - remainderMillis, null, start <= now)
        setTextViewTextSize(R.id.widget_elapsed, TypedValue.COMPLEX_UNIT_SP, textSize)
    }
    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
        if (days > 0) {
            val dayCount = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val description = context.resources.getQuantityString(R.plurals.widget_elapsed_days, dayCount, days)
            Text(
                context.getString(R.string.widget_days, days),
                GlanceModifier.semantics { contentDescription = description },
                TextStyle(color = widgetForeground, fontSize = textSize.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            Spacer(GlanceModifier.width(4.dp))
        }
        AndroidRemoteViews(elapsedClock)
    }
}

@Composable
private fun EmptyWidget(label: Int, intent: Intent) {
    val context = LocalContext.current
    Column(
        widgetSurface().padding(10.dp).clickable(actionStartActivity(intent)),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(context.getString(R.string.app_name), style = TextStyle(color = widgetForeground, fontSize = 14.sp))
        Text(context.getString(label), style = TextStyle(color = widgetSecondary, fontSize = 12.sp))
    }
}

private fun widgetSurface() = GlanceModifier.fillMaxSize()
    .background(ImageProvider(R.drawable.widget_surface))
    .appWidgetBackground()
    .cornerRadius(22.dp)

private fun accentColor(record: TrackerRecord): ColorProvider {
    val hex = record.tracker.color.removePrefix("#")
    val argb = hex.toLongOrNull(16)?.let { (it or 0xff000000L).toInt() } ?: 0xff39af8f.toInt()
    return ColorProvider(Color(argb))
}

private fun trackerIntent(context: Context, record: TrackerRecord? = null) =
    Intent(context, MainActivity::class.java).apply {
        if (record != null) putExtra(WidgetUpdates.EXTRA_TRACKER_ID, record.tracker.id.toString())
    }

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
