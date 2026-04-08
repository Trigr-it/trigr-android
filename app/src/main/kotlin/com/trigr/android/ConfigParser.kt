package com.trigr.android

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.InputStream

/**
 * Parses a Trigr keyforge-config.json file. Only top-level keys with the
 * `GLOBAL::EXPANSION::` prefix and `type == "expansion"` are returned.
 */
data class ExpansionEntry(
    val trigger: String,
    val expansion: String,
    val displayName: String,
    val category: String,
)

object ConfigParser {

    private const val TAG = "TrigrParser"
    private const val PREFIX = "GLOBAL::EXPANSION::"

    fun parse(inputStream: InputStream): List<ExpansionEntry> {
        return try {
            val json = inputStream.bufferedReader().use { it.readText() }
            val root = JsonParser.parseString(json)
            if (!root.isJsonObject) {
                Log.w(TAG, "Config root is not a JSON object")
                return emptyList()
            }
            val obj = root.asJsonObject
            val result = mutableListOf<ExpansionEntry>()

            for ((key, element) in obj.entrySet()) {
                if (!key.startsWith(PREFIX)) continue
                if (element == null || !element.isJsonObject) continue
                val entry = element.asJsonObject

                val typeElem = entry.get("type")
                if (typeElem == null || typeElem.isJsonNull) continue
                if (typeElem.asString != "expansion") continue

                val data: JsonObject = entry.get("data")
                    ?.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?: continue

                val trigger = key.substringAfterLast("::")
                if (trigger.isBlank()) continue

                val text = data.get("text")
                    ?.takeIf { !it.isJsonNull }
                    ?.asString
                    .orEmpty()

                val displayName = data.get("displayName")
                    ?.takeIf { !it.isJsonNull }
                    ?.asString
                    ?: trigger

                val categoryRaw = data.get("category")
                    ?.takeIf { !it.isJsonNull }
                    ?.asString
                val category = if (categoryRaw.isNullOrBlank()) "General" else categoryRaw

                result.add(
                    ExpansionEntry(
                        trigger = trigger,
                        expansion = text,
                        displayName = displayName,
                        category = category,
                    )
                )
            }

            result.sortedWith(
                compareBy({ it.category.lowercase() }, { it.displayName.lowercase() })
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to parse config", t)
            emptyList()
        }
    }
}
