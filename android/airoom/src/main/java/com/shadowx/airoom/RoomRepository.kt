package com.shadowx.airoom

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RoomRepository(context: Context) {
    private val historyFile = File(context.filesDir, "ai-room-history.json")
    private val messages = mutableListOf<RoomMessage>()

    init {
        if (historyFile.exists()) {
            runCatching {
                val array = JSONArray(historyFile.readText())
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    messages += RoomMessage(
                        item.optInt("turn"),
                        item.optString("participantId"),
                        item.optString("participantName"),
                        item.optInt("color"),
                        item.optString("text"),
                        item.optLong("timestamp"),
                        item.optString("status"),
                        item.optInt("cycle", 1)
                    )
                }
            }
        }
    }

    @Synchronized
    fun all(): List<RoomMessage> = messages.toList()

    @Synchronized
    fun add(message: RoomMessage) {
        messages += message
        persist()
    }

    @Synchronized
    fun clear() {
        messages.clear()
        persist()
    }

    @Synchronized
    private fun persist() {
        val array = JSONArray()
        messages.forEach { message ->
            array.put(JSONObject()
                .put("turn", message.turn)
                .put("participantId", message.participantId)
                .put("participantName", message.participantName)
                .put("color", message.color)
                .put("text", message.text)
                .put("timestamp", message.timestamp)
                .put("status", message.status)
                .put("cycle", message.cycle))
        }
        historyFile.writeText(array.toString(2), Charsets.UTF_8)
    }

    fun exportTxt(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return all().joinToString("\n\n") { message ->
            "[${formatter.format(Date(message.timestamp))}] الدورة ${message.cycle} — الدور ${message.turn} — ${message.participantName}\n${message.text}"
        }
    }

    fun exportJson(): String {
        val array = JSONArray()
        all().forEach { message ->
            array.put(JSONObject()
                .put("turn", message.turn)
                .put("participantId", message.participantId)
                .put("participantName", message.participantName)
                .put("color", message.color)
                .put("text", message.text)
                .put("timestamp", message.timestamp)
                .put("status", message.status)
                .put("cycle", message.cycle))
        }
        return array.toString(2)
    }
}
