package com.schneidermayer.reset.tracker

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.MilestoneDraft
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.domain.TrackerDraft
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.domain.defaultMilestones
import com.schneidermayer.reset.ui.ResetProgressBar
import com.schneidermayer.reset.ui.appLocale
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.ParsePosition
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale as JavaLocale
import kotlinx.coroutines.launch

private val milestoneSaver = listSaver<List<MilestoneDraft>, Any>(
    save = { milestones -> milestones.flatMap { listOf(it.durationSeconds, it.title) } },
    restore = { items -> items.chunked(2).map { MilestoneDraft(it[0] as Long, it[1] as String) } },
)

private val accentNames = listOf(
    R.string.tracker_color_teal, R.string.tracker_color_blue,
    R.string.tracker_color_purple, R.string.tracker_color_terracotta,
    R.string.tracker_color_ochre, R.string.tracker_color_berry,
    R.string.tracker_color_olive, R.string.tracker_color_slate,
)

private enum class EditorField(val estimate: Boolean = false) {
    NAME, START, TARGET, COST(true), CURRENCY(true), LOST_TIME(true), USE(true), UNIT(true)
}

/** The milestone dialog's key for a milestone that does not exist yet; real durations are positive. */
private const val NEW_MILESTONE = 0L

@Composable
fun TrackerEditor(
    existing: TrackerRecord?,
    onSave: (TrackerDraft) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialCategory: Category? = null,
) {
    val tracker = existing?.tracker
    val trackerKey = tracker?.id?.toString()
    val locale = appLocale()
    val defaultCategory = tracker?.category ?: initialCategory ?: Category.NICOTINE
    val initialName = tracker?.name ?: if (defaultCategory == Category.CUSTOM) "" else categoryLabel(defaultCategory)
    val initialLostTime = remember(trackerKey, locale) {
        tracker?.dailyLostTime?.let {
            decimalText(BigDecimal.valueOf(it.toMillis(), 3).divide(BigDecimal.valueOf(60), 3, RoundingMode.HALF_UP), locale)
        }.orEmpty()
    }
    val initialCost = remember(trackerKey, locale) { tracker?.dailyCost?.let { decimalText(it, locale) }.orEmpty() }
    val initialUse = remember(trackerKey, locale) { tracker?.dailyConsumption?.let { decimalText(it, locale) }.orEmpty() }
    val initialCurrency = remember(trackerKey, locale) {
        tracker?.currency ?: runCatching { Currency.getInstance(locale).currencyCode }.getOrDefault("EUR")
    }
    val initialMilestones = remember(trackerKey) {
        existing?.milestones?.map { MilestoneDraft(it.durationSeconds, it.title) }?.sortedBy { it.durationSeconds }
            ?: defaultMilestones
    }
    val initialStart = rememberSaveable(trackerKey) {
        existing?.activeSession?.startedAt?.toEpochMilli() ?: Instant.now().toEpochMilli()
    }
    var category by rememberSaveable(trackerKey) { mutableStateOf(defaultCategory) }
    var name by rememberSaveable(trackerKey) { mutableStateOf(initialName) }
    var editedName by rememberSaveable(trackerKey) { mutableStateOf(tracker != null) }
    var icon by rememberSaveable(trackerKey) { mutableStateOf(tracker?.icon ?: categoryIcon(defaultCategory)) }
    var color by rememberSaveable(trackerKey) { mutableStateOf(tracker?.color ?: trackerPalette[defaultCategory.ordinal]) }
    var startedAtMillis by rememberSaveable(trackerKey) { mutableStateOf(initialStart) }
    var targetAtMillis by rememberSaveable(trackerKey) { mutableStateOf(tracker?.targetAt?.toEpochMilli()) }
    var dailyCostText by rememberSaveable(trackerKey) { mutableStateOf(initialCost) }
    var dailyLostTimeText by rememberSaveable(trackerKey) { mutableStateOf(initialLostTime) }
    var currency by rememberSaveable(trackerKey) { mutableStateOf(initialCurrency) }
    var dailyUseText by rememberSaveable(trackerKey) { mutableStateOf(initialUse) }
    var useUnit by rememberSaveable(trackerKey) { mutableStateOf(tracker?.consumptionUnit.orEmpty()) }
    var milestones by rememberSaveable(trackerKey, stateSaver = milestoneSaver) { mutableStateOf(initialMilestones) }
    var showAppearance by rememberSaveable(trackerKey) { mutableStateOf(false) }
    var showMilestones by rememberSaveable(trackerKey) { mutableStateOf(false) }
    var showEstimates by rememberSaveable(trackerKey) {
        mutableStateOf(tracker?.dailyConsumption != null || tracker?.dailyCost != null || tracker?.dailyLostTime != null)
    }
    var editingMilestone by rememberSaveable(trackerKey) { mutableStateOf<Long?>(null) }
    var error by rememberSaveable(trackerKey) { mutableStateOf<Pair<EditorField, Int>?>(null) }
    var showDiscard by rememberSaveable(trackerKey) { mutableStateOf(false) }
    var submittedAt by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val fields = remember { EditorField.entries.associateWith { BringIntoViewRequester() } }
    fun clearError(vararg edited: EditorField) {
        if (error?.first in edited) error = null
    }
    fun Modifier.field(field: EditorField) = bringIntoViewRequester(fields.getValue(field))
    fun errorOf(field: EditorField) = error?.takeIf { it.first == field }?.second

    val startedAt = Instant.ofEpochMilli(startedAtMillis)
    val latestCompletedAt = existing?.sessions?.mapNotNull { it.endedAt }?.maxOrNull()
    val targetAt = targetAtMillis?.let(Instant::ofEpochMilli)
    // A new tracker's name, icon and colour follow the category until they are edited.
    val dirty = startedAtMillis != initialStart || targetAtMillis != tracker?.targetAt?.toEpochMilli() ||
        dailyCostText != initialCost || dailyLostTimeText != initialLostTime || currency != initialCurrency ||
        dailyUseText != initialUse || useUnit != tracker?.consumptionUnit.orEmpty() ||
        milestones.toSet() != initialMilestones.toSet() ||
        if (tracker == null) {
            category != defaultCategory || (editedName && name.isNotBlank()) || icon != categoryIcon(category) ||
                color != trackerPalette[category.ordinal]
        } else {
            name != tracker.name || category != tracker.category || icon != tracker.icon || color != tracker.color
        }
    BackHandler(enabled = dirty) { showDiscard = true }

    fun save() {
        val parsedCost = parseDecimal(dailyCostText, locale)
        val parsedUse = parseDecimal(dailyUseText, locale)?.toDouble()
        val lostTime = if (dailyLostTimeText == initialLostTime) tracker?.dailyLostTime
        else parseDecimal(dailyLostTimeText, locale)?.takeIf { it in BigDecimal.ZERO..BigDecimal.valueOf(1440) }?.let {
            Duration.ofSeconds(it.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP).toLong())
        }
        val currencyCode = currency.trim()
        val failure = when {
            name.isBlank() -> EditorField.NAME to R.string.tracker_editor_name_error
            latestCompletedAt != null && startedAt < latestCompletedAt ->
                EditorField.START to R.string.tracker_editor_start_history_error
            targetAt != null && targetAt != tracker?.targetAt && targetAt <= startedAt ->
                EditorField.TARGET to R.string.tracker_editor_target_error
            dailyCostText.isNotBlank() &&
                (parsedCost == null || parsedCost.signum() < 0 || parsedCost.scale() !in -8..12) ->
                EditorField.COST to R.string.tracker_bad_number
            parsedCost != null && runCatching { Currency.getInstance(currencyCode) }.isFailure ->
                EditorField.CURRENCY to R.string.tracker_bad_currency
            dailyLostTimeText.isNotBlank() && lostTime == null -> EditorField.LOST_TIME to R.string.tracker_bad_lost_time
            dailyUseText.isNotBlank() && (parsedUse == null || parsedUse !in 0.0..1_000_000_000_000.0) ->
                EditorField.USE to R.string.tracker_bad_number
            parsedUse != null && useUnit.isBlank() -> EditorField.UNIT to R.string.tracker_bad_unit
            else -> null
        }
        error = failure
        if (failure != null) {
            if (failure.first.estimate) showEstimates = true
            scope.launch {
                withFrameNanos {}
                fields.getValue(failure.first).bringIntoView()
            }
            return
        }
        // Ignores a second tap while the first save is still leaving the screen.
        val tappedAt = SystemClock.uptimeMillis()
        if (tappedAt - submittedAt < 1000) return
        submittedAt = tappedAt
        onSave(
            TrackerDraft(
                name = name.trim(),
                category = category,
                icon = icon,
                color = color,
                startedAt = startedAt,
                targetAt = targetAt,
                dailyConsumption = parsedUse,
                consumptionUnit = useUnit.trim().takeIf { parsedUse != null },
                dailyCost = parsedCost,
                dailyLostTime = lostTime,
                currency = currencyCode.takeIf { parsedCost != null },
                milestones = milestones,
            ),
        )
    }

    Column(modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TrackerScreenBar(
            title = stringResource(if (tracker == null) R.string.tracker_editor_add else R.string.tracker_editor_edit),
            onBack = { if (dirty) showDiscard = true else onBack() },
        )

        Column(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            EditorPreview(name, icon, category, color)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.tracker_editor_category))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Category.entries.forEach { candidate ->
                        val categoryName = categoryLabel(candidate)
                        FilterChip(
                            selected = category == candidate,
                            onClick = {
                                if (!editedName) name = if (candidate == Category.CUSTOM) "" else categoryName
                                if (icon == categoryIcon(category)) icon = categoryIcon(candidate)
                                if (color == trackerPalette[category.ordinal]) color = trackerPalette[candidate.ordinal]
                                category = candidate
                            },
                            label = { Text(categoryName) },
                            leadingIcon = { TrackerGlyph(categoryIcon(candidate), candidate, Modifier.size(17.dp)) },
                        )
                    }
                }
                EditorTextField(
                    name, R.string.tracker_editor_name, errorOf(EditorField.NAME), Modifier.field(EditorField.NAME),
                ) {
                    name = it.take(100)
                    editedName = true
                    clearError(EditorField.NAME)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(stringResource(R.string.tracker_editor_time))
                Column(Modifier.field(EditorField.START)) {
                    TrackerDateTimeField(
                        label = stringResource(R.string.tracker_started),
                        instant = startedAt,
                        onChange = {
                            startedAtMillis = it.toEpochMilli()
                            clearError(EditorField.START, EditorField.TARGET)
                        },
                        min = latestCompletedAt,
                    )
                    FieldError(errorOf(EditorField.START))
                }
                if (targetAt != null) {
                    Column(Modifier.field(EditorField.TARGET)) {
                        TrackerDateTimeField(
                            label = stringResource(R.string.tracker_editor_target),
                            instant = targetAt,
                            onChange = {
                                targetAtMillis = it.toEpochMilli()
                                clearError(EditorField.TARGET)
                            },
                        )
                        FieldError(errorOf(EditorField.TARGET))
                    }
                    TextButton(onClick = {
                        targetAtMillis = null
                        clearError(EditorField.TARGET)
                    }) {
                        Text(stringResource(R.string.tracker_editor_remove_target))
                    }
                } else {
                    TextButton(onClick = {
                        targetAtMillis = maxOf(startedAt, Instant.now()).plus(30, ChronoUnit.DAYS).toEpochMilli()
                    }) {
                        Text(stringResource(R.string.tracker_editor_set_target))
                    }
                }
            }
            if (category == Category.ALCOHOL) AlcoholWithdrawalNotice()
            ExpandableSection(R.string.tracker_editor_appearance, showAppearance, { showAppearance = !showAppearance }) {
                TrackerAppearance(icon, color, onIcon = { icon = it }, onColor = { color = it })
            }
            ExpandableSection(R.string.tracker_milestones, showMilestones, { showMilestones = !showMilestones }) {
                milestones.forEach { milestone ->
                    val duration = milestoneDuration(milestone.durationSeconds)
                    val title = milestone.title.ifBlank { duration }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .clickable(onClickLabel = stringResource(R.string.tracker_editor_edit_milestone, title)) {
                                    editingMilestone = milestone.durationSeconds
                                }
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(title, style = MaterialTheme.typography.bodyMedium)
                            if (milestone.title.isNotBlank()) {
                                Text(
                                    duration,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { milestones = milestones - milestone }) {
                            Icon(Icons.Default.Close, stringResource(R.string.tracker_editor_remove_milestone, title))
                        }
                    }
                }
                TextButton(onClick = { editingMilestone = NEW_MILESTONE }) {
                    Text(stringResource(R.string.tracker_editor_add_milestone))
                }
            }
            ExpandableSection(R.string.tracker_estimates, showEstimates, { showEstimates = !showEstimates }) {
                Text(
                    stringResource(R.string.tracker_estimates_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EditorTextField(
                    dailyCostText, R.string.tracker_daily_cost, errorOf(EditorField.COST),
                    Modifier.field(EditorField.COST), decimal = true,
                ) {
                    dailyCostText = it.take(30)
                    clearError(EditorField.COST, EditorField.CURRENCY)
                }
                EditorTextField(
                    currency, R.string.tracker_currency, errorOf(EditorField.CURRENCY),
                    Modifier.field(EditorField.CURRENCY),
                ) {
                    currency = it.uppercase(JavaLocale.ROOT).take(3)
                    clearError(EditorField.CURRENCY)
                }
                EditorTextField(
                    dailyLostTimeText, R.string.tracker_daily_lost_time, errorOf(EditorField.LOST_TIME),
                    Modifier.field(EditorField.LOST_TIME), decimal = true,
                ) {
                    dailyLostTimeText = it.take(30)
                    clearError(EditorField.LOST_TIME)
                }
                EditorTextField(
                    dailyUseText, R.string.tracker_daily_use, errorOf(EditorField.USE),
                    Modifier.field(EditorField.USE), decimal = true,
                ) {
                    dailyUseText = it.take(30)
                    clearError(EditorField.USE, EditorField.UNIT)
                }
                EditorTextField(
                    useUnit, R.string.tracker_use_unit, errorOf(EditorField.UNIT), Modifier.field(EditorField.UNIT),
                ) {
                    useUnit = it.take(40)
                    clearError(EditorField.UNIT)
                }
            }
        }

        Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 12.dp)) {
            Button(
                onClick = { save() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(stringResource(if (tracker == null) R.string.tracker_editor_create else R.string.tracker_editor_save))
            }
        }
    }

    editingMilestone?.let { editing ->
        MilestoneEditorDialog(
            existing = milestones.firstOrNull { it.durationSeconds == editing },
            usedDurations = milestones.map { it.durationSeconds }.toSet() - editing,
            onDismiss = { editingMilestone = null },
            onSave = { draft ->
                milestones = (milestones.filterNot { it.durationSeconds == editing } + draft).sortedBy { it.durationSeconds }
                editingMilestone = null
            },
        )
    }
    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    onBack()
                }) { Text(stringResource(R.string.discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.discard_keep)) }
            },
        )
    }
}

@Composable
private fun FieldError(message: Int?) {
    if (message != null) {
        Text(
            stringResource(message),
            Modifier.padding(start = 16.dp, top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun EditorTextField(
    value: String,
    label: Int,
    error: Int?,
    modifier: Modifier,
    decimal: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = error?.let { message ->
            { Text(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        },
        singleLine = true,
        keyboardOptions = if (decimal) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
    )
}

/** A miniature dashboard card that follows the form; the fields below carry the same facts for TalkBack. */
@Composable
private fun EditorPreview(name: String, icon: String, category: Category, color: String) {
    val accent = trackerAccent(color)
    val categoryName = categoryLabel(category)
    Surface(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 17.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(
                    Modifier.size(44.dp).background(accent.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) { TrackerGlyph(icon, category, tint = accent) }
                Column(Modifier.weight(1f)) {
                    Text(
                        name.ifBlank { categoryName },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (name.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (name.isNotBlank() && name.trim() != categoryName) {
                        Text(
                            categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            ResetProgressBar(0.4f, accent, MaterialTheme.colorScheme.surfaceContainerHighest)
        }
    }
}

@Composable
internal fun TrackerScreenBar(onBack: () -> Unit, title: String? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.tracker_back))
        }
        Box(Modifier.weight(1f).padding(start = 6.dp)) {
            if (title != null) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
        }
        actions()
    }
}

@Composable
internal fun SectionLabel(label: String) {
    Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun ExpandableSection(label: Int, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val state = stringResource(if (expanded) R.string.tracker_expanded else R.string.tracker_collapsed)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics {
                        stateDescription = state
                        if (expanded) collapse { onToggle(); true } else expand { onToggle(); true }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { content() }
            }
        }
    }
}

@Composable
private fun TrackerAppearance(icon: String, color: String, onIcon: (String) -> Unit, onColor: (String) -> Unit) {
    Text(stringResource(R.string.tracker_editor_icon), style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Category.entries.forEach { candidate ->
            val candidateIcon = categoryIcon(candidate)
            val selected = icon == candidateIcon
            val description = stringResource(R.string.tracker_editor_icon_content, categoryLabel(candidate))
            Box(
                modifier = Modifier.size(48.dp)
                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, CircleShape)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onIcon(candidateIcon) })
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                TrackerGlyph(
                    candidateIcon, candidate,
                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Text(stringResource(R.string.tracker_editor_color), style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        trackerPalette.forEachIndexed { index, accent ->
            val description = stringResource(accentNames[index])
            val selected = color.equals(accent, ignoreCase = true)
            val swatch = trackerColor(accent)
            Box(
                modifier = Modifier.size(48.dp)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onColor(accent) })
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(34.dp).background(swatch, CircleShape)
                        .border(if (selected) 2.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Default.Check, contentDescription = null, Modifier.size(18.dp),
                            tint = if (swatch.luminance() > 0.42f) Color.Black else Color.White,
                        )
                    }
                }
            }
        }
    }
}

private enum class MilestoneUnit(val seconds: Long, val label: Int) {
    SECONDS(1, R.string.tracker_unit_seconds),
    MINUTES(SECONDS_PER_MINUTE, R.string.tracker_unit_minutes),
    HOURS(SECONDS_PER_HOUR, R.string.tracker_unit_hours),
    DAYS(SECONDS_PER_DAY, R.string.tracker_unit_days),
    YEARS(365 * SECONDS_PER_DAY, R.string.tracker_unit_years),
}

@Composable
private fun MilestoneEditorDialog(
    existing: MilestoneDraft?,
    usedDurations: Set<Long>,
    onDismiss: () -> Unit,
    onSave: (MilestoneDraft) -> Unit,
) {
    val initialUnit = existing?.let { MilestoneUnit.entries.last { unit -> it.durationSeconds % unit.seconds == 0L } }
        ?: MilestoneUnit.DAYS
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var amount by rememberSaveable {
        mutableStateOf(existing?.let { (it.durationSeconds / initialUnit.seconds).toString() }.orEmpty())
    }
    var unit by rememberSaveable { mutableStateOf(initialUnit) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (existing == null) R.string.tracker_editor_add_milestone
                    else R.string.tracker_editor_edit_milestone_title),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text(stringResource(R.string.tracker_milestone_title)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it.filter(Char::isDigit).take(10)
                        error = null
                    },
                    label = { Text(stringResource(R.string.tracker_milestone_amount)) },
                    modifier = Modifier.fillMaxWidth(),
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(stringResource(message)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MilestoneUnit.entries.forEach { candidate ->
                        FilterChip(
                            selected = unit == candidate,
                            onClick = {
                                unit = candidate
                                error = null
                            },
                            label = { Text(stringResource(candidate.label)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val duration = amount.toLongOrNull()?.times(unit.seconds)
                error = when {
                    duration == null || duration !in 1..100 * MilestoneUnit.YEARS.seconds -> R.string.tracker_milestone_bad_amount
                    duration in usedDurations -> R.string.tracker_milestone_duplicate
                    else -> null
                }
                if (duration != null && error == null) onSave(MilestoneDraft(duration, title.trim()))
            }) {
                Text(stringResource(if (existing == null) R.string.tracker_editor_add_milestone else R.string.tracker_dialog_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.tracker_editor_cancel)) }
        },
    )
}

private fun decimalText(amount: Number, locale: JavaLocale): String =
    NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = 340
    }.format(amount)

private fun parseDecimal(value: String, locale: JavaLocale): BigDecimal? {
    val text = value.trim().ifEmpty { return null }
    val formatter = (NumberFormat.getNumberInstance(locale) as DecimalFormat).apply {
        isParseBigDecimal = true
        isGroupingUsed = false
    }
    val position = ParsePosition(0)
    return (formatter.parse(text, position) as? BigDecimal)?.takeIf { position.index == text.length }
}
