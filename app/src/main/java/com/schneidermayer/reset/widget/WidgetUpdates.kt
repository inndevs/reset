package com.schneidermayer.reset.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.schneidermayer.reset.data.ResetDatabase
import com.schneidermayer.reset.data.RoomResetRepository
import com.schneidermayer.reset.domain.secondsUntilNextStep
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object WidgetUpdates {
    const val EXTRA_TRACKER_ID = "com.schneidermayer.reset.WIDGET_TRACKER_ID"

    private const val PERIODIC_WORK = "reset.widget.periodic"
    private const val IMMEDIATE_WORK = "reset.widget.immediate"
    private const val STEP_WORK = "reset.widget.step"
    internal const val STEP_TAG = "reset.widget.step"

    internal val refreshVersion = MutableStateFlow(0L)
    internal val providers = listOf(
        SingleCompactReceiver::class.java to SingleCompactWidget,
        SingleProgressReceiver::class.java to SingleProgressWidget,
        MultiOverviewReceiver::class.java to MultiOverviewWidget
    )

    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        if (hasWidgets(context)) {
            work.enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build()
            )
        } else {
            work.cancelUniqueWork(PERIODIC_WORK)
            work.cancelUniqueWork(STEP_WORK)
        }
    }

    /**
     * The launcher ticks the clock itself, but the day count, progress and stage
     * text are static. Refresh again when the first of them is due to change.
     */
    internal suspend fun scheduleNextStep(context: Context, fromStepWork: Boolean) {
        val work = WorkManager.getInstance(context)
        val now = Instant.now()
        val seconds = if (!hasWidgets(context)) null else RoomResetRepository(ResetDatabase.get(context)).snapshot()
            .filter { it.tracker.archivedAt == null }
            .mapNotNull { it.secondsUntilNextStep(now) }
            .minOrNull()
        if (seconds == null) {
            if (!fromStepWork) work.cancelUniqueWork(STEP_WORK)
            return
        }
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInitialDelay(seconds + 1, TimeUnit.SECONDS)
            .addTag(STEP_TAG)
            .build()
        // Replacing the step work from inside itself would cancel the run that is finishing.
        val policy = if (fromStepWork) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        work.enqueueUniqueWork(STEP_WORK, policy, request)
    }

    fun request(context: Context) {
        if (hasWidgets(context)) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetRefreshWorker>().build()
            )
        }
    }

    suspend fun clearSelections(context: Context) {
        val appWidgets = AppWidgetManager.getInstance(context)
        val glance = GlanceAppWidgetManager(context)
        val singles = listOf(SingleCompactReceiver::class.java, SingleProgressReceiver::class.java)
        for (receiver in singles) {
            for (id in appWidgets.getAppWidgetIds(ComponentName(context, receiver))) {
                val glanceId = try {
                    glance.getGlanceIdBy(id)
                } catch (_: IllegalArgumentException) {
                    continue // The launcher removed this widget after we read its IDs.
                }
                updateAppWidgetState(context, glanceId) { it.remove(widgetTrackerKey) }
            }
        }
    }

    private fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return providers.any { (receiver, _) ->
            manager.getAppWidgetIds(ComponentName(context, receiver)).isNotEmpty()
        }
    }
}

class WidgetRefreshWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        WidgetUpdates.refreshVersion.update { it + 1 }
        WidgetUpdates.providers.forEach { (_, widget) -> widget.updateAll(applicationContext) }
        WidgetUpdates.scheduleNextStep(applicationContext, fromStepWork = WidgetUpdates.STEP_TAG in tags)
        return Result.success()
    }
}

class WidgetClockChangedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdates.request(context)
    }
}

abstract class ResetWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdates.schedule(context)
        WidgetUpdates.request(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdates.schedule(context)
    }
}

class SingleCompactReceiver : ResetWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SingleCompactWidget
}

class SingleProgressReceiver : ResetWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SingleProgressWidget
}

class MultiOverviewReceiver : ResetWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MultiOverviewWidget
}
