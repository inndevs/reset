package com.schneidermayer.reset.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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

class WidgetConfigurationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(RESULT_CANCELED, result)
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        val widget = WidgetUpdates.providers.firstOrNull { (receiver, _) ->
            provider == ComponentName(this, receiver) && receiver != MultiOverviewReceiver::class.java
        }?.second
        if (widget == null) {
            finish()
            return
        }
        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(widgetId)
        val repository = RoomResetRepository(ResetDatabase.get(applicationContext))
        enableEdgeToEdge()
        setContent {
            val activeTrackers by repository.records.collectAsStateWithLifecycle(initialValue = emptyList())
            val scope = rememberCoroutineScope()
            var loaded by rememberSaveable { mutableStateOf(false) }
            var selected by rememberSaveable { mutableStateOf<String?>(null) }
            var saving by rememberSaveable { mutableStateOf(false) }
            var failed by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                try {
                    if (!loaded) {
                        selected = widget.getAppWidgetState<Preferences>(
                            this@WidgetConfigurationActivity, glanceId
                        )[widgetTrackerKey]
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                } finally {
                    loaded = true
                    saving = false
                }
            }
            ResetTheme(darkTheme = isSystemInDarkTheme()) {
                Surface(Modifier.fillMaxSize()) {
                    val records = activeTrackers.filter { it.tracker.archivedAt == null }
                    Column(Modifier.safeDrawingPadding().padding(horizontal = 22.dp, vertical = 20.dp)) {
                        Row(
                            modifier = Modifier.padding(bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painterResource(R.drawable.reset_icon),
                                contentDescription = null,
                                modifier = Modifier.size(42.dp)
                            )
                            Text(
                                stringResource(R.string.widget_config_heading),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f).selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                WidgetOption(
                                    title = stringResource(R.string.widget_config_automatic),
                                    selected = selected == null,
                                    enabled = loaded && !saving,
                                    onClick = { selected = null }
                                ) {
                                    Image(
                                        painterResource(R.drawable.reset_icon),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            items(records, key = { it.tracker.id.toString() }) { record ->
                                val id = record.tracker.id.toString()
                                WidgetOption(
                                    title = record.tracker.name,
                                    selected = selected == id,
                                    enabled = loaded && !saving,
                                    onClick = { selected = id }
                                ) {
                                    TrackerGlyph(
                                        record.tracker.icon,
                                        record.tracker.category,
                                        tint = trackerAccent(record.tracker.color)
                                    )
                                }
                            }
                        }
                        if (failed) {
                            Text(
                                stringResource(R.string.widget_config_failed),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            TextButton(enabled = !saving, onClick = { finish() }) {
                                Text(stringResource(R.string.widget_config_cancel))
                            }
                            Button(
                                enabled = loaded && !saving && (
                                    selected == null || records.any { it.tracker.id.toString() == selected }
                                ),
                                onClick = {
                                    saving = true
                                    failed = false
                                    val tracker = selected
                                    scope.launch {
                                        try {
                                            updateAppWidgetState(this@WidgetConfigurationActivity, glanceId) { preferences ->
                                                if (tracker == null) preferences.remove(widgetTrackerKey)
                                                else preferences[widgetTrackerKey] = tracker
                                            }
                                            widget.update(this@WidgetConfigurationActivity, glanceId)
                                            WidgetUpdates.schedule(this@WidgetConfigurationActivity)
                                            setResult(RESULT_OK, result)
                                            finish()
                                        } catch (cancel: CancellationException) {
                                            throw cancel
                                        } catch (_: Exception) {
                                            failed = true
                                        } finally {
                                            saving = false
                                        }
                                    }
                                }
                            ) {
                                Text(stringResource(R.string.widget_config_save))
                            }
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
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { icon() }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            RadioButton(selected = selected, onClick = null, enabled = enabled)
        }
    }
}
