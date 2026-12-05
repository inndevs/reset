package com.inndevs.reset

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.inndevs.reset.dashboard.Dashboard
import com.inndevs.reset.insights.StatisticsScreen
import com.inndevs.reset.insights.TimelineScreen
import com.inndevs.reset.settings.AboutScreen
import com.inndevs.reset.settings.SettingsScreen
import com.inndevs.reset.tracker.TrackerDetail
import com.inndevs.reset.tracker.TrackerEditor
import com.inndevs.reset.ui.ResetTheme
import com.inndevs.reset.ui.resetDarkTheme
import com.inndevs.reset.widget.WidgetUpdates
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: ResetViewModel by viewModels()
    private val widgetTracker = MutableStateFlow<UUID?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) acceptWidgetIntent(intent)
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
    val busy by model.busy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val now by liveInstant()

    val all = records.orEmpty()
    val active = all.filter { it.tracker.archivedAt == null }
    fun open(id: UUID) = nav.navigate("tracker/$id") { launchSingleTop = true }
    fun addTracker() {
        if (!busy) nav.navigate("new") { launchSingleTop = true }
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
                    onClick = ::addTracker,
                    text = { Text(addLabel) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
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
                if (records == null) CenteredLoading()
                else Dashboard(active, now, preferences, ::open, { ids -> model.change { reorder(ids) } }, ::addTracker)
            }
            composable(Tab.Statistics.route) { StatisticsScreen(all, now, ::open) }
            composable(Tab.Timeline.route) {
                TimelineScreen(
                    all, now, ::open,
                    onAddJournal = { id, note -> model.change(R.string.journal_saved) { addJournalEntry(id, note) } },
                    onDeleteJournal = { id -> model.change { deleteJournalEntry(id) } },
                )
            }
            composable(Tab.Settings.route) {
                SettingsScreen(
                    settings = preferences,
                    archived = all.filter { it.tracker.archivedAt != null },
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
                )
            }
            composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
            composable("new") {
                TrackerEditor(
                    existing = null,
                    onSave = { draft -> model.change(R.string.tracker_added, onComplete = { nav.popBackStack() }) { create(draft) } },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("tracker/{id}") { entry ->
                val id = parseId(entry.arguments?.getString("id"))
                val selected = all.firstOrNull { it.tracker.id == id }
                when {
                    records == null -> CenteredLoading()
                    selected == null -> LaunchedEffect(Unit) { nav.popBackStack() }
                    else -> TrackerDetail(
                        details = selected,
                        now = now,
                        onEdit = { nav.navigate("edit/$id") { launchSingleTop = true } },
                        onReset = { time, note ->
                            model.change(R.string.session_restarted) { reset(selected.tracker.id, time, note) }
                        },
                        onArchive = {
                            val archived = selected.tracker.archivedAt == null
                            model.change(onComplete = { nav.popBackStack() }) { setArchived(selected.tracker.id, archived) }
                        },
                        onBack = { nav.popBackStack() },
                        onDelete = { model.change { deleteTracker(selected.tracker.id) } },
                        showSeconds = preferences.seconds,
                    )
                }
            }
            composable("edit/{id}") { entry ->
                val id = parseId(entry.arguments?.getString("id"))
                val selected = all.firstOrNull { it.tracker.id == id }
                when {
                    records == null -> CenteredLoading()
                    selected == null -> LaunchedEffect(Unit) { nav.popBackStack() }
                    else -> TrackerEditor(
                        existing = selected,
                        onSave = { draft ->
                            model.change(R.string.edit_completed, onComplete = { nav.popBackStack() }) { update(selected.tracker.id, draft) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CenteredLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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
private fun liveInstant(): androidx.compose.runtime.State<Instant> {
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
