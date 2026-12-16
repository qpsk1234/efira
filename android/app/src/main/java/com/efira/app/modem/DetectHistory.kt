package com.efira.app.modem

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One past detection, kept so it can be jumped to after its notification is gone. */
data class DetectRecord(val at: Long, val slot: Int, val detail: String, val logPath: String?)

/** The last detections, newest first, in preferences; the log file and moment each belongs to. */
object DetectHistory {
    private const val MAX = 100
    private val _records = MutableStateFlow<List<DetectRecord>>(emptyList())
    val records: StateFlow<List<DetectRecord>> = _records
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val text = prefs(context).getString("detectHistory", null) ?: return
        _records.value = runCatching {
            val array = JSONArray(text)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                DetectRecord(o.optLong("at"), o.optInt("slot", -1), o.optString("detail"), o.optString("log").ifEmpty { null })
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun record(context: Context, record: DetectRecord) {
        load(context)
        _records.value = (listOf(record) + _records.value).take(MAX)
        save(context)
    }

    @Synchronized
    fun clear(context: Context) {
        _records.value = emptyList()
        save(context)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun save(context: Context) {
        val array = JSONArray()
        for (record in _records.value) array.put(JSONObject().apply {
            put("at", record.at); put("slot", record.slot); put("detail", record.detail)
            record.logPath?.let { put("log", it) }
        })
        prefs(context).edit().putString("detectHistory", array.toString()).apply()
    }
}
