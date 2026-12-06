package com.inndevs.reset

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.inndevs.reset.dashboard.Dashboard
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.RiloMood
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.settledCelebrations
import com.inndevs.reset.insights.StatisticsScreen
import com.inndevs.reset.insights.TimelineScreen
import com.inndevs.reset.settings.AboutScreen
import com.inndevs.reset.settings.SettingsScreen
import com.inndevs.reset.tracker.TrackerDetail
import com.inndevs.reset.tracker.TrackerEditor
import com.inndevs.reset.ui.CompanionState
import com.inndevs.reset.ui.LocalCompanion
import com.inndevs.reset.ui.ResetTheme
import com.inndevs.reset.ui.Rilo
import com.inndevs.reset.ui.RiloPalette
import com.inndevs.reset.ui.resetDarkTheme
import com.inndevs.reset.widget.WidgetUpdates
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: ResetViewModel by viewModels()
    private val widgetTracker = MutableStateFlow<UUID?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // An activity that is rebuilt from Recents gets its first intent again; a widget tap must not replay.
        if (savedInstanceState == null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            acceptWidgetIntent(intent)
        }
        WidgetUpdates.schedule(applicationContext)
        setContent {
            val preferences by model.settings.collectAsStateWithLifecycle()
            val dark = resetDarkTheme(preferences.theme)
            LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            ResetTheme(dark) {
                val openTracker by widgetTracker.collectAsStateWithLifecycle()
                ResetApp(model, preferences, openTracker) { widgetTracker.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptWidgetIntent(intent)
    }

    private fun acceptWidgetIntent(intent: Intent) {
        widgetTracker.value = parseId(intent.getStringExtra(WidgetUpdates.EXTRA_TRACKER_ID))
        intent.removeExtra(WidgetUpdates.EXTRA_TRACKER_ID)
    }
}

private enum class Tab(val route: String, val label: Int, val icon: ImageVector?) {
    Dashboard("dashboard", R.string.tab_dashboard, Icons.Outlined.Home),
    Statistics("statistics", R.string.tab_statistics, null),
    Timeline("timeline", R.string.tab_timeline, Icons.Outlined.DateRange),
    Settings("settings", R.string.tab_settings, Icons.Outlined.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetApp(
    model: ResetViewModel,
    preferences: DisplaySettings,
    widgetTracker: UUID?,
    onWidgetOpened: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = Tab.entries.firstOrNull { it.route == backStack?.destination?.route }
    val records by model.records.collectAsStateWithLifecycle()
    val celebrated by model.celebrated.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    // The second is read only inside the screens that count it, so the shell is not recomposed by it.
    val clock = liveInstant()
    val minute by remember(clock) { derivedStateOf { Math.floorDiv(clock.value.epochSecond, 60L) } }

    val all = remember(records) { records.orEmpty() }
    val active = remember(all) { all.filter { it.tracker.archivedAt == null } }
    val archived = remember(all) { all.filter { it.tracker.archivedAt != null } }
    val loaded = records != null && celebrated != null
    val companion = remember(preferences.companion, celebrated) {
        CompanionState(preferences.companion, celebrated.orEmpty(), model::markCelebrated)
    }
    var fabExpanded by remember { mutableStateOf(true) }

    fun open(id: UUID) = nav.navigate("tracker/$id") { launchSingleTop = true }
    fun addTracker(category: Category? = null) {
        if (!busy) nav.navigate(if (category == null) "new" else "new?category=${category.name}") { launchSingleTop = true }
    }
    /** Leaves [entry] once its change is saved, unless the screen was already left in the meantime. */
    fun leave(entry: NavBackStackEntry) {
        if (nav.currentBackStackEntry?.id == entry.id) nav.popBackStack()
    }

    LaunchedEffect(records, celebrated, minute) {
        val known = records ?: return@LaunchedEffect
        val stored = celebrated ?: return@LaunchedEffect
        val at = Instant.now()
        val settled = withContext(Dispatchers.Default) { settledCelebrations(known, at, stored) }
        if (settled != stored) model.settleCelebrations(known, at)
    }

    LaunchedEffect(widgetTracker, backStack == null, records == null) {
        if (widgetTracker != null && backStack != null && records != null) {
            if (records.orEmpty().any { it.tracker.id == widgetTracker }) open(widgetTracker)
            onWidgetOpened()
        }
    }
    LaunchedEffect(message) {
        val text = message?.let(context::getString) ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        model.clearMessage()
    }

    CompositionLocalProvider(LocalCompanion provides companion) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                if (current != null) {
                    val home = current == Tab.Dashboard
                    TopAppBar(
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (home) {
                                    Image(painterResource(R.drawable.reset_icon), null, Modifier.size(34.dp))
                                }
                                Text(
                                    stringResource(if (home) R.string.app_name else current.label),
                                    modifier = Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = if (home) 2.7.sp else (-0.3).sp,
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    )
                }
            },
            bottomBar = {
                if (current != null) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Tab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = current == tab,
                                    onClick = {
                                        if (current != tab) nav.navigate(tab.route) {
                                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { TabIcon(tab) },
                                    label = { Text(stringResource(tab.label), maxLines = 2) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (current == Tab.Dashboard && active.isNotEmpty()) {
                    val addLabel = stringResource(R.string.add_tracker)
                    ExtendedFloatingActionButton(
                        onClick = { addTracker() },
                        text = { Text(addLabel) },
                        // Collapsed, the icon is all that is left to carry the label.
                        icon = { Icon(Icons.Default.Add, contentDescription = addLabel.takeUnless { fabExpanded }) },
                        expanded = fabExpanded,
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
            floatingActionButtonPosition = FabPosition.End,
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = Tab.Dashboard.route,
                modifier = Modifier.padding(padding).fillMaxSize(),
                enterTransition = { fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 28 } },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { fadeOut(tween(120)) + slideOutVertically(tween(180)) { it / 28 } },
            ) {
                composable(Tab.Dashboard.route) {
                    if (!loaded) CenteredLoading()
                    else Dashboard(
                        records = active,
                        now = clock.value,
                        settings = preferences,
                        // A tracker opened from its widget celebrates on its own screen, not here on the way.
                        celebrate = widgetTracker == null,
                        onOpen = ::open,
                        onReorder = { ids -> model.change { reorder(ids) } },
                        onAddCategory = { addTracker(it) },
                        onFabExpanded = { fabExpanded = it },
                    )
                }
                composable(Tab.Statistics.route) {
                    if (records == null) CenteredLoading()
                    else StatisticsScreen(all, rememberMinuteInstant(all, minute), ::open, onAdd = { addTracker() })
                }
                composable(Tab.Timeline.route) {
                    if (records == null) CenteredLoading()
                    else TimelineScreen(
                        all, rememberMinuteInstant(all, minute), ::open,
                        onAddJournal = { id, note -> model.change(R.string.journal_saved) { addJournalEntry(id, note) } },
                        onDeleteJournal = { id -> model.change { deleteJournalEntry(id) } },
                    )
                }
                composable(Tab.Settings.route) {
                    SettingsScreen(
                        settings = preferences,
                        archived = archived,
                        busy = busy,
                        onTheme = model::setTheme,
                        onCompact = model::setCompact,
                        onSeconds = model::setSeconds,
                        onEstimates = model::setEstimates,
                        onOpen = ::open,
                        onAbout = { nav.navigate("about") { launchSingleTop = true } },
                        onExport = model::backup,
                        onImport = model::restore,
                        onDelete = { model.deleteLocalData() },
                        companion = preferences.companion,
                        onCompanion = model::setCompanion,
                    )
                }
                // A screen that is on its way out still takes taps, so every pop asks first whether it is still in front.
                composable("about") { AboutScreen(onBack = dropUnlessResumed { nav.popBackStack() }) }
                composable(
                    "new?category={category}",
                    arguments = listOf(
                        navArgument("category") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val category = entry.arguments?.getString("category")
                    TrackerEditor(
                        existing = null,
                        onSave = { draft ->
                            model.change(R.string.tracker_added, dropIfBusy = true, onComplete = { leave(entry) }) { create(draft) }
                        },
                        onBack = dropUnlessResumed { nav.popBackStack() },
                        initialCategory = Category.entries.firstOrNull { it.name == category },
                    )
                }
                composable("tracker/{id}") { entry ->
                    val id = parseId(entry.arguments?.getString("id"))
                    val selected = all.firstOrNull { it.tracker.id == id }
                    when {
                        !loaded -> CenteredLoading()
                        selected == null -> LaunchedEffect(Unit) { leave(entry) }
                        else -> TrackerDetail(
                            details = selected,
                            now = clock.value,
                            onEdit = { nav.navigate("edit/$id") { launchSingleTop = true } },
                            onReset = { time, note ->
                                model.change(R.string.session_restarted) { reset(selected.tracker.id, time, note) }
                            },
                            onArchive = {
                                val archive = selected.tracker.archivedAt == null
                                model.change(onComplete = { leave(entry) }) { setArchived(selected.tracker.id, archive) }
                            },
                            onBack = dropUnlessResumed { nav.popBackStack() },
                            onDelete = { model.change { deleteTracker(selected.tracker.id) } },
                            showSeconds = preferences.seconds,
                            onJournal = { note ->
                                model.change(R.string.journal_saved) { addJournalEntry(selected.tracker.id, note) }
                            },
                        )
                    }
                }
                composable("edit/{id}") { entry ->
                    val id = parseId(entry.arguments?.getString("id"))
                    val selected = all.firstOrNull { it.tracker.id == id }
                    when {
                        records == null -> CenteredLoading()
                        selected == null -> LaunchedEffect(Unit) { leave(entry) }
                        else -> TrackerEditor(
                            existing = selected,
                            onSave = { draft ->
                                model.change(R.string.edit_completed, dropIfBusy = true, onComplete = { leave(entry) }) {
                                    update(selected.tracker.id, draft)
                                }
                            },
                            onBack = dropUnlessResumed { nav.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The clock for a screen that shows no seconds. It moves with each [minute] and with every
 * change to [records], so a start that was just saved is never ahead of it.
 */
@Composable
private fun rememberMinuteInstant(records: List<TrackerRecord>, minute: Long): Instant =
    remember(records, minute) { Instant.now() }

/** Loading is usually over before anything needs to be shown, so the indicator waits a moment. */
@Composable
private fun CenteredLoading() {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        late = true
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(late, enter = fadeIn(tween(180)), exit = fadeOut(tween(120))) {
            if (LocalCompanion.current.enabled) Rilo(RiloMood.CALM, Modifier.size(64.dp), RiloPalette.surface())
            else CircularProgressIndicator()
        }
    }
}

@Composable
private fun TabIcon(tab: Tab) {
    val icon = tab.icon
    if (icon != null) {
        Icon(icon, contentDescription = null)
    } else {
        val tint = androidx.compose.material3.LocalContentColor.current
        Canvas(Modifier.size(24.dp)) {
            listOf(0.36f, 0.62f, 0.86f).forEachIndexed { index, height ->
                val x = size.width * (index + 1) / 4
                drawLine(tint, Offset(x, size.height * 0.87f), Offset(x, size.height * (1.03f - height)),
                    strokeWidth = 2.45.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun liveInstant(): State<Instant> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(Instant.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val millis = System.currentTimeMillis()
                value = Instant.ofEpochMilli(millis)
                delay(1_000 - Math.floorMod(millis, 1_000L))
            }
        }
    }
}

private fun parseId(value: String?): UUID? = value?.let { runCatching { UUID.fromString(it) }.getOrNull() }
