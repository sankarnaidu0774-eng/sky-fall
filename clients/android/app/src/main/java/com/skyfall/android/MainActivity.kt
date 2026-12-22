package com.skyfall.android

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skyfall.android.service.SkyFallAccessibilityService
import com.skyfall.android.theme.SkyFallTheme
import com.skyfall.android.ui.SkyFallApp
import com.skyfall.android.ui.SkyFallViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("skyfall_prefs", Context.MODE_PRIVATE)
        val savedGoogleKey = prefs.getString("google_api_key", "").orEmpty()
        val licenseText = try {
            assets.open("LICENSE.txt").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "MIT License\nCopyright (c) 2026 Freefall contributors\nCopyright (c) 2026 Sky-Fall contributors"
        }

        setContent {
            SkyFallTheme {
                val vm: SkyFallViewModel = viewModel()
                vm.bindKeyPersistence(savedGoogleKey) { newKey ->
                    prefs.edit().putString("google_api_key", newKey).apply()
                }

                val speechLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val spoken = matches?.firstOrNull()
                    if (!spoken.isNullOrBlank()) {
                        vm.runCommand(spoken)
                    }
                }

                SkyFallApp(
                    onVoiceClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command for Sky-Fall")
                        }
                        try {
                            speechLauncher.launch(intent)
                        } catch (_: Exception) {
                            vm.setCommandText("Scroll down")
                        }
                    },
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    accessibilityEnabled = SkyFallAccessibilityService.isEnabled,
                    licenseText = licenseText,
                    vm = vm
                )
            }
        }
    }
}
