package com.example.peddelkey

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("peddelkey_prefs", MODE_PRIVATE)

        setContent {
            var apiKey by remember { mutableStateOf(prefs.getString("ai_api_key", "") ?: "") }
            var saved by remember { mutableStateOf(false) }

            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("PeddelKey Einstellungen", style = MaterialTheme.typography.headlineSmall)
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it; saved = false },
                            label = { Text("KI-API-Key (optional für Live-Voice/Übersetzer)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            prefs.edit().putString("ai_api_key", apiKey.trim()).apply()
                            saved = true
                        }) {
                            Text(if (saved) "Gespeichert" else "Speichern")
                        }
                        OutlinedButton(onClick = {
                            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        }) {
                            Text("System-Tastatureinstellungen öffnen")
                        }
                    }
                }
            }
        }
    }
}
