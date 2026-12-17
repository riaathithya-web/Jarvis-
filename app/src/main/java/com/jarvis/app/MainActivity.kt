package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var messages: LinearLayout
    private lateinit var messageScroll: ScrollView
    private lateinit var composer: EditText
    private lateinit var sendButton: Button
    private var thinkingBubble: TextView? = null
    private var pendingPermissionCommand: String? = null
    private val history = JSONArray()
    private val granted = PackageManager.PERMISSION_GRANTED
    private val keyAlias = "jarvis_groq_key"
    private val preferences by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 16)
            setBackgroundColor(Color.BLACK)
        }
        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 28f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        val settings = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        val keyButton = Button(this).apply {
            text = "SET GROQ KEY"
            setOnClickListener { showGroqKeyDialog() }
        }
        settings.addView(keyButton, LinearLayout.LayoutParams(0, -2, 1f))

        messageScroll = ScrollView(this)
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 8, 4, 8)
        }
        messageScroll.addView(messages)

        composer = EditText(this).apply {
            hint = "Message Jarvis"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine(false)
            maxLines = 4
            setPadding(14, 10, 14, 10)
        }
        sendButton = Button(this).apply {
            text = "SEND"
            setOnClickListener { sendTypedMessage() }
        }
        val voiceButton = Button(this).apply {
            text = "VOICE"
            setOnClickListener { listen() }
        }
        val inputRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(composer, LinearLayout.LayoutParams(0, -2, 1f))
            addView(voiceButton)
            addView(sendButton)
        }

        layout.addView(title)
        layout.addView(settings)
        layout.addView(messageScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(inputRow)
        setContentView(layout)
        addMessage("Jarvis", "I'm online. Add your Groq API key to start chatting. I can help with phone actions and find ticket booking options; you'll review and complete bookings yourself.")
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val englishVoices = tts.voices.orEmpty().filter { it.locale.language == "en" }
            val maleVoice = englishVoices.firstOrNull {
                it.locale.country == "IN" && it.name.contains("male", ignoreCase = true)
            } ?: englishVoices.firstOrNull {
                it.name.contains("male", ignoreCase = true)
            }
            if (maleVoice != null) {
                tts.voice = maleVoice
            } else {
                tts.setLanguage(Locale("en", "IN"))
            }
            tts.setPitch(0.82f)
            tts.setSpeechRate(0.92f)
        }
    }

    private fun speak(msg: String) {
        if (::tts.isInitialized) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != granted) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3)
            return
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak, boss")
        }
        try {
            startActivityForResult(i, 100)
        } catch (e: Exception) {
            speak("Voice recognition is unavailable.")
        }
    }

    @Deprecated("Deprecated Android callback")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 100 && res == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (text != null) {
                composer.setText(text)
                sendTypedMessage()
            }
        }
    }

    private fun sendTypedMessage() {
        val text = composer.text.toString().trim()
        if (text.isEmpty()) return
        composer.text.clear()
        addMessage("You", text)
        handle(text)
    }

    private fun addMessage(speaker: String, text: String, speakMessage: Boolean = speaker == "Jarvis"): TextView {
        val bubble = TextView(this).apply {
            this.text = "$speaker\n$text"
            textSize = 16f
            setTextColor(if (speaker == "You") Color.WHITE else Color.CYAN)
            setBackgroundColor(if (speaker == "You") Color.rgb(25, 45, 58) else Color.rgb(12, 27, 38))
            setPadding(16, 12, 16, 12)
        }
        val params = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 6, 0, 6)
        }
        messages.addView(bubble, params)
        messageScroll.post { messageScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        if (speakMessage) speak(text)
        return bubble
    }

    private fun handle(raw: String) {
        val c = raw.lowercase(Locale.ROOT).trim()
            .replace("a.m.", "am").replace("p.m.", "pm")
        val msg = Regex(
            "^(?:send (?:a )?(?:whatsapp )?message to|whatsapp|message|text)\\s+(.+?)\\s+(?:saying|that says|say)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())

        when {
            isTicketRequest(c) -> searchTickets(raw)
            msg != null -> whatsapp(msg.groupValues[1], msg.groupValues[2])
            c.startsWith("open ") ->
                openApp(c.removePrefix("open ").removePrefix("the ").trim())
            c.startsWith("call ") -> call(c.removePrefix("call ").trim())
            c.contains("alarm") && Regex("\\d").containsMatchIn(c) -> alarm(c)
            else -> askBrain(raw)
        }
    }

    private fun isTicketRequest(command: String): Boolean {
        val asksToBook = Regex("\\b(book|booking|find|search|look for|show me|get me)\\b")
            .containsMatchIn(command)
        val ticketType = Regex(
            "\\b(tickets?|flights?|airfare|trains?|rail|buses?|coaches?|ferries?|movies?|cinema|concerts?|events?|shows?|sports?|museums?|attractions?|passes?)\\b"
        ).containsMatchIn(command)
        return asksToBook && ticketType
    }

    private fun searchTickets(request: String) {
        val query = "official booking options: $request"
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        )
        try {
            startActivity(intent)
            addMessage("Jarvis", "I opened ticket search results. Choose a trusted booking provider, then review the details and complete payment yourself.")
        } catch (e: Exception) {
            addMessage("Jarvis", "I couldn't open a browser to search for tickets.")
        }
    }

    private fun openApp(name: String) {
        val clean = name.replace(" ", "")
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = packageManager.queryIntentActivities(launcher, 0).firstOrNull {
            it.loadLabel(packageManager).toString()
                .lowercase().replace(" ", "").contains(clean)
        }
        val i = match?.let {
            packageManager.getLaunchIntentForPackage(it.activityInfo.packageName)
        }
        if (i == null) {
            speak("I could not find $name, boss.")
        } else {
            speak("Opening $name, boss.")
            startActivity(i)
        }
    }

    private fun findNumber(name: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) return null
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"), null
        )?.use { if (it.moveToFirst()) return it.getString(0) }
        return null
    }

    private fun call(target: String) {
        val digits = target.filter { it.isDigit() }
        if (digits.length < 5 && checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) {
            pendingPermissionCommand = "call $target"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            return
        }
        val number = if (digits.length >= 5) digits else findNumber(target)
        if (number == null) {
            speak("I could not find $target in your contacts, boss.")
            return
        }
        addMessage("Jarvis", "Opening the dialer for $target. Review the number and confirm the call.")
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    private fun alarm(c: String) {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(c)
        if (m == null) {
            speak("Please say the alarm time, boss.")
            return
        }
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        val period = m.groupValues[3]
        if (period == "pm" && hour in 1..11) hour += 12
        if (period == "am" && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) {
            speak("That is not a valid time, boss.")
            return
        }
        val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        try {
            startActivity(i)
            speak("Alarm set for %d:%02d, boss.".format(hour, minute))
        } catch (e: Exception) {
            speak("No alarm app found.")
        }
    }

    private fun whatsapp(who: String, text: String) {
        var num = who.filter { it.isDigit() }
        if (num.length < 5 && checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) {
            pendingPermissionCommand = "whatsapp $who saying $text"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            return
        }
        if (num.length < 5) num = findNumber(who)?.filter { it.isDigit() } ?: ""
        if (num.isEmpty()) {
            speak("I could not find $who, boss.")
            return
        }
        if (num.length == 10) num = "91$num"
        val uri = Uri.parse("https://wa.me/$num?text=${Uri.encode(text)}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"))
        } catch (e: Exception) {
            speak("WhatsApp is not installed, boss.")
            return
        }
        addMessage("Jarvis", "WhatsApp is open with your message ready. Review it and tap Send when you're ready.")
    }

    private fun askBrain(text: String) {
        val apiKey: String?
        try {
            apiKey = readGroqKey()
        } catch (e: Exception) {
            addMessage("Jarvis", "I couldn't read the saved Groq key. Please set it again.")
            return
        }
        if (apiKey.isNullOrBlank()) {
            addMessage("Jarvis", "Set your Groq API key with the button above, then send your message again.")
            return
        }
        sendButton.isEnabled = false
        thinkingBubble =         thinkingBubble = addMessage("Jarvis", "Thinking...", speakMessage = false)
        history.put(JSONObject().put("role", "user").put("content", text))
        Thread {
            try {
                val msgs = JSONArray().put(
                    JSONObject().put("role", "system").put("content",
                        "You are JARVIS, a helpful conversational assistant. " +
                        "Answer naturally and clearly, using plain text. " +
                        "You cannot see the user's phone contents or perform purchases. " +
                        "For calls, messages, alarms, apps, or ticket bookings, explain that the user must review and confirm the action.")
                )
                for (i in 0 until history.length()) msgs.put(history.get(i))

                val body = JSONObject().apply {
                    put("model", "llama-3.3-70b-versatile")
                    put("max_tokens", 800)
                    put("messages", msgs)
                }
                val conn = (URL("https://api.groq.com/openai/v1/chat/completions")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val ok = conn.responseCode in 200..299
                val resp = (if (ok) conn.inputStream else conn.errorStream)
                    .bufferedReader().readText()
                if (!ok) throw Exception("HTTP ${conn.responseCode}: $resp")

                val reply = JSONObject(resp).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message")
                    .getString("content").trim()
                history.put(JSONObject().put("role", "assistant").put("content", reply))
                while (history.length() > 10) { history.remove(0); history.remove(0) }
                runOnUiThread {
                    sendButton.isEnabled = true
                    thinkingBubble?.let(messages::removeView)
                    thinkingBubble = null
                    addMessage("Jarvis", reply)
                }
            } catch (e: Exception) {
                history.remove(history.length() - 1)
                runOnUiThread {
                    sendButton.isEnabled = true
                    thinkingBubble?.let(messages::removeView)
                    thinkingBubble = null
                    addMessage("Jarvis", "I couldn't reach Groq: ${e.message ?: "connection error"}")
                }
            }
        }.start()
    }

    private fun showGroqKeyDialog() {
        val field = EditText(this).apply {
            hint = "Groq API key"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.BLACK)
            setPadding(24, 16, 24, 16)
            try {
                setText(readGroqKey().orEmpty())
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Couldn't read the saved key; enter it again.", Toast.LENGTH_LONG).show()
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Groq API key")
            .setMessage("The key is encrypted on this device and sent only to Groq when you chat.")
            .setView(field)
            .setPositiveButton("Save", null)
            .setNeutralButton("Remove", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val key = field.text.toString().trim()
                if (key.isEmpty()) {
                    field.error = "Enter a Groq API key"
                    return@setOnClickListener
                }
                try {
                    saveGroqKey(key)
                    dialog.dismiss()
                    addMessage("Jarvis", "Groq key saved securely on this device. You can chat with me now.")
                } catch (e: Exception) {
                    Toast.makeText(this, "Couldn't save the key: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                preferences.edit().remove("groq_key").apply()
                dialog.dismiss()
                addMessage("Jarvis", "Saved Groq key removed.")
            }
        }
        dialog.show()
    }

    private fun saveGroqKey(key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.iv + cipher.doFinal(key.toByteArray(StandardCharsets.UTF_8))
        preferences.edit().putString("groq_key", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    private fun readGroqKey(): String? {
        val stored = preferences.getString("groq_key", null) ?: return null
        val encrypted = Base64.decode(stored, Base64.NO_WRAP)
        require(encrypted.size > 12) { "Saved key data is invalid" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, encrypted, 0, 12))
        return String(cipher.doFinal(encrypted, 12, encrypted.size - 12), StandardCharsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    @Deprecated("Deprecated Android callback")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            2 -> {
                val command = pendingPermissionCommand
                pendingPermissionCommand = null
                if (grantResults.firstOrNull() == granted && command != null) {
                    handle(command)
                } else {
                    addMessage("Jarvis", "Contacts access wasn't granted. You can try using a phone number instead.")
                }
            }
            3 -> {
                if (grantResults.firstOrNull() == granted) listen()
                else addMessage("Jarvis", "Microphone access is needed for voice input.")
            }
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
