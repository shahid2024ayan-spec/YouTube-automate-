package com.earnwithskills.youtubeautomate

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private data class CreatorSettings(
    val niche: String = "Earn with Skills",
    val language: String = "English + Urdu",
    val shortsPerDay: Int = 2,
    val longPerDay: Int = 1,
    val shortDuration: Int = 45,
    val longDuration: Int = 8,
    val publishTime: String = "18:00",
    val requireReview: Boolean = true
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SettingsScreen(this)
            }
        }
    }
}

@Composable
private fun SettingsScreen(context: Context) {
    val prefs = remember { context.getSharedPreferences("creator_settings", Context.MODE_PRIVATE) }
    var niche by remember { mutableStateOf(prefs.getString("niche", "Earn with Skills") ?: "Earn with Skills") }
    var language by remember { mutableStateOf(prefs.getString("language", "English + Urdu") ?: "English + Urdu") }
    var shorts by remember { mutableIntStateOf(prefs.getInt("shorts", 2)) }
    var longs by remember { mutableIntStateOf(prefs.getInt("longs", 1)) }
    var shortDuration by remember { mutableIntStateOf(prefs.getInt("short_duration", 45)) }
    var longDuration by remember { mutableIntStateOf(prefs.getInt("long_duration", 8)) }
    var publishTime by remember { mutableStateOf(prefs.getString("publish_time", "18:00") ?: "18:00") }
    var review by remember { mutableStateOf(prefs.getBoolean("review", true)) }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("YouTube Automate", style = MaterialTheme.typography.headlineMedium)
        Text("Creator setup • Module 1", style = MaterialTheme.typography.titleMedium)
        Text("Apni channel settings set karein. Filhal settings isi phone par save hoti hain.")

        OutlinedTextField(
            value = niche, onValueChange = { niche = it; saved = false },
            label = { Text("Channel niche / topic") }, modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Text("Content language", style = MaterialTheme.typography.titleMedium)
        var languageExpanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { languageExpanded = true }) { Text(language) }
            DropdownMenu(expanded = languageExpanded, onDismissRequest = { languageExpanded = false }) {
                listOf("English", "Urdu", "Roman Urdu", "English + Urdu").forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        language = option; languageExpanded = false; saved = false
                    })
                }
            }
        }

        NumberSetting("Shorts per day", shorts, 0, 10) { shorts = it; saved = false }
        NumberSetting("Long videos per day", longs, 0, 5) { longs = it; saved = false }
        NumberSetting("Shorts duration (seconds)", shortDuration, 15, 180) { shortDuration = it; saved = false }
        NumberSetting("Long video duration (minutes)", longDuration, 1, 60) { longDuration = it; saved = false }

        OutlinedTextField(
            value = publishTime, onValueChange = { publishTime = it; saved = false },
            label = { Text("Preferred daily time (24-hour, e.g. 18:00)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Review before publishing", style = MaterialTheme.typography.titleMedium)
                Text("Videos will wait for your approval.")
            }
            Switch(checked = review, onCheckedChange = { review = it; saved = false })
        }

        Button(
            onClick = {
                prefs.edit()
                    .putString("niche", niche.trim())
                    .putString("language", language)
                    .putInt("shorts", shorts)
                    .putInt("longs", longs)
                    .putInt("short_duration", shortDuration)
                    .putInt("long_duration", longDuration)
                    .putString("publish_time", publishTime.trim())
                    .putBoolean("review", review)
                    .apply()
                saved = true
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = niche.isNotBlank() && publishTime.matches(Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$"))
        ) { Text("Save my settings") }

        if (saved) {
            Text("Settings saved on this device.", color = MaterialTheme.colorScheme.primary)
        }
        Text(
            "Note: Is version mein abhi AI video generation, YouTube upload aur payments active nahi hain. Ye aglay modules mein add honge.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun NumberSetting(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.toInt()) },
            valueRange = min.toFloat()..max.toFloat(), steps = (max - min - 1).coerceAtLeast(0)
        )
    }
}
