package com.inndevs.reset.tracker

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inndevs.reset.R
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.SECONDS_PER_DAY
import com.inndevs.reset.domain.MilestoneDraft
import com.inndevs.reset.domain.TrackerDraft
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.defaultMilestones
import com.inndevs.reset.ui.LocalReduceMotion
import com.inndevs.reset.ui.Motion
import com.inndevs.reset.ui.ResetProgressBar
import com.inndevs.reset.ui.appLocale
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
    val initialCategoryName = if (defaultCategory == Category.CUSTOM) "" else categoryLabel(defaultCategory)
    val initialLostTime = remember(trackerKey, locale) {
        tracker?.dailyLostTime?.let {
            val minutes = BigDecimal.valueOf(it.seconds).add(BigDecimal.valueOf(it.nano.toLong(), 9))
                .divide(BigDecimal.valueOf(60), 3, RoundingMode.HALF_UP)
            decimalText(minutes, locale)
        }.orEmpty()
    }
    val initialCost = remember(trackerKey, locale) { tracker?.dailyCost?.let { decimalText(it, locale) }.orEmpty() }
    val initialUse = remember(trackerKey, locale) { tracker?.dailyConsumption?.let { decimalText(it, locale) }.orEmpty() }
    val initialCurrency = remember(trackerKey, locale) {
        tracker?.currency ?: runCatching { Currency.getInstance(locale).currencyCode }.getOrDefault("EUR")
    }
    val initialMilestones = remember(trackerKey) {
        existing?.milestones?.map { MilestoneDraft(it.durationSeconds, it.title) } ?: defaultMilestones
    }
    val initialStart = rememberSaveable(trackerKey) {
        existing?.activeSession?.startedAt?.toEpochMilli() ?: Instant.now().toEpochMilli()
    }
    var category by rememberSaveable(trackerKey) { mutableStateOf(defaultCategory) }
    var name by rememberSaveable(trackerKey) { mutableStateOf(tracker?.name ?: initialCategoryName) }
    var editedName by rememberSaveable(trackerKey) { mutableStateOf(tracker != null) }
    var icon by rememberSaveable(trackerKey) { mutableStateOf(tracker?.icon ?: categoryIcon(defaultCategory)) }
    var color by rememberSaveable(trackerKey) {
        mutableStateOf(tracker?.color ?: trackerPalette[defaultCategory.ordinal])
    }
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
    var showMilestoneEditor by rememberSaveable(trackerKey) { mutableStateOf(false) }
    var editingMilestoneDuration by rememberSaveable(trackerKey) { mutableStateOf<Long?>(null) }
    var error by rememberSaveable(trackerKey) { mutableStateOf<Pair<EditorField, Int>?>(null) }
    var showDiscard by rememberSaveable(trackerKey) { mutableStateOf(false) }
    var failedSaves by remember { mutableIntStateOf(0) }
    val submittedAt = remember { mutableLongStateOf(0L) }
    val fields = remember { EditorField.entries.associateWith { BringIntoViewRequester() } }
    fun clearError(vararg edited: EditorField) {
        if (error?.first in edited) error = null
    }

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
    LaunchedEffect(failedSaves) {
        val field = error?.first
        if (failedSaves > 0 && field != null) {
            withFrameNanos {}
            fields.getValue(field).bringIntoView()
        }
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { input ->
                        name = input.take(100)
                        editedName = true
                        clearError(EditorField.NAME)
                    },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.NAME)),
                    label = { Text(stringResource(R.string.tracker_editor_name)) },
                    isError = error?.first == EditorField.NAME,
                    supportingText = fieldError(error, EditorField.NAME),
                    singleLine = true,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(stringResource(R.string.tracker_editor_time))
                Column(Modifier.bringIntoViewRequester(fields.getValue(EditorField.START))) {
                    TrackerDateTimeField(
                        label = stringResource(R.string.tracker_started),
                        instant = startedAt,
                        onChange = {
                            startedAtMillis = it.toEpochMilli()
                            clearError(EditorField.START, EditorField.TARGET)
                        },
                        min = latestCompletedAt,
                    )
                    DateError(error, EditorField.START)
                }
                if (targetAt != null) {
                    Column(Modifier.bringIntoViewRequester(fields.getValue(EditorField.TARGET))) {
                        TrackerDateTimeField(
                            label = stringResource(R.string.tracker_editor_target),
                            instant = targetAt,
                            onChange = {
                                targetAtMillis = it.toEpochMilli()
                                clearError(EditorField.TARGET)
                            },
                        )
                        DateError(error, EditorField.TARGET)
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
            ExpandableSection(
                label = stringResource(R.string.tracker_editor_appearance),
                expanded = showAppearance,
                onToggle = { showAppearance = !showAppearance },
                summary = { TrackerGlyph(icon, category, tint = trackerAccent(color)) },
            ) {
                TrackerAppearance(icon, color, onIcon = { icon = it }, onColor = { color = it })
            }
            ExpandableSection(
                label = stringResource(R.string.tracker_milestones),
                expanded = showMilestones,
                onToggle = { showMilestones = !showMilestones },
                summary = {
                    Text(
                        NumberFormat.getIntegerInstance(locale).format(milestones.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                milestones.sortedBy { it.durationSeconds }.forEach { milestone ->
                    val title = milestone.title.ifBlank { milestoneDuration(milestone.durationSeconds) }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val editLabel = stringResource(R.string.tracker_editor_edit_milestone, title)
                        Column(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .clickable(onClickLabel = editLabel) {
                                    editingMilestoneDuration = milestone.durationSeconds
                                    showMilestoneEditor = true
                                }
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(title, style = MaterialTheme.typography.bodyMedium)
                            if (milestone.title.isNotBlank()) {
                                Text(
                                    milestoneDuration(milestone.durationSeconds),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { milestones = milestones.filterNot { it == milestone } }) {
                            Icon(Icons.Default.Close, stringResource(R.string.tracker_editor_remove_milestone, title))
                        }
                    }
                }
                TextButton(onClick = {
                    editingMilestoneDuration = null
                    showMilestoneEditor = true
                }) {
                    Text(stringResource(R.string.tracker_editor_add_milestone))
                }
            }
            ExpandableSection(
                label = stringResource(R.string.tracker_estimates),
                expanded = showEstimates,
                onToggle = { showEstimates = !showEstimates },
                summary = {
                    val summary = when {
                        dailyCostText.isNotBlank() -> "${dailyCostText.trim()} ${currency.trim()}"
                        dailyUseText.isNotBlank() -> "${dailyUseText.trim()} ${useUnit.trim()}"
                        else -> ""
                    }.trim()
                    if (summary.isNotEmpty()) {
                        Text(
                            summary,
                            Modifier.widthIn(max = 140.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            ) {
                Text(
                    stringResource(R.string.tracker_estimates_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = dailyCostText,
                    onValueChange = {
                        dailyCostText = it.take(30)
                        clearError(EditorField.COST, EditorField.CURRENCY)
                    },
                    label = { Text(stringResource(R.string.tracker_daily_cost)) },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.COST)),
                    isError = error?.first == EditorField.COST,
                    supportingText = fieldError(error, EditorField.COST),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = {
                        currency = it.uppercase(JavaLocale.ROOT).take(3)
                        clearError(EditorField.CURRENCY)
                    },
                    label = { Text(stringResource(R.string.tracker_currency)) },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.CURRENCY)),
                    isError = error?.first == EditorField.CURRENCY,
                    supportingText = fieldError(error, EditorField.CURRENCY),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = dailyLostTimeText,
                    onValueChange = {
                        dailyLostTimeText = it.take(30)
                        clearError(EditorField.LOST_TIME)
                    },
                    label = { Text(stringResource(R.string.tracker_daily_lost_time)) },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.LOST_TIME)),
                    singleLine = true,
                    isError = error?.first == EditorField.LOST_TIME,
                    supportingText = fieldError(error, EditorField.LOST_TIME),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = dailyUseText,
                    onValueChange = {
                        dailyUseText = it.take(30)
                        clearError(EditorField.USE, EditorField.UNIT)
                    },
                    label = { Text(stringResource(R.string.tracker_daily_use)) },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.USE)),
                    isError = error?.first == EditorField.USE,
                    supportingText = fieldError(error, EditorField.USE),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = useUnit,
                    onValueChange = {
                        useUnit = it.take(40)
                        clearError(EditorField.UNIT)
                    },
                    label = { Text(stringResource(R.string.tracker_use_unit)) },
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(fields.getValue(EditorField.UNIT)),
                    isError = error?.first == EditorField.UNIT,
                    supportingText = fieldError(error, EditorField.UNIT),
                    singleLine = true,
                )
            }
            if (category == Category.ALCOHOL) AlcoholWithdrawalNotice()
        }

        Surface(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
                error?.let { (_, message) ->
                    Text(
                        stringResource(message),
                        modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.medium,
                    onClick = {
                        val parsedCost = parseDecimal(dailyCostText, locale)
                        val parsedUse = parseDecimal(dailyUseText, locale)?.toDouble()
                        val minutes = parseDecimal(dailyLostTimeText, locale)
                        val lostTime = if (dailyLostTimeText == initialLostTime) tracker?.dailyLostTime
                        else minutes?.takeIf { it in BigDecimal.ZERO..BigDecimal.valueOf(1440) }?.let {
                            val seconds = it.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP)
                            Duration.ofSeconds(seconds.toLong())
                        }
                        val currencyCode = currency.trim()
                        val validCurrency = runCatching { Currency.getInstance(currencyCode) }.isSuccess
                        val failure = when {
                            name.isBlank() -> EditorField.NAME to R.string.tracker_editor_name_error
                            latestCompletedAt != null && startedAt < latestCompletedAt ->
                                EditorField.START to R.string.tracker_editor_start_history_error
                            targetAt != null && targetAt != tracker?.targetAt && targetAt <= startedAt ->
                                EditorField.TARGET to R.string.tracker_editor_target_error
                            dailyCostText.isNotBlank() &&
                                (parsedCost == null || parsedCost.signum() < 0 || parsedCost.scale() !in -8..12) ->
                                EditorField.COST to R.string.tracker_bad_number
                            parsedCost != null && !validCurrency -> EditorField.CURRENCY to R.string.tracker_bad_currency
                            dailyLostTimeText.isNotBlank() && lostTime == null ->
                                EditorField.LOST_TIME to R.string.tracker_bad_lost_time
                            dailyUseText.isNotBlank() && (parsedUse == null || parsedUse !in 0.0..1_000_000_000_000.0) ->
                                EditorField.USE to R.string.tracker_bad_number
                            parsedUse != null && useUnit.isBlank() -> EditorField.UNIT to R.string.tracker_bad_unit
                            else -> null
                        }
                        error = failure
                        val tappedAt = SystemClock.uptimeMillis()
                        if (failure != null) {
                            if (failure.first.estimate) showEstimates = true
                            failedSaves++
                        } else if (tappedAt - submittedAt.longValue >= 1000) {
                            submittedAt.longValue = tappedAt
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
                                    milestones = milestones.sortedBy { it.durationSeconds },
                                ),
                            )
                        }
                    },
                ) {
                    Text(stringResource(if (tracker == null) R.string.tracker_editor_create else R.string.tracker_editor_save))
                }
            }
        }
    }

    if (showMilestoneEditor) {
        MilestoneEditorDialog(
            existing = milestones.firstOrNull { it.durationSeconds == editingMilestoneDuration },
            usedDurations = milestones.map { it.durationSeconds }
                .filterNot { it == editingMilestoneDuration }.toSet(),
            onDismiss = { showMilestoneEditor = false },
            onSave = { draft ->
                milestones = milestones.filterNot { it.durationSeconds == editingMilestoneDuration } + draft
                showMilestoneEditor = false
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
private fun fieldError(error: Pair<EditorField, Int>?, field: EditorField): (@Composable () -> Unit)? =
    error?.takeIf { it.first == field }?.let { (_, message) -> { Text(stringResource(message)) } }

@Composable
private fun DateError(error: Pair<EditorField, Int>?, field: EditorField) {
    if (error?.first != field) return
    Text(
        stringResource(error.second),
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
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
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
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
private fun ExpandableSection(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    summary: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            val state = stringResource(if (expanded) R.string.tracker_expanded else R.string.tracker_collapsed)
            val turn by animateFloatAsState(
                if (expanded) 180f else 0f,
                if (LocalReduceMotion.current) snap() else tween(Motion.Quick),
                label = "chevron",
            )
            Surface(
                onClick = onToggle,
                modifier = Modifier.semantics {
                    role = Role.Button
                    stateDescription = state
                    if (expanded) collapse { onToggle(); true } else expand { onToggle(); true }
                },
                color = Color.Transparent,
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    summary()
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        Modifier.graphicsLayer { rotationZ = turn },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
private fun TrackerAppearance(
    icon: String,
    color: String,
    onIcon: (String) -> Unit,
    onColor: (String) -> Unit,
) {
    Text(stringResource(R.string.tracker_editor_icon), style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Category.entries.forEach { candidate ->
            val candidateIcon = categoryIcon(candidate)
            val description = stringResource(R.string.tracker_editor_icon_content, categoryLabel(candidate))
            Box(
                modifier = Modifier.size(48.dp)
                    .background(
                        if (icon == candidateIcon) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        CircleShape,
                    )
                    .selectable(selected = icon == candidateIcon, role = Role.RadioButton, onClick = { onIcon(candidateIcon) })
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (icon == candidateIcon) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                TrackerGlyph(candidateIcon, candidate, tint = tint)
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
    val initialUnit = if (existing == null) MilestoneUnit.DAYS
        else MilestoneUnit.entries.last { existing.durationSeconds % it.seconds == 0L }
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
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    duration == null || duration !in 1..100 * MilestoneUnit.YEARS.seconds ->
                        R.string.tracker_milestone_bad_amount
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
    val text = value.trim()
    if (text.isEmpty()) return null
    val formatter = NumberFormat.getNumberInstance(locale) as DecimalFormat
    formatter.isParseBigDecimal = true
    formatter.isGroupingUsed = false
    val position = ParsePosition(0)
    val parsed = formatter.parse(text, position)
    return (parsed as? BigDecimal)?.takeIf { position.index == text.length }
}
