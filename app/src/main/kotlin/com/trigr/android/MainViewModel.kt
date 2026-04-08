package com.trigr.android

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS_NAME = "trigr_prefs"
private const val KEY_LAST_URI = "last_config_uri"
private const val KEY_LAST_IMPORT_MS = "last_import_ms"

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val tag = "TrigrVM"
    private val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

    private val _expansions = MutableStateFlow<List<ExpansionEntry>>(emptyList())
    val expansions: StateFlow<List<ExpansionEntry>> = _expansions.asStateFlow()

    private val _isServiceEnabled = MutableStateFlow(false)
    val isServiceEnabled: StateFlow<Boolean> = _isServiceEnabled.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _statusIsError = MutableStateFlow(false)
    val statusIsError: StateFlow<Boolean> = _statusIsError.asStateFlow()

    private val _lastImportTime = MutableStateFlow("Never")
    val lastImportTime: StateFlow<String> = _lastImportTime.asStateFlow()

    private val _expansionCount = MutableStateFlow(0)
    val expansionCount: StateFlow<Int> = _expansionCount.asStateFlow()

    private val _hasSavedUri = MutableStateFlow(false)
    val hasSavedUri: StateFlow<Boolean> = _hasSavedUri.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun importConfig(context: Context, uri: Uri, persistUri: Boolean = true) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                try {
                    if (persistUri) {
                        try {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (t: Throwable) {
                            // Some pickers don't support persistable permissions; not fatal.
                            Log.w(tag, "takePersistableUriPermission failed: ${t.message}")
                        }
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ConfigParser.parse(stream)
                    } ?: emptyList()
                } catch (t: Throwable) {
                    Log.e(tag, "Failed to read config from $uri", t)
                    null
                }
            }

            if (entries == null) {
                _statusIsError.value = true
                _statusMessage.value = "Could not read the selected file."
                return@launch
            }

            _expansions.value = entries
            _expansionCount.value = entries.size

            // Push expansions to the accessibility service so they take effect immediately.
            val map = entries.associate { it.trigger to it.expansion }
            TextExpansionService.loadExpansions(map)

            if (persistUri) {
                val nowMs = System.currentTimeMillis()
                prefs(context).edit()
                    .putString(KEY_LAST_URI, uri.toString())
                    .putLong(KEY_LAST_IMPORT_MS, nowMs)
                    .apply()
                _lastImportTime.value = dateFormat.format(Date(nowMs))
                _hasSavedUri.value = true
            }

            _statusIsError.value = false
            _statusMessage.value = if (entries.isEmpty()) {
                "No expansions found in the file."
            } else {
                "Loaded ${entries.size} expansion${if (entries.size == 1) "" else "s"}."
            }

            Log.d(tag, "Loaded ${entries.size} expansions from $uri")
        }
    }

    fun tryAutoReload(context: Context) {
        val sp = prefs(context)
        val savedUri = sp.getString(KEY_LAST_URI, null)
        val savedMs = sp.getLong(KEY_LAST_IMPORT_MS, 0L)

        _hasSavedUri.value = savedUri != null
        _lastImportTime.value = if (savedMs > 0L) dateFormat.format(Date(savedMs)) else "Never"

        if (savedUri != null) {
            try {
                importConfig(context, Uri.parse(savedUri), persistUri = false)
            } catch (t: Throwable) {
                Log.w(tag, "Auto-reload failed: ${t.message}")
                _statusIsError.value = true
                _statusMessage.value = "Could not reload last config — re-import it."
            }
        }
    }

    fun checkServiceEnabled(context: Context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                as? AccessibilityManager
        val enabled = am?.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )?.any { info ->
            val id = info.id ?: return@any false
            id.contains(context.packageName, ignoreCase = true) &&
                id.contains("TextExpansionService", ignoreCase = true)
        } ?: false
        _isServiceEnabled.value = enabled
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
