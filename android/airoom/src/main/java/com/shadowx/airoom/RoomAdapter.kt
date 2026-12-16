package com.shadowx.airoom

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RoomAdapter(
    private val context: Context,
    private val container: LinearLayout
) {
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun render(messages: List<RoomMessage>) {
        container.removeAllViews()

        messages.forEach { message ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 14, 16, 14)
                setBackgroundColor(Color.WHITE)
                elevation = 2f
            }

            val header = TextView(context).apply {
                text = "${message.participantName} • الدورة ${message.cycle} • الدور ${message.turn} • ${timeFormat.format(Date(message.timestamp))}"
                setTextColor(message.color)
                setTypeface(null, Typeface.BOLD)
                textSize = 14f
            }

            val body = TextView(context).apply {
                text = message.text
                setTextColor(Color.rgb(42, 53, 45))
                textSize = 15f
                setPadding(0, 8, 0, 0)
            }

            card.addView(header)
            card.addView(body)
            container.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = 12
            })
        }
    }
}
