package com.inndevs.reset

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inndevs.reset.domain.ResetRepository
import com.inndevs.reset.domain.TrackerRecord
import com.inndevs.reset.domain.settledCelebrations
import com.inndevs.reset.widget.WidgetUpdates
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.resetPreferences by preferencesDataStore("reset_preferences")
private val themeKey = stringPreferencesKey("theme")
private val compactKey = booleanPreferencesKey("compact")
private val secondsKey = booleanPreferencesKey("seconds")
private val estimatesKey = booleanPreferencesKey("estimates")
private val companionKey = booleanPreferencesKey("companion")
private val celebratedKey = stringSetPreferencesKey("celebrated")

/** A picked backup is read into memory as a whole, so anything longer than this is not a backup. */
private const val MAX_IMPORT_CHARS = 16 * 1024 * 1024

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class DisplaySettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val compact: Boolean = false,
    val seconds: Boolean = false,
    val estimates: Boolean = true,
    val companion: Boolean = true,
)

/** Entries of the form "<session id>:<seconds>"; the highest value of a session counts and anything else is skipped. */
internal fun decodeCelebrated(entries: Set<String>?): Map<UUID, Long> = buildMap {
    for (entry in entries.orEmpty()) {
        val session = runCatching { UUID.fromString(entry.substringBeforeLast(':')) }.getOrNull() ?: continue
        val seconds = entry.substringAfterLast(':').toLongOrNull() ?: continue
        put(session, maxOf(seconds, get(session) ?: seconds))
    }
}

internal fun encodeCelebrated(celebrated: Map<UUID, Long>): Set<String> =
    celebrated.mapTo(HashSet()) { (session, seconds) -> "$session:$seconds" }

private fun MutablePreferences.setCelebrated(celebrated: Map<UUID, Long>) {
    if (celebrated.isEmpty()) remove(celebratedKey) else this[celebratedKey] = encodeCelebrated(celebrated)
}

@HiltViewModel
class ResetViewModel @Inject constructor(
    private val repository: ResetRepository,
    @ApplicationContext applicationContext: Context,
) : ViewModel() {
    private val context = applicationContext
    val records = repository.records
        .catch { showMessage(R.string.data_error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as List<TrackerRecord>?)

    private val preferences = context.resetPreferences.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }

    val settings = preferences
        .map { values ->
            DisplaySettings(
                theme = ThemeMode.entries.firstOrNull { it.name == values[themeKey] } ?: ThemeMode.SYSTEM,
                compact = values[compactKey] ?: false,
                seconds = values[secondsKey] ?: false,
                estimates = values[estimatesKey] ?: true,
                companion = values[companionKey] ?: true,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DisplaySettings())

    /**
     * The highest celebrated milestone of each session, in seconds; null until it has been
     * read. It is not part of a backup and goes with "Delete local data".
     */
    val celebrated = preferences
        .map { decodeCelebrated(it[celebratedKey]) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as Map<UUID, Long>?)

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    /** One operation at a time, so a queued change never runs inside an import or a deletion. */
    private val operations = Mutex()

    /** Operations that are running or waiting. Main thread only. */
    private var pending = 0

    private val _message = MutableStateFlow<Int?>(null)
    val message = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun setTheme(theme: ThemeMode) = preference { it[themeKey] = theme.name }
    fun setCompact(enabled: Boolean) = preference { it[compactKey] = enabled }
    fun setSeconds(enabled: Boolean) = preference { it[secondsKey] = enabled }
    fun setEstimates(enabled: Boolean) = preference { it[estimatesKey] = enabled }
    fun setCompanion(enabled: Boolean) = preference { it[companionKey] = enabled }

    /** Records a played celebration. A lower value than the stored one changes nothing, so a repeated call is harmless. */
    fun markCelebrated(sessionId: UUID, seconds: Long) = preference(report = false) { values ->
        val stored = decodeCelebrated(values[celebratedKey])
        if ((stored[sessionId] ?: Long.MIN_VALUE) < seconds) values.setCelebrated(stored + (sessionId to seconds))
    }

    /**
     * Stores what [settledCelebrations] makes of the stored map for [records]. The map is
     * read inside the write, so a celebration that is recorded at the same moment is kept.
     */
    fun settleCelebrations(records: List<TrackerRecord>, now: Instant) = preference(report = false) { values ->
        val stored = decodeCelebrated(values[celebratedKey])
        val settled = settledCelebrations(records, now, stored)
        if (settled != stored) values.setCelebrated(settled)
    }

    /** [report] is off for bookkeeping the user did not ask for; it is simply tried again later. */
    private fun preference(report: Boolean = true, update: (MutablePreferences) -> Unit) {
        viewModelScope.launch {
            try {
                context.resetPreferences.edit(update)
            } catch (e: IOException) {
                if (report) showMessage(R.string.data_error)
            }
        }
    }

    /**
     * Runs [action] on the repository. A change waits for whatever is running and is never
     * lost. With [dropIfBusy] it is skipped instead while anything else runs: that is for
     * the save of a form that stays open until [onComplete] closes it, where a second tap
     * must not save twice.
     */
    fun change(
        @StringRes success: Int? = null,
        dropIfBusy: Boolean = false,
        onComplete: () -> Unit = {},
        action: suspend ResetRepository.() -> Unit,
    ) = execute(R.string.data_error, success, dropIfBusy, onComplete) {
        repository.action()
        WidgetUpdates.request(context)
    }

    fun deleteLocalData() = execute(R.string.data_error, R.string.data_deleted) {
        repository.deleteAll()
        context.resetPreferences.edit { it.clear() }
        WidgetUpdates.clearSelections(context)
        WidgetUpdates.request(context)
    }

    fun backup(uri: Uri, csv: Boolean) = execute(R.string.export_error, R.string.export_completed) {
        val contents = if (csv) repository.exportCsv() else repository.exportJson()
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(contents) }
        }
    }

    fun restore(uri: Uri) = execute(R.string.import_error, R.string.import_completed) {
        val json = withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri) ?: throw IOException()
            // Read with a limit: the picker also offers files that are no backup, of any size.
            val text = StringBuilder()
            val buffer = CharArray(8192)
            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (text.length + count > MAX_IMPORT_CHARS) throw IOException("backup too large")
                    text.append(buffer, 0, count)
                }
            }
            text.toString()
        }
        repository.importJson(json)
        WidgetUpdates.request(context)
    }

    private fun execute(
        @StringRes failure: Int,
        @StringRes success: Int?,
        dropIfBusy: Boolean = true,
        onComplete: () -> Unit = {},
        action: suspend () -> Unit,
    ) {
        if (dropIfBusy && pending > 0) return
        pending++
        _busy.value = true
        viewModelScope.launch {
            val completed = try {
                operations.withLock { action() }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage(failure)
                false
            } finally {
                if (--pending == 0) _busy.value = false
            }
            if (completed) {
                success?.let(::showMessage)
                onComplete()
            }
        }
    }

    private fun showMessage(@StringRes message: Int) { _message.value = message }
}
