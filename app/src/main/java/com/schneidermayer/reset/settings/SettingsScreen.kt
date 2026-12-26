package com.schneidermayer.reset.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.DisplaySettings
import com.schneidermayer.reset.R
import com.schneidermayer.reset.ThemeMode
import com.schneidermayer.reset.domain.RecoverySource
import com.schneidermayer.reset.domain.RiloMood
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.tracker.TrackerGlyph
import com.schneidermayer.reset.tracker.TrackerScreenBar
import com.schneidermayer.reset.tracker.categoryLabel
import com.schneidermayer.reset.tracker.trackerAccent
import com.schneidermayer.reset.ui.ScreenList
import com.schneidermayer.reset.ui.LocalCompanion
import com.schneidermayer.reset.ui.Rilo
import com.schneidermayer.reset.ui.RiloPalette
import java.util.UUID

private val themes = listOf(
    ThemeMode.SYSTEM to R.string.system_theme,
    ThemeMode.LIGHT to R.string.light_theme,
    ThemeMode.DARK to R.string.dark_theme,
)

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
    onCompanion: (Boolean) -> Unit,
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

    ScreenList(modifier) {
        item {
            SettingsCard(title = R.string.display_settings) {
                Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    themes.forEach { (mode, label) ->
                        FilterChip(settings.theme == mode, { onTheme(mode) }, { Text(stringResource(label)) })
                    }
                }
                SettingToggle(stringResource(R.string.compact_dashboard), settings.compact, onCompact)
                HorizontalDivider()
                SettingToggle(stringResource(R.string.show_seconds), settings.seconds, onSeconds)
                HorizontalDivider()
                SettingToggle(stringResource(R.string.show_estimates), settings.estimates, onEstimates)
                HorizontalDivider()
                SettingToggle(
                    stringResource(R.string.settings_companion, stringResource(R.string.rilo_name)),
                    settings.companion,
                    onCompanion,
                )
            }
        }
        item {
            SettingsCard(title = R.string.data_and_privacy, description = R.string.local_data_description) {
                LinkRow(stringResource(R.string.export_json), enabled = !busy) { saveJson.launch("reset-backup.json") }
                HorizontalDivider()
                LinkRow(stringResource(R.string.import_json), enabled = !busy) {
                    openJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                }
                HorizontalDivider()
                LinkRow(stringResource(R.string.export_csv), enabled = !busy) { saveCsv.launch("reset-history.csv") }
                HorizontalDivider()
                LinkRow(stringResource(R.string.privacy_policy)) { runCatching { uriHandler.openUri(privacyPolicyUrl) } }
            }
        }
        item {
            Text(
                stringResource(R.string.archived_trackers),
                Modifier.padding(top = 7.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (archived.isEmpty()) item {
            Text(stringResource(R.string.no_archived_trackers), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(archived, key = { it.tracker.id }) { record -> ArchivedRow(record) { onOpen(record.tracker.id) } }
        item(key = "about") { SettingsCard { LinkRow(stringResource(R.string.about), onClick = onAbout) } }
        item(key = "delete") {
            SettingsCard(Modifier.padding(top = 12.dp)) {
                LinkRow(stringResource(R.string.delete_local_data), enabled = !busy, destructive = true) { confirmDelete = true }
            }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.restore_backup)) },
            text = { Text(stringResource(R.string.restore_backup_description)) },
            confirmButton = {
                TextButton(onClick = { pendingImport = null; onImport(uri) }) { Text(stringResource(R.string.restore)) }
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
private fun ArchivedRow(record: TrackerRecord, onOpen: () -> Unit) {
    val tracker = record.tracker
    val category = categoryLabel(tracker.category)
    val accent = trackerAccent(tracker.color)
    Surface(
        onClick = onOpen,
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
                if (tracker.name != category) Text(category, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
                LinkRow(source.label) { runCatching { uriHandler.openUri(source.url) } }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    title: Int? = null,
    description: Int? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (title == null) 4.dp else 16.dp)) {
            if (title != null) {
                Text(
                    stringResource(title),
                    Modifier.padding(bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (description != null) {
                Text(
                    stringResource(description),
                    Modifier.padding(bottom = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            content()
        }
    }
}

/** A full-width tappable row with a trailing chevron. */
@Composable
private fun LinkRow(label: String, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit) {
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
        Text(label, Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = color)
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChecked)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}
