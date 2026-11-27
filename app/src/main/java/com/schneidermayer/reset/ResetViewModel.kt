package com.schneidermayer.reset

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.schneidermayer.reset.domain.ResetRepository
import com.schneidermayer.reset.domain.TrackerRecord
import com.schneidermayer.reset.widget.WidgetUpdates
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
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
import kotlinx.coroutines.withContext

private val Context.resetPreferences by preferencesDataStore("reset_preferences")
private val themeKey = stringPreferencesKey("theme")
private val compactKey = booleanPreferencesKey("compact")
private val secondsKey = booleanPreferencesKey("seconds")
private val estimatesKey = booleanPreferencesKey("estimates")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class DisplaySettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val compact: Boolean = false,
    val seconds: Boolean = false,
    val estimates: Boolean = true,
)

@HiltViewModel
class ResetViewModel @Inject constructor(
    private val repository: ResetRepository,
    @ApplicationContext applicationContext: Context,
) : ViewModel() {
    private val context = applicationContext
    val records = repository.records
        .catch { showMessage(R.string.data_error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as List<TrackerRecord>?)

    val settings = context.resetPreferences.data
        .catch {
            if (it is IOException) emit(emptyPreferences()) else throw it
        }
        .map { values ->
            DisplaySettings(
                theme = ThemeMode.entries.firstOrNull { it.name == values[themeKey] } ?: ThemeMode.SYSTEM,
                compact = values[compactKey] ?: false,
                seconds = values[secondsKey] ?: false,
                estimates = values[estimatesKey] ?: true,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DisplaySettings())

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _message = MutableStateFlow<Int?>(null)
    val message = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun setTheme(theme: ThemeMode) = preference { it[themeKey] = theme.name }
    fun setCompact(enabled: Boolean) = preference { it[compactKey] = enabled }
    fun setSeconds(enabled: Boolean) = preference { it[secondsKey] = enabled }
    fun setEstimates(enabled: Boolean) = preference { it[estimatesKey] = enabled }

    private fun preference(update: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        viewModelScope.launch {
            try {
                context.resetPreferences.edit(update)
            } catch (e: IOException) {
                showMessage(R.string.data_error)
            }
        }
    }

    fun change(
        @StringRes success: Int? = null,
        onComplete: () -> Unit = {},
        action: suspend ResetRepository.() -> Unit,
    ) = execute(R.string.data_error, success, onComplete) {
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
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        repository.importJson(json)
        WidgetUpdates.request(context)
    }

    private fun execute(
        @StringRes failure: Int,
        @StringRes success: Int?,
        onComplete: () -> Unit = {},
        action: suspend () -> Unit,
    ) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            val completed = try {
                action()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage(failure)
                false
            } finally {
                _busy.value = false
            }
            if (completed) {
                success?.let(::showMessage)
                onComplete()
            }
        }
    }

    private fun showMessage(@StringRes message: Int) { _message.value = message }
}
