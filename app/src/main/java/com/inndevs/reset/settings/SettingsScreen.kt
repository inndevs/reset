package com.inndevs.reset.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.inndevs.reset.DisplaySettings
import com.inndevs.reset.R
import com.inndevs.reset.ThemeMode
import com.inndevs.reset.domain.RecoverySource
import com.inndevs.reset.domain.RiloMood
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.tracker.TrackerGlyph
import com.inndevs.reset.tracker.TrackerScreenBar
import com.inndevs.reset.tracker.categoryLabel
import com.inndevs.reset.tracker.trackerAccent
import com.inndevs.reset.ui.LocalCompanion
import com.inndevs.reset.ui.Rilo
import com.inndevs.reset.ui.RiloPalette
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
    onAbout: () -> Unit,
    onExport: (Uri, Boolean) -> Unit,
    onImport: (Uri) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    companion: Boolean = true,
    onCompanion: (Boolean) -> Unit = {},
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
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsCard(R.string.display_settings, Icons.Default.Settings) {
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
                    SettingsDivider()
                    SettingToggle(R.string.show_seconds, settings.seconds, onSeconds)
                    SettingsDivider()
                    SettingToggle(R.string.show_estimates, settings.estimates, onEstimates)
                    SettingsDivider()
                    SettingToggle(
                        stringResource(R.string.settings_companion, stringResource(R.string.rilo_name)),
                        companion,
                        onCompanion,
                    )
                }
            }
            item {
                SettingsCard(R.string.data_and_privacy, Icons.Default.Info, R.string.local_data_description) {
                    SettingsAction(R.string.privacy_policy) { runCatching { uriHandler.openUri(privacyPolicyUrl) } }
                    SettingsDivider()
                    SettingsAction(R.string.export_json, enabled = !busy) { saveJson.launch("reset-backup.json") }
                    SettingsDivider()
                    SettingsAction(R.string.import_json, enabled = !busy) {
                        openJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }
                    SettingsDivider()
                    SettingsAction(R.string.export_csv, enabled = !busy) { saveCsv.launch("reset-history.csv") }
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
                val tracker = record.tracker
                val category = categoryLabel(tracker.category)
                val accent = trackerAccent(tracker.color)
                Surface(
                    onClick = { onOpen(tracker.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center,
                        ) { TrackerGlyph(tracker.icon, tracker.category, tint = accent) }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(tracker.name, style = MaterialTheme.typography.titleMedium)
                            if (tracker.name != category) {
                                Text(category, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item(key = "about") { ActionCard { SettingsAction(R.string.about, onClick = onAbout) } }
            item(key = "delete") {
                ActionCard(Modifier.padding(top = 12.dp)) {
                    SettingsAction(R.string.delete_local_data, enabled = !busy, destructive = true) { confirmDelete = true }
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
internal fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TrackerScreenBar(onBack = onBack, title = stringResource(R.string.about))
        LazyColumn(
            Modifier.widthIn(max = 740.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 24.dp),
        ) {
            item {
                // Stays under 120 dp so the first source is on screen without scrolling.
                Row(
                    Modifier.padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (LocalCompanion.current.enabled) {
                        Rilo(RiloMood.CALM, Modifier.size(96.dp), RiloPalette.surface(), interactive = true)
                    }
                    if (version != null) {
                        Text(
                            stringResource(R.string.app_version, version),
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.recovery_sources),
                    Modifier.padding(bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(RecoverySource.entries, key = { it.name }) { source ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { runCatching { uriHandler.openUri(source.url) } }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(source.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, Modifier.size(20.dp))
                }
                SettingsDivider()
            }
        }
    }
}

@Composable
private fun SettingsCard(title: Int, icon: ImageVector, description: Int? = null, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            if (description != null) {
                Text(
                    stringResource(description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            content()
        }
    }
}

@Composable
private fun ActionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun SettingsAction(label: Int, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = color)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SettingToggle(label: Int, checked: Boolean, onChecked: (Boolean) -> Unit) =
    SettingToggle(stringResource(label), checked, onChecked)

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChecked)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}
