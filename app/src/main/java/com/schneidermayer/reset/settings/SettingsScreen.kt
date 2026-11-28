package com.schneidermayer.reset.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.DisplaySettings
import com.schneidermayer.reset.R
import com.schneidermayer.reset.ThemeMode
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.tracker.categoryLabel
import java.util.UUID

@Composable
fun SettingsScreen(
    settings: DisplaySettings,
    archived: List<TrackerRecord>,
    busy: Boolean,
    onTheme: (ThemeMode) -> Unit,
    onCompact: (Boolean) -> Unit,
    onSeconds: (Boolean) -> Unit,
    onEstimates: (Boolean) -> Unit,
    onOpen: (UUID) -> Unit,
    onExport: (Uri, Boolean) -> Unit,
    onImport: (Uri) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingImport by rememberSaveable { mutableStateOf<Uri?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let { uri -> onExport(uri, false) }
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> onExport(uri, true) }
    }
    val openJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pendingImport = it }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 740.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsCard(R.string.display_settings) {
                    Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleSmall)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        for (mode in ThemeMode.entries) {
                            val title = when (mode) {
                                ThemeMode.SYSTEM -> R.string.system_theme
                                ThemeMode.LIGHT -> R.string.light_theme
                                ThemeMode.DARK -> R.string.dark_theme
                            }
                            FilterChip(settings.theme == mode, { onTheme(mode) }, { Text(stringResource(title)) })
                        }
                    }
                    SettingToggle(R.string.compact_dashboard, settings.compact, onCompact)
                    SettingToggle(R.string.show_seconds, settings.seconds, onSeconds)
                    SettingToggle(R.string.show_estimates, settings.estimates, onEstimates)
                }
            }
            item {
                SettingsCard(R.string.data_and_privacy, R.string.local_data_description) {
                    TextButton(onClick = { runCatching { uriHandler.openUri(privacyPolicyUrl) } }) {
                        Text(stringResource(R.string.privacy_policy))
                    }
                    TextButton(
                        onClick = { saveJson.launch("reset-backup.json") },
                        enabled = !busy,
                    ) { Text(stringResource(R.string.export_json)) }
                    TextButton(
                        onClick = { openJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        enabled = !busy,
                    ) { Text(stringResource(R.string.import_json)) }
                    TextButton(
                        onClick = { saveCsv.launch("reset-history.csv") },
                        enabled = !busy,
                    ) { Text(stringResource(R.string.export_csv)) }
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !busy,
                    ) { Text(stringResource(R.string.delete_local_data), color = MaterialTheme.colorScheme.error) }
                }
            }
            item {
                Text(
                    stringResource(R.string.archived_trackers),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 7.dp).semantics { heading() },
                )
            }
            if (archived.isEmpty()) item {
                Text(
                    stringResource(R.string.no_archived_trackers),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            items(archived, key = { it.tracker.id }) { record ->
                Surface(
                    onClick = { onOpen(record.tracker.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(21.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(record.tracker.name, style = MaterialTheme.typography.titleMedium)
                        Text(categoryLabel(record.tracker.category), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.restore_backup)) },
            text = { Text(stringResource(R.string.restore_backup_description)) },
            confirmButton = {
                TextButton(onClick = { pendingImport = null; onImport(uri) }) {
                    Text(stringResource(R.string.restore))
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_local_data)) },
            text = { Text(stringResource(R.string.delete_description)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingsCard(title: Int, description: Int? = null, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 5.dp).semantics { heading() },
            )
            if (description != null) {
                Text(
                    stringResource(description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingToggle(label: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChecked)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}
