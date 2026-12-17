package com.shadowx.queen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.room.Room
import com.shadowx.queen.data.QueenDatabase
import com.shadowx.queen.ui.QueenApp
import com.shadowx.queen.ui.QueenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = Room.databaseBuilder(
            applicationContext,
            QueenDatabase::class.java,
            "queen-local.db"
        ).build()
        val preferences = getSharedPreferences("queen-settings", MODE_PRIVATE)

        setContent {
            var accent by remember {
                mutableStateOf(preferences.getString("accent", "gold") ?: "gold")
            }

            QueenTheme(accentName = accent) {
                QueenApp(
                    dao = database.queenDao(),
                    preferences = preferences,
                    onAccentChange = { newAccent ->
                        accent = newAccent
                        preferences.edit().putString("accent", newAccent).apply()
                    }
                )
            }
        }
    }
}
