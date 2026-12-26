package com.schneidermayer.reset.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.schneidermayer.reset.R
import com.schneidermayer.reset.data.ResetDatabase
import com.schneidermayer.reset.data.RoomResetRepository
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.trackerAccent
import com.schneidermayer.reset.ui.ResetTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Picks the tracker a single-tracker widget shows. */
class WidgetConfigurationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(RESULT_CANCELED, result)
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        val widget = WidgetUpdates.providers.firstOrNull { (receiver, _) ->
            provider == ComponentName(this, receiver) && receiver != MultiOverviewReceiver::class.java
        }?.second ?: return finish()
        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(widgetId)
        val repository = RoomResetRepository(ResetDatabase.get(applicationContext))
        enableEdgeToEdge()
        setContent {
            val allRecords by repository.records.collectAsStateWithLifecycle(emptyList())
            val records = allRecords.filter { it.tracker.archivedAt == null }
            val scope = rememberCoroutineScope()
            var selected by remember { mutableStateOf<String?>(null) }
            var busy by remember { mutableStateOf(true) }
            var failed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                try {
                    selected = widget.getAppWidgetState<Preferences>(this@WidgetConfigurationActivity, glanceId)[widgetTrackerKey]
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                }
                busy = false
            }
            fun save() {
                val tracker = selected
                busy = true
                failed = false
                scope.launch {
                    try {
                        updateAppWidgetState(this@WidgetConfigurationActivity, glanceId) {
                            if (tracker == null) it.remove(widgetTrackerKey) else it[widgetTrackerKey] = tracker
                        }
                        widget.update(this@WidgetConfigurationActivity, glanceId)
                        WidgetUpdates.schedule(this@WidgetConfigurationActivity)
                        setResult(RESULT_OK, result)
                        finish()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        failed = true
                        busy = false
                    }
                }
            }
            ResetTheme(darkTheme = isSystemInDarkTheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(vertical = 20.dp)) {
                        Text(
                            stringResource(R.string.widget_config_heading),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        if (failed) {
                            Text(
                                stringResource(R.string.widget_config_failed),
                                Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        LazyColumn(Modifier.weight(1f).selectableGroup()) {
                            item {
                                WidgetOption(stringResource(R.string.widget_config_automatic), selected == null, !busy, { selected = null }) {
                                    Image(painterResource(R.drawable.reset_icon), null, Modifier.size(24.dp))
                                }
                            }
                            items(records, key = { it.tracker.id.toString() }) { record ->
                                val id = record.tracker.id.toString()
                                WidgetOption(record.tracker.name, selected == id, !busy, { selected = id }) {
                                    TrackerGlyph(
                                        record.tracker.icon,
                                        record.tracker.category,
                                        Modifier.size(24.dp),
                                        tint = trackerAccent(record.tracker.color)
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            TextButton(onClick = ::finish) { Text(stringResource(R.string.widget_config_cancel)) }
                            Button(
                                onClick = ::save,
                                enabled = !busy && (selected == null || records.any { it.tracker.id.toString() == selected })
                            ) { Text(stringResource(R.string.widget_config_save)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetOption(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = Modifier.selectable(selected, enabled, Role.RadioButton, onClick = onClick),
        leadingContent = icon,
        trailingContent = { RadioButton(selected = selected, onClick = null, enabled = enabled) }
    )
}
