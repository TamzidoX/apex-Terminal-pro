package com.apexterminal.pro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class SavedAccountDetailsStore(context: Context) {

    private val prefs = context.getSharedPreferences("apex_terminal_store", Context.MODE_PRIVATE)

    fun loadSavedAccountDetails(): SavedAccountDetails {
        val serversJson = prefs.getString("recent_servers", "[]") ?: "[]"
        val servers = mutableListOf<String>()
        try {
            val arr = JSONArray(serversJson)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty() && s !in servers) servers.add(s)
            }
        } catch (_: Exception) {
        }
        return SavedAccountDetails(
            recentServers = servers,
            lastServer = prefs.getString("last_server", "") ?: "",
            lastLogin = prefs.getString("last_login", "") ?: "",
            lastWsUrl = prefs.getString("last_ws_url", "") ?: ""
        )
    }

    /**
     * Persists server, login ID, and optional WebTerminal URL only.
     * Password is strictly session-only and never written to disk.
     */
    fun saveConnectionDetails(server: String, login: String, wsUrl: String) {
        val current = loadSavedAccountDetails()
        val updatedServers = buildList {
            if (server.isNotBlank()) add(server.trim())
            current.recentServers.filter { !it.equals(server.trim(), ignoreCase = true) }.take(9).forEach { add(it) }
        }
        val arr = JSONArray()
        updatedServers.forEach { arr.put(it) }
        prefs.edit()
            .putString("recent_servers", arr.toString())
            .putString("last_server", server.trim())
            .putString("last_login", login.trim())
            .putString("last_ws_url", wsUrl.trim())
            .apply()
    }

    fun loadCustomTimeframes(): List<String> {
        val raw = prefs.getString("custom_timeframes", "[]") ?: "[]"
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val tf = arr.optString(i).trim()
                if (tf.isNotEmpty()) list.add(tf)
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveCustomTimeframes(timeframes: List<String>) {
        val arr = JSONArray()
        timeframes.distinct().forEach { arr.put(it) }
        prefs.edit().putString("custom_timeframes", arr.toString()).apply()
    }

    fun loadSmcSettings(): SmcSettings {
        return SmcSettings(
            showStructureAndZones = prefs.getBoolean("smc_show_zones", true),
            showEntryBoxes = prefs.getBoolean("smc_show_boxes", true),
            autoTradeEnabled = prefs.getBoolean("smc_auto_trade", false),
            autoTradeRiskPercent = prefs.getFloat("smc_auto_risk", 1.0f).toDouble().coerceIn(0.1, 10.0)
        )
    }

    fun saveSmcSettings(settings: SmcSettings) {
        prefs.edit()
            .putBoolean("smc_show_zones", settings.showStructureAndZones)
            .putBoolean("smc_show_boxes", settings.showEntryBoxes)
            .putBoolean("smc_auto_trade", settings.autoTradeEnabled)
            .putFloat("smc_auto_risk", settings.autoTradeRiskPercent.toFloat())
            .apply()
    }

    fun loadJournalEntries(): List<JournalEntry> {
        val raw = prefs.getString("journal_entries", "[]") ?: "[]"
        val out = mutableListOf<JournalEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    JournalEntry(
                        id = obj.optString("id"),
                        ticket = obj.optLong("ticket"),
                        symbol = obj.optString("symbol"),
                        timeframe = obj.optString("timeframe", "15m"),
                        side = obj.optString("side"),
                        volume = obj.optDouble("volume"),
                        openTime = obj.optLong("openTime"),
                        closeTime = obj.optLong("closeTime"),
                        durationFormatted = obj.optString("durationFormatted"),
                        profit = obj.optDouble("profit"),
                        openPrice = obj.optDouble("openPrice"),
                        closePrice = obj.optDouble("closePrice"),
                        reason = obj.optString("reason")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out.sortedByDescending { it.closeTime }
    }

    fun saveJournalEntries(entries: List<JournalEntry>) {
        val arr = JSONArray()
        entries.take(500).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("ticket", entry.ticket)
                    put("symbol", entry.symbol)
                    put("timeframe", entry.timeframe)
                    put("side", entry.side)
                    put("volume", entry.volume)
                    put("openTime", entry.openTime)
                    put("closeTime", entry.closeTime)
                    put("durationFormatted", entry.durationFormatted)
                    put("profit", entry.profit)
                    put("openPrice", entry.openPrice)
                    put("closePrice", entry.closePrice)
                    put("reason", entry.reason)
                }
            )
        }
        prefs.edit().putString("journal_entries", arr.toString()).apply()
    }
}
