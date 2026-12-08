package com.chlinux.app.terminal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CommandSnippet(
    val id: String,
    val title: String,
    val command: String,
    val runImmediately: Boolean = true
)

object TerminalPrefs {
    private const val PREFS_NAME = "chlinux_terminal_prefs"
    private const val KEY_FONT_SIZE_SP = "terminal_font_size_sp"
    private const val KEY_COMMAND_SNIPPETS = "command_snippets_v1"
    const val DEFAULT_FONT_SIZE_SP = 13.5f
    const val MIN_FONT_SIZE_SP = 3f
    const val MAX_FONT_SIZE_SP = 26f

    private val defaultSnippets = listOf(
        CommandSnippet(
            id = "preset_sysinfo",
            title = "System Info",
            command = "uname -a",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_disk",
            title = "Disk Usage",
            command = "df -h",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_ip",
            title = "Network IP",
            command = "ip -br a || ifconfig",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_update",
            title = "Update Packages",
            command = "apt update && apt upgrade -y || apk update && apk upgrade",
            runImmediately = false
        )
    )

    fun getFontSizeSp(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getFloat(KEY_FONT_SIZE_SP, DEFAULT_FONT_SIZE_SP)
            .coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
    }

    fun saveFontSizeSp(context: Context, sizeSp: Float) {
        val clamped = sizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_FONT_SIZE_SP, clamped)
            .apply()
    }

    fun getSnippets(context: Context): List<CommandSnippet> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_COMMAND_SNIPPETS)) {
            return defaultSnippets
        }
        val raw = prefs.getString(KEY_COMMAND_SNIPPETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title").trim()
                    val command = obj.optString("command")
                    if (title.isNotEmpty() && command.isNotEmpty()) {
                        add(
                            CommandSnippet(
                                id = obj.optString("id", "snip_$i"),
                                title = title,
                                command = command,
                                runImmediately = obj.optBoolean("runImmediately", true)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(defaultSnippets)
    }

    fun saveSnippets(context: Context, snippets: List<CommandSnippet>) {
        val arr = JSONArray()
        for (item in snippets) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("command", item.command)
                    put("runImmediately", item.runImmediately)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COMMAND_SNIPPETS, arr.toString())
            .apply()
    }
}
