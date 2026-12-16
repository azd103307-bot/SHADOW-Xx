package com.shadowx.airoom

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RoomRepository(context: Context) {
    private val historyFile = File(context.filesDir, "ai-room-history.json")
    private val runStateFile = File(context.filesDir, "ai-room-run-state.json")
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

    @Synchronized fun all(): List<RoomMessage> = messages.toList()

    @Synchronized
    fun add(message: RoomMessage) {
        messages += message
        persistHistory()
    }

    @Synchronized
    fun clear() {
        messages.clear()
        persistHistory()
    }

    @Synchronized
    fun saveRunState(json: String?) {
        if (json.isNullOrBlank()) {
            runCatching { if (runStateFile.exists()) runStateFile.delete() }
            return
        }
        runCatching {
            val temp = File(runStateFile.parentFile, runStateFile.name + ".tmp")
            FileOutputStream(temp).use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.fd.sync()
            }
            if (runStateFile.exists() && !runStateFile.delete()) {
                throw IllegalStateException("Cannot replace run state")
            }
            if (!temp.renameTo(runStateFile)) {
                temp.copyTo(runStateFile, overwrite = true)
                temp.delete()
            }
        }
    }

    @Synchronized
    fun loadRunState(): String? = runCatching {
        if (runStateFile.exists()) runStateFile.readText(Charsets.UTF_8) else null
    }.getOrNull()

    @Synchronized
    private fun persistHistory() {
        val array = JSONArray()
        messages.forEach { message ->
            array.put(
                JSONObject()
                    .put("turn", message.turn)
                    .put("participantId", message.participantId)
                    .put("participantName", message.participantName)
                    .put("color", message.color)
                    .put("text", message.text)
                    .put("timestamp", message.timestamp)
                    .put("status", message.status)
                    .put("cycle", message.cycle)
            )
        }
        val temp = File(historyFile.parentFile, historyFile.name + ".tmp")
        FileOutputStream(temp).use { stream ->
            stream.write(array.toString(2).toByteArray(Charsets.UTF_8))
            stream.fd.sync()
        }
        if (historyFile.exists() && !historyFile.delete()) {
            throw IllegalStateException("Cannot replace room history")
        }
        if (!temp.renameTo(historyFile)) {
            temp.copyTo(historyFile, overwrite = true)
            temp.delete()
        }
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
            array.put(
                JSONObject()
                    .put("turn", message.turn)
                    .put("participantId", message.participantId)
                    .put("participantName", message.participantName)
                    .put("color", message.color)
                    .put("text", message.text)
                    .put("timestamp", message.timestamp)
                    .put("status", message.status)
                    .put("cycle", message.cycle)
            )
        }
        return array.toString(2)
    }
}
