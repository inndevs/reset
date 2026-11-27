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
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object WidgetUpdates {
    const val EXTRA_TRACKER_ID = "com.schneidermayer.reset.WIDGET_TRACKER_ID"

    private const val PERIODIC_WORK = "reset.widget.periodic"
    private const val IMMEDIATE_WORK = "reset.widget.immediate"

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
        }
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
