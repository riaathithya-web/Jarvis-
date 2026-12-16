
package com.jarvis.app

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.Manifest
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView

    private val apps = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "chrome" to "com.android.chrome",
        "instagram" to "com.instagram.android",
        "play store" to "com.android.vending",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "settings" to "com.android.settings"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(30, 40, 30, 40)
        }

        val title = TextView(this).apply {
            text = "JARVIS AI"
            textSize = 32f
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            text = "JARVIS systems starting..."
            textSize = 18f
            gravity = Gravity.CENTER
        }

        val listenButton = Button(this).apply {
            text = "TALK TO JARVIS"
            setOnClickListener { listen() }
        }

        val voiceButton = Button(this).apply {
            text = "CHANGE VOICE"
            setOnClickListener { openVoiceSettings() }
        }

        layout.addView(title)
        layout.addView(status)
        layout.addView(listenButton)
        layout.addView(voiceButton)

        setContentView(layout)
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val languageResult = tts.setLanguage(
                Locale("en", "IN")
            )

            // Slightly lower pitch; actual voice depends on TTS engine.
            tts.setPitch(0.85f)
            tts.setSpeechRate(0.90f)

            status.text = "JARVIS systems online."

            speak("Good evening, Sir. JARVIS systems are online. How may I assist you?")
        }
    }

    private fun speak(message: String) {
        if (::tts.isInitialized) {
            tts.speak(
                message,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "JARVIS"
            )
        }
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                101
            )
            return
        }

        val intent = Intent(
            RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        ).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "en-IN"
            )
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Speak your command, Sir"
            )
        }

        try {
            startActivityForResult(intent, 100)
        } catch (e: Exception) {
            speak("Voice recognition is unavailable.")
        }
    }

    @Deprecated("Deprecated Android callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK) {
            val command = data
                ?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )
                ?.firstOrNull()
                ?.lowercase(Locale.ROOT)

            if (command != null) {
                status.text = "Command: $command"
                handleCommand(command)
            }
        }
    }

    private fun handleCommand(command: String) {

        when {
            command.startsWith("open ") -> {
                val appName = command
                    .removePrefix("open ")
                    .trim()
                    .removePrefix("the ")
                    .trim()

                launchApp(appName)
            }

            command.startsWith("set alarm") ||
            command.startsWith("alarm") -> {
                setAlarm(command)
            }

            command.startsWith("call ") -> {
                dialNumber(command)
            }

            command.contains("phone settings") -> {
                openSettings()
            }

            command.contains("change voice") -> {
                openVoiceSettings()
            }

            else -> {
                speak("Sorry, Sir. I don't recognize that command yet.")
            }
        }
    }

    private fun launchApp(appName: String) {
        val packageName = apps[appName]

        if (packageName == null) {
            speak("This application is not configured, Sir.")
            return
        }

        val launchIntent =
            packageManager.getLaunchIntentForPackage(packageName)

        if (launchIntent != null) {
            speak("Opening $appName, Sir.")
            startActivity(launchIntent)
        } else {
            speak("$appName is not installed or cannot be opened.")
        }
    }

    private fun setAlarm(command: String) {

        val regex = Regex(
            """(?:at|for)?\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?"""
        )

        val match = regex.find(command)

        if (match == null) {
            speak("Please say the alarm time, Sir.")
            return
        }

        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
        val period = match.groupValues[3]

        if (hour !in 0..23 || minute !in 0..59) {
            speak("That is not a valid alarm time.")
            return
        }

        if (period == "pm" && hour in 1..11) hour += 12
        if (period == "am" && hour == 12) hour = 0

        if (period.isNotEmpty() && hour > 23) {
            speak("Invalid alarm time.")
            return
        }

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }

        if (intent.resolveActivity(packageManager) != null) {
            speak("Opening alarm setup, Sir.")
            startActivity(intent)
        } else {
            speak("No compatible alarm application found.")
        }
    }

    private fun dialNumber(command: String) {
        val number = command.filter { it.isDigit() }

        if (number.length < 5) {
            speak("Please say call followed by a phone number, Sir.")
            return
        }

        val intent = Intent(
            Intent.ACTION_DIAL,
            Uri.parse("tel:$number")
        )

        speak("Opening the phone dialer, Sir.")

        try {
            startActivity(intent)
        } catch (e: Exception) {
            speak("Unable to open the phone dialer.")
        }
    }

    private fun openSettings() {
        try {
            speak("Opening phone settings, Sir.")
            startActivity(
                Intent(Settings.ACTION_SETTINGS)
            )
        } catch (e: Exception) {
            speak("Unable to open settings.")
        }
    }

    private fun openVoiceSettings() {
        try {
            speak("Opening voice settings, Sir.")
            startActivity(
                Intent("com.android.settings.TTS_SETTINGS")
            )
        } catch (e: Exception) {
            speak("Voice settings are unavailable.")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 101 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            listen()
        } else if (requestCode == 101) {
            speak("Microphone permission is required, Sir.")
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.net.Uri
import android.content.Intent
import android.provider.Settings
import android.widget.EditText
