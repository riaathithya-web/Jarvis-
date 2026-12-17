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
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Telephony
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
    private data class PendingAction(
        val type: String,
        val target: String = "",
        val content: String = "",
        val hour: Int = 0,
        val minute: Int = 0,
        val seconds: Int = 0
    )

    private lateinit var tts: TextToSpeech
    private lateinit var messages: LinearLayout
    private lateinit var messageScroll: ScrollView
    private lateinit var composer: EditText
    private lateinit var sendButton: Button
    private lateinit var reactor: ArcReactorView
    private lateinit var stateLabel: TextView
    private lateinit var languageButton: Button
    private var thinkingBubble: TextView? = null
    private var pendingPermissionCommand: String? = null
    private var pendingAction: PendingAction? = null
    private var voiceLanguage = "en-IN"
    private var inputWasVoice = false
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
        val poweredBy = TextView(this).apply {
            text = "POWERED BY AATHI BHAI"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        reactor = ArcReactorView(this)
        reactor.onLowBatteryMode = {
            Toast.makeText(this, "Animation simplified to save battery.", Toast.LENGTH_LONG).show()
        }
        val reactorLayout = LinearLayout.LayoutParams(-1, dp(170))
        stateLabel = TextView(this).apply {
            text = ""
            textSize = 13f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
            minHeight = dp(24)
        }
        val settings = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        val keyButton = Button(this).apply {
            text = "SET GROQ KEY"
            setOnClickListener { showGroqKeyDialog() }
        }
        languageButton = Button(this).apply {
            text = "ENGLISH"
            setOnClickListener { cycleVoiceLanguage() }
        }
        val permissionButton = Button(this).apply {
            text = "PERMISSIONS"
            setOnClickListener { showPermissionSettings() }
        }
        settings.addView(keyButton, LinearLayout.LayoutParams(0, -2, 1f))
        settings.addView(languageButton, LinearLayout.LayoutParams(0, -2, 1f))
        settings.addView(permissionButton, LinearLayout.LayoutParams(0, -2, 1f))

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
        layout.addView(poweredBy)
        layout.addView(reactor, reactorLayout)
        layout.addView(stateLabel)
        layout.addView(settings)
        layout.addView(messageScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(inputRow)
        setContentView(layout)
        restoreConversation()
        reactor.postDelayed({ reactor.setState(JarvisState.IDLE) }, 1800)
        if (messages.childCount == 0) {
            addMessage(
                "Jarvis",
                "JARVIS online. Powered by Aathi Bhai. At your service, boss. Add your Groq key to start chatting."
            )
        }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            setVoiceFor("JARVIS online.")
            tts.setSpeechRate(0.92f)
            speak("JARVIS online. Powered by Aathi Bhai. At your service, boss.")
        }
    }

    private fun setVoiceFor(text: String) {
        val language = when {
            inputWasVoice -> voiceLanguage.substringBefore('-')
            text.any { it in '\u0B80'..'\u0BFF' } -> "ta"
            isTanglish(text) -> "ta"
            else -> "en"
        }
        val country = "IN"
        val voices = tts.voices.orEmpty().filter { it.locale.language == language }
        val notFemale = { voice: android.speech.tts.Voice ->
            !voice.name.contains("female", ignoreCase = true) &&
                !voice.name.contains("woman", ignoreCase = true)
        }
        val voice = voices.firstOrNull {
            it.locale.country == country &&
                it.name.contains("male", ignoreCase = true)
        } ?: voices.firstOrNull {
            it.name.contains("male", ignoreCase = true)
        } ?: voices.firstOrNull {
            it.locale.country == country && notFemale(it)
        } ?: voices.firstOrNull(notFemale)
        if (voice != null) {
            tts.voice = voice
        } else {
            tts.setLanguage(Locale(language, country))
        }
        tts.setPitch(0.68f)
    }

    private fun isTanglish(text: String): Boolean {
        val tamilWords = setOf(
            "aama", "ama", "anna", "enna", "epdi", "eppadi", "illa", "iruka",
            "irukku", "naan", "neenga", "pannu", "pannunga", "sari", "seri",
            "sollu", "sollunga", "venum", "vanakkam", "yenna", "saptiya"
        )
        return text.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).any { it in tamilWords }
    }

    private fun cycleVoiceLanguage() {
        voiceLanguage = when (voiceLanguage) {
            "en-IN" -> "ta-IN"
            "ta-IN" -> "en-IN"
            else -> "en-IN"
        }
        languageButton.text = if (voiceLanguage == "ta-IN") "தமிழ்" else "ENGLISH"
        addMessage(
            "Jarvis",
            if (voiceLanguage == "ta-IN") "Tamil voice recognition selected." else "English voice recognition selected.",
            speakMessage = false
        )
    }

    private fun setIdleState() {
        if (!::reactor.isInitialized) return
        reactor.setState(JarvisState.IDLE)
        stateLabel.text = ""
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun restoreConversation() {
        val saved = preferences.getString("chat_history", null) ?: return
        try {
            val savedHistory = JSONArray(saved)
            for (index in 0 until savedHistory.length()) {
                val item = savedHistory.getJSONObject(index)
                val role = item.getString("role")
                val content = item.getString("content")
                history.put(JSONObject().put("role", role).put("content", content))
                renderMessage(if (role == "user") "You" else "Jarvis", content)
            }
        } catch (e: Exception) {
            preferences.edit().remove("chat_history").apply()
            Toast.makeText(this, "Saved chat history couldn't be read and was cleared.", Toast.LENGTH_LONG).show()
        }
    }

    private fun trimHistory() {
        while (history.length() > 20) history.remove(0)
    }

    private fun renderMessage(speaker: String, text: String): TextView {
        val bubble = TextView(this).apply {
            this.text = "$speaker\n$text"
            textSize = 16f
            setTextColor(if (speaker == "You") Color.WHITE else Color.CYAN)
            setBackgroundColor(if (speaker == "You") Color.rgb(25, 45, 58) else Color.rgb(12, 27, 38))
            setPadding(16, 12, 16, 12)
        }
        messages.addView(bubble, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 6, 0, 6)
        })
        return bubble
    }

    private fun speak(msg: String) {
        if (!::tts.isInitialized) return
        setVoiceFor(msg)
        reactor.setState(JarvisState.SPEAKING)
        stateLabel.text = "Speaking"
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = runOnUiThread { setIdleState() }
            @Deprecated("Deprecated Android callback")
            override fun onError(utteranceId: String?) = runOnUiThread { setIdleState() }
        })
        tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
        reactor.setState(JarvisState.LISTENING)
        stateLabel.text = "Listening"
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != granted) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3)
            return
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLanguage)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak, boss")
        }
        try {
            startActivityForResult(i, 100)
        } catch (e: Exception) {
            setIdleState()
            speak("Voice recognition is unavailable.")
        }
    }

    @Deprecated("Deprecated Android callback")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        setIdleState()
        if (req == 100 && res == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (text != null) {
                composer.setText(text)
                sendMessage(text, spoken = true)
            }
        }
    }

    private fun sendTypedMessage() {
        val text = composer.text.toString().trim()
        if (text.isEmpty()) return
        composer.text.clear()
        sendMessage(text, spoken = false)
    }

    private fun sendMessage(text: String, spoken: Boolean) {
        inputWasVoice = spoken
        addMessage("You", text, speakMessage = false)
        handle(text)
    }

    private fun addMessage(
        speaker: String,
        text: String,
        speakMessage: Boolean = speaker == "Jarvis",
        persist: Boolean = true
    ): TextView {
        val bubble = renderMessage(speaker, text)
        if (persist && (speaker == "You" || (speaker == "Jarvis" && text != "Thinking..."))) {
            history.put(JSONObject().put("role", if (speaker == "You") "user" else "assistant").put("content", text))
            trimHistory()
            preferences.edit().putString("chat_history", history.toString()).apply()
        }
        messageScroll.post { messageScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        if (speakMessage && inputWasVoice) speak(text)
        return bubble
    }

    private fun handle(raw: String) {
        val c = raw.lowercase(Locale.ROOT).trim()
            .replace("a.m.", "am").replace("p.m.", "pm")
        val englishMessage = Regex(
            "^(?:send (?:a )?(?:whatsapp )?message to|whatsapp|message|text)\\s+(.+?)\\s+(?:saying|that says|say)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())
        val tamilMessage = Regex(
            "^(?:whatsapp|வாட்ஸ்அப்)\\s+(.+?)\\s+(?:க்கு\\s+)?(?:சொல்லு|எழுது|மெசேஜ்)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())
        val msg = englishMessage ?: tamilMessage
        val smsMessage = Regex(
            "^(?:send )?(?:sms|text)\\s+(.+?)\\s+(?:saying|that says|with)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())

        if (pendingAction != null) {
            when {
                isConfirmation(c) -> confirmPendingAction()
                isCancellation(c) -> {
                    pendingAction = null
                    addMessage("Jarvis", "Cancelled.", speakMessage = inputWasVoice)
                }
                else -> addMessage("Jarvis", "Please confirm the pending action with yes, or cancel it.", speakMessage = inputWasVoice)
            }
            return
        }

        when {
            isCallHandlingRequest(c) ->
                addMessage(
                    "Jarvis",
                    "Boss, Android doesn't give this app access to speak into an active phone call. I can't talk to the caller or monitor the call.",
                    speakMessage = inputWasVoice
                )
            isTicketRequest(c) -> prepareTicketSearch(raw)
            msg != null -> prepareWhatsApp(msg.groupValues[1], msg.groupValues[2])
            smsMessage != null -> prepareSms(smsMessage.groupValues[1], smsMessage.groupValues[2])
            c.contains("unread") && (c.contains("message") || c.contains("sms")) -> readRecentSms()
            c.contains("notification") -> summarizeNotifications()
            c.contains("near ") || c.contains("nearby") || c.contains("அருகில்") ->
                searchNearby(raw)
            c.contains("open calendar") || c.contains("calendar திற") -> openCalendar()
            c.contains("open photos") || c.contains("open gallery") || c.contains("புகைப்பட") ->
                openPhotos()
            c.contains("open files") || c.contains("file manager") || c.contains("கோப்பு") ->
                openFiles()
            c.startsWith("open ") || c.startsWith("திற ") ->
                openApp(c.removePrefix("open ").removePrefix("the ").removePrefix("திற ").trim())
            c.startsWith("call ") || c.startsWith("அழை ") || c.startsWith("கூப்பிடு ") ->
                prepareCall(c.removePrefix("call ").removePrefix("அழை ").removePrefix("கூப்பிடு ").trim())
            c.contains("timer") || c.contains("டைமர்") -> prepareTimer(c)
            c.contains("remind me") || c.contains("நினைவூட்டு") ->
                addMessage("Jarvis", "I can't create calendar reminders yet. I can set an alarm or timer.", speakMessage = inputWasVoice)
            (c.contains("alarm") || c.contains("wake me") || c.contains("அலாரம்") ||
                c.contains("எழுப்பு")) && Regex("\\d").containsMatchIn(c) -> prepareAlarm(c)
            else -> askBrain(raw)
        }
    }

    private fun isConfirmation(command: String): Boolean =
        Regex("^(yes|yeah|yep|confirm|send|do it|ஆம்|ஆமா|சரி|செய்|அனுப்பு)(\\b|\\s|$)")
            .containsMatchIn(command)

    private fun isCancellation(command: String): Boolean =
        Regex("^(no|nope|cancel|stop|வேண்டாம்|இல்லை|நிறுத்து)(\\b|\\s|$)")
            .containsMatchIn(command)

    private fun isCallHandlingRequest(command: String): Boolean =
        command.contains("hey you talk") || command.contains("hey nee pesu") ||
            command.contains("nee pesu") || command.contains("நீ பேசு") ||
            command.contains("கால் எடு") || command.contains("talk to caller")

    private fun prepareCall(target: String) {
        val digits = target.filter { it.isDigit() }
        if (digits.length < 5 && checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) {
            pendingPermissionCommand = "call $target"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            return
        }
        val number = if (digits.length >= 5) digits else findNumber(target)
        if (number == null) {
            addMessage("Jarvis", "I couldn't find $target in your contacts. You can try the phone number.", speakMessage = inputWasVoice)
            return
        }
        pendingAction = PendingAction("call", target = target, content = number)
        addMessage("Jarvis", "Call $target? Say yes to open the dialer, or cancel.", speakMessage = inputWasVoice)
    }

    private fun prepareWhatsApp(who: String, text: String) {
        var num = who.filter { it.isDigit() }
        if (num.length < 5 && checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) {
            pendingPermissionCommand = "whatsapp $who saying $text"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            return
        }
        if (num.length < 5) num = findNumber(who)?.filter { it.isDigit() } ?: ""
        if (num.isEmpty()) {
            addMessage("Jarvis", "I couldn't find $who in your contacts.", speakMessage = inputWasVoice)
            return
        }
        if (num.length == 10) num = "91$num"
        pendingAction = PendingAction("whatsapp", target = num, content = text)
        addMessage("Jarvis", "Draft for $who: “$text”. Say yes to open WhatsApp with this draft; you'll tap Send there.", speakMessage = inputWasVoice)
    }

    private fun prepareAlarm(command: String) {
        val match = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(command)
        if (match == null) {
            addMessage("Jarvis", "What time should I set the alarm for?", speakMessage = inputWasVoice)
            return
        }
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
        val period = match.groupValues[3]
        if (period == "pm" && hour in 1..11) hour += 12
        if (period == "am" && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) {
            addMessage("Jarvis", "That isn't a valid time.", speakMessage = inputWasVoice)
            return
        }
        pendingAction = PendingAction("alarm", hour = hour, minute = minute)
        addMessage(
            "Jarvis",
            "Set an alarm for %02d:%02d? Say yes to confirm or cancel.".format(hour, minute),
            speakMessage = inputWasVoice
        )
    }

    private fun prepareTimer(command: String) {
        val match = Regex("(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)").find(command)
        if (match == null) {
            addMessage("Jarvis", "How long should the timer run?", speakMessage = inputWasVoice)
            return
        }
        val amount = match.groupValues[1].toIntOrNull()
        val unit = match.groupValues[2]
        val multiplier = when {
            unit.startsWith("hour") || unit.startsWith("hr") -> 3600
            unit.startsWith("min") -> 60
            else -> 1
        }
        val seconds = (amount ?: 0) * multiplier
        if (seconds !in 1..86400) {
            addMessage("Jarvis", "Please choose a timer between 1 second and 24 hours.", speakMessage = inputWasVoice)
            return
        }
        pendingAction = PendingAction("timer", seconds = seconds)
        addMessage("Jarvis", "Set a timer for ${match.value}? Say yes to confirm or cancel.", speakMessage = inputWasVoice)
    }

    private fun confirmPendingAction() {
        val action = pendingAction ?: return
        pendingAction = null
        when (action.type) {
            "call" -> {
                addMessage("Jarvis", "Opening the dialer for ${action.target}. Confirm the call there.", speakMessage = inputWasVoice)
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(action.content)}")))
            }
            "whatsapp" -> openWhatsAppDraft(action.target, action.content)
            "alarm" -> setAlarm(action.hour, action.minute)
            "timer" -> setTimer(action.seconds)
            "tickets" -> openTicketSearch(action.content)
            "sms" -> openSmsDraft(action.target, action.content)
        }
    }

    private fun prepareSms(who: String, text: String) {
        val digits = who.filter { it.isDigit() }
        val number = if (digits.length >= 5) digits else findNumber(who)?.filter { it.isDigit() }
        if (number.isNullOrBlank()) {
            addMessage("Jarvis", "I couldn't find $who. Use a phone number or grant Contacts access.", speakMessage = inputWasVoice)
            return
        }
        pendingAction = PendingAction("sms", target = who, content = "$number|$text")
        addMessage("Jarvis", "SMS draft for $who: “$text”. Say yes to open it; you must tap Send.", speakMessage = inputWasVoice)
    }

    private fun openSmsDraft(target: String, payload: String) {
        val parts = payload.split("|", limit = 2)
        if (parts.size != 2) return
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${parts[0]}")).apply {
            putExtra("sms_body", parts[1])
        }
        try {
            startActivity(intent)
            addMessage("Jarvis", "SMS draft opened. Review it and tap Send.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No SMS app could open the draft.", speakMessage = inputWasVoice)
        }
    }

    private fun readRecentSms() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != granted) {
            requestPermissions(arrayOf(Manifest.permission.READ_SMS), 4)
            return
        }
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val rows = mutableListOf<String>()
        contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            var count = 0
            while (cursor.moveToNext() && count < 5) {
                val address = cursor.getString(0).orEmpty()
                val body = cursor.getString(1).orEmpty().replace(Regex("\\s+"), " ")
                rows.add("$address: $body")
                count++
            }
        }
        val summary = if (rows.isEmpty()) "No recent SMS found." else rows.joinToString("\n")
        addMessage("Jarvis", summary, speakMessage = inputWasVoice)
    }

    private fun summarizeNotifications() {
        if (!isNotificationListenerEnabled()) {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            addMessage("Jarvis", "Enable Jarvis in Notification access, then ask me again.", speakMessage = inputWasVoice)
            return
        }
        val saved = preferences.getString("notifications", "[]") ?: "[]"
        val list = try { JSONArray(saved) } catch (_: Exception) { JSONArray() }
        val rows = mutableListOf<String>()
        for (index in (list.length() - 8).coerceAtLeast(0) until list.length()) {
            val item = list.getJSONObject(index)
            val title = item.optString("title")
            val text = item.optString("text")
            if (title.isNotBlank() || text.isNotBlank()) rows.add("$title: $text")
        }
        val summary = if (rows.isEmpty()) "No saved notifications yet." else rows.distinct().joinToString("\n")
        addMessage("Jarvis", summary, speakMessage = inputWasVoice)
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = android.provider.Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.split(":").any { it.endsWith("/com.jarvis.app.JarvisNotificationListener") }
    }

    private fun searchNearby(request: String) {
        val place = request
            .replace(Regex("(?i)^find|(?i)^search|(?i)^nearby|(?i)near me|(?i)அருகில்"), "")
            .trim()
            .ifBlank { "places" }
        val uri = Uri.parse("https://www.google.com/maps/search/${Uri.encode("$place near me")}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            addMessage("Jarvis", "Nearby $place search opened in Maps.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "Maps couldn't open.", speakMessage = inputWasVoice)
        }
    }

    private fun openCalendar() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setData(CalendarContract.CONTENT_URI))
            addMessage("Jarvis", "Calendar opened.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No calendar app is available.", speakMessage = inputWasVoice)
        }
    }

    private fun openPhotos() {
        val intent = Intent(Intent.ACTION_VIEW).setType("image/*")
        try {
            startActivity(intent)
            addMessage("Jarvis", "Photo gallery opened.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No photo app is available.", speakMessage = inputWasVoice)
        }
    }

    private fun openFiles() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivity(intent)
            addMessage("Jarvis", "File chooser opened.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No file chooser is available.", speakMessage = inputWasVoice)
        }
    }

    private fun showPermissionSettings() {
        val missing = buildList {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != granted) add("microphone")
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != granted) add("contacts")
            if (checkSelfPermission(Manifest.permission.READ_SMS) != granted) add("SMS")
            if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != granted) add("calendar")
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != granted) add("location")
        }
        if (missing.isEmpty()) {
            addMessage("Jarvis", "Basic device permissions are granted. Notification access is separate.", speakMessage = inputWasVoice)
        } else {
            val code = 5
            requestPermissions(
                missing.map {
                    when (it) {
                        "microphone" -> Manifest.permission.RECORD_AUDIO
                        "contacts" -> Manifest.permission.READ_CONTACTS
                        "SMS" -> Manifest.permission.READ_SMS
                        "calendar" -> Manifest.permission.READ_CALENDAR
                        "location" -> Manifest.permission.ACCESS_FINE_LOCATION
                        else -> Manifest.permission.READ_CONTACTS
                    }
                }.distinct().toTypedArray(),
                code
            )
        }
    }

    private fun openWhatsAppDraft(number: String, text: String) {
        val uri = Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"))
            addMessage("Jarvis", "WhatsApp draft opened. Review it and tap Send when you're ready.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "WhatsApp isn't installed or couldn't open the draft.", speakMessage = inputWasVoice)
        }
    }

    private fun setAlarm(hour: Int, minute: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        try {
            startActivity(intent)
            addMessage("Jarvis", "Alarm set for %02d:%02d.".format(hour, minute), speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No alarm app is available to set that alarm.", speakMessage = inputWasVoice)
        }
    }

    private fun setTimer(seconds: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis timer")
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        try {
            startActivity(intent)
            addMessage("Jarvis", "Timer started for $seconds seconds.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "No timer app is available on this phone.", speakMessage = inputWasVoice)
        }
    }

    private fun isTicketRequest(command: String): Boolean {
        val asksToBook = Regex("\\b(book|booking|find|search|look for|show me|get me)\\b")
            .containsMatchIn(command) || command.contains("பதிவு") ||
            command.contains("டிக்கெட்")
        val ticketType = Regex(
            "\\b(tickets?|flights?|airfare|trains?|rail|buses?|coaches?|ferries?|movies?|cinema|concerts?|events?|shows?|sports?|museums?|attractions?|passes?)\\b"
        ).containsMatchIn(command) || command.contains("திரைப்பட") ||
            command.contains("நிகழ்ச்சி") || command.contains("விமான") ||
            command.contains("ரயில்") || command.contains("பேருந்து")
        return asksToBook && ticketType
    }

    private fun prepareTicketSearch(request: String) {
        pendingAction = PendingAction("tickets", content = request)
        addMessage(
            "Jarvis",
            "Search the web for ticket options for “$request”? Say yes to open results, or cancel.",
            speakMessage = inputWasVoice
        )
    }

    private fun openTicketSearch(request: String) {
        val query = "official booking options: $request"
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        )
        try {
            startActivity(intent)
            addMessage("Jarvis", "Search results are open. Compare providers and details; you must confirm and complete any booking or payment yourself.", speakMessage = inputWasVoice)
        } catch (e: Exception) {
            addMessage("Jarvis", "I couldn't open a browser to search for tickets.", speakMessage = inputWasVoice)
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
            addMessage("Jarvis", "I couldn't find $name, boss.", speakMessage = inputWasVoice)
        } else {
            try {
                startActivity(i)
                addMessage("Jarvis", "Opening $name, boss.", speakMessage = inputWasVoice)
            } catch (e: Exception) {
                addMessage("Jarvis", "I couldn't open $name.", speakMessage = inputWasVoice)
            }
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
        thinkingBubble = addMessage("Jarvis", "Thinking...", speakMessage = false)
        val speakReply = inputWasVoice
        reactor.setState(JarvisState.THINKING)
        stateLabel.text = "Thinking"
        val context = JSONArray()
        val firstMessage = (history.length() - 12).coerceAtLeast(0)
        for (index in firstMessage until history.length()) context.put(history.get(index))
        Thread {
            try {
                val msgs = JSONArray().put(
                    JSONObject().put("role", "system").put("content",
                        "You are JARVIS, the user's personal AI. Address them as boss. " +
                        "Use a calm, confident, intelligent, concise tone; dry wit only when fitting. " +
                        "Reply in the language used by the user: Tamil, English, or Tanglish; understand Tamil script and transliterated Tamil. " +
                        "Be accurate, say when unsure, and tutor step by step when asked. " +
                        "Device actions are available only through explicit Android results reported to you. Never claim access to unread Instagram DMs, private call audio, current booking inventory, or live location unless the app reports it. " +
                        "Never send, post, delete, pay, install, or change settings without showing the draft/action and receiving confirmation. " +
                        "Keep answers concise. Use plain text.")
                )
                for (i in 0 until context.length()) msgs.put(context.get(i))

                var resp = ""
                var ok = false
                var lastStatus = 0
                var lastError = ""
                val models = listOf(
                    "llama-3.3-70b-versatile",
                    "llama-3.1-8b-instant",
                    "openai/gpt-oss-120b"
                )
                for (model in models) {
                    val body = JSONObject().apply {
                        put("model", model)
                        put("max_tokens", 700)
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
                    lastStatus = conn.responseCode
                    ok = lastStatus in 200..299
                    resp = (if (ok) conn.inputStream else conn.errorStream)
                        .bufferedReader().readText()
                    conn.disconnect()
                    if (ok) break
                    lastError = try {
                        JSONObject(resp).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) {
                        resp.take(180)
                    }
                    if (lastStatus == 401) break
                }
                if (!ok) {
                    val detail = lastError.ifBlank { "HTTP $lastStatus" }
                    throw Exception(if (lastStatus == 401) "Groq rejected the API key: $detail" else "Groq request failed ($lastStatus): $detail")
                }

                val reply = JSONObject(resp).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message")
                    .getString("content").trim()
                runOnUiThread {
                    sendButton.isEnabled = true
                    thinkingBubble?.let(messages::removeView)
                    thinkingBubble = null
                    addMessage("Jarvis", reply, speakMessage = speakReply)
                    setIdleState()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    sendButton.isEnabled = true
                    thinkingBubble?.let(messages::removeView)
                    thinkingBubble = null
                    addMessage("Jarvis", "Groq error: ${e.message ?: "check the key and internet connection"}", speakMessage = speakReply)
                    setIdleState()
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
                    testGroqKey(key)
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

    private fun testGroqKey(apiKey: String) {
        Thread {
            try {
                val conn = (URL("https://api.groq.com/openai/v1/models")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val status = conn.responseCode
                val response = (if (status in 200..299) conn.inputStream else conn.errorStream)
                    .bufferedReader().readText()
                conn.disconnect()
                runOnUiThread {
                    if (status in 200..299) {
                        addMessage("Jarvis", "Groq key verified. AI chat is ready.")
                    } else {
                        val detail = try {
                            JSONObject(response).optJSONObject("error")?.optString("message").orEmpty()
                        } catch (_: Exception) {
                            ""
                        }
                        addMessage("Jarvis", "Groq key test failed ($status). ${detail.ifBlank { "Check that the key is active." }}")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    addMessage("Jarvis", "Couldn't test Groq: ${e.message ?: "network unavailable"}")
                }
            }
        }.start()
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
            4 -> {
                if (grantResults.firstOrNull() == granted) readRecentSms()
                else addMessage("Jarvis", "SMS access wasn't granted. Enable it in Android app permissions.")
            }
            5 -> {
                val denied = grantResults.any { it != granted }
                if (denied) {
                    addMessage("Jarvis", "Some permissions weren't granted. Open Android Settings for the remaining access.")
                } else {
                    addMessage("Jarvis", "Requested device permissions were granted.")
                }
            }
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
