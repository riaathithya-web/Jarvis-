package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private val history = JSONArray()
    private val ui = Handler(Looper.getMainLooper())
    private val granted = PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Color.BLACK)
        }
        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 34f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Starting..."
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 40)
        }
        val talk = Button(this).apply {
            text = "TALK TO JARVIS"
            setOnClickListener { listen() }
        }
        val access = Button(this).apply {
            text = "ENABLE ACCESSIBILITY"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(talk)
        layout.addView(access)
        setContentView(layout)

        val need = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        ).filter { checkSelfPermission(it) != granted }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }

package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private val history = JSONArray()
    private val ui = Handler(Looper.getMainLooper())
    private val granted = PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Color.BLACK)
        }
        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 34f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Starting..."
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 40)
        }
        val talk = Button(this).apply {
            text = "TALK TO JARVIS"
            setOnClickListener { listen() }
        }
        val access = Button(this).apply {
            text = "ENABLE ACCESSIBILITY"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(talk)
        layout.addView(access)
        setContentView(layout)

        val need = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        ).filter { checkSelfPermission(it) != granted }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            tts.setLanguage(Locale("en", "IN"))
            tts.setPitch(0.85f)
            tts.setSpeechRate(0.92f)
            status.text = "Systems online."
            speak("Jarvis online. How may I help you, boss?")
        }
    }

    private fun speak(msg: String) {
        if (::tts.isInitialized) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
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
                status.text = text
                handle(text)
            }
        }
    }

    private fun handle(raw: String) {
        val c = raw.lowercase(Locale.ROOT).trim()
            .replace("a.m.", "am").replace("p.m.", "pm")
        val msg = Regex(
            "^(?:send (?:a )?(?:whatsapp )?message to|whatsapp|message|text)\\s+(.+?)\\s+(?:saying|that says|say)\\s+(.+)$"
        ).find(c)

        when {
            msg != null -> whatsapp(msg.groupValues[1], msg.groupValues[2])
            c.startsWith("open ") ->
                openApp(c.removePrefix("open ").removePrefix("the ").trim())
            c.startsWith("call ") -> call(c.removePrefix("call ").trim())
            c.contains("alarm") && Regex("\\d").containsMatchIn(c) -> alarm(c)
            else -> askClaude(raw)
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
        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"), null
            )?.use { if (it.moveToFirst()) return it.getString(0) }
        } catch (e: Exception) { }
        return null
    }

    private fun call(target: String) {
        val digits = target.filter { it.isDigit() }
        val number = if (digits.length >= 5) digits else findNumber(target)
        if (number == null) {
            speak("I could not find $target in your contacts, boss.")
            return
        }
        val canCall = checkSelfPermission(Manifest.permission.CALL_PHONE) == granted
        val action = if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        speak("Calling $target, boss.")
        startActivity(Intent(action, Uri.parse("tel:$number")))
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
        if (JarvisAccess.instance == null) {
            speak("Message is ready. Enable Jarvis accessibility to send it automatically.")
        } else {
            speak("Sending, boss.")
            tapSend(8)
        }
    }

    private fun tapSend(tries: Int) {
        if (tries == 0) return
        ui.postDelayed({
            if (JarvisAccess.instance?.click("Send") != true) tapSend(tries - 1)
        }, 1500)
    }

    private fun askClaude(text: String) {
        status.text = "Thinking..."
        history.put(JSONObject().put("role", "user").put("content", text))
        Thread {
            try {
                val body = JSONObject().apply {
                    put("model", "claude-sonnet-5-5")
                    put("max_tokens", 300)
                    put("system", "You are JARVIS, a witty voice assistant. " +
                        "Call the user boss. Answer in at most 3 short sentences. " +
                        "Plain text only, no markdown.")
                    put("messages", history)
                }
                val conn = (URL("https://api.anthropic.com/v1/messages")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("content-type", "application/json")
                    setRequestProperty("x-api-key", BuildConfig.CLAUDE_KEY)
                    setRequestProperty("anthropic-version", "2023-06-01")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val ok = conn.responseCode in 200..299
                val resp = (if (ok) conn.inputStream else conn.errorStream)
                    .bufferedReader().readText()
                if (!ok) throw Exception("HTTP ${conn.responseCode}: $resp")
                val reply = JSONObject(resp).getJSONArray("content")
                    .getJSONObject(0).getString("text")
                history.put(JSONObject().put("role", "assistant").put("content", reply))
                while (history.length() > 10) { history.remove(0); history.remove(0) }
                runOnUiThread { status.text = reply; speak(reply) }
            } catch (e: Exception) {
                history.remove(history.length() - 1)
                runOnUiThread {
                    status.text = "Error: ${e.message}"
                    speak("I could not reach Claude, boss.")
                }
            }
        }.start()
    }

    override fun onDestroy() {
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}￼Entererride fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            tts.setLanguage(Locale("en", "IN"))
            tts.setPitch(0.85f)
            tts.setSpeechRate(0.92f)
            status.text = "Systems online."
            speak("Jarvis online. How may I help you, boss?")
        }
    }

    private fun speak(msg: String) {
        if (::tts.isInitialized) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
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
                status.text = text
                handle(text)
            }
        }
    }

    private fun handle(raw: String) {
        val c = raw.lowercase(Locale.ROOT).trim()
            .replace("a.m.", "am").replace("p.m.", "pm")
        val msg = Regex(
            "^(?:send (?:a )?(?:whatsapp )?message to|whatsapp|message|text)\\s+(.+?)\\s+(?:saying|that says|say)\\s+(.+)$"
        ).find(c)

        when {
            msg != null -> whatsapp(msg.groupValues[1], msg.groupValues[2])
            c.startsWith("open ") ->
                openApp(c.removePrefix("open ").removePrefix("the ").trim())
            c.startsWith("call ") -> call(c.removePrefix("call ").trim())
            c.contains("alarm") && Regex("\\d").containsMatchIn(c) -> alarm(c)
            else -> askClaude(raw)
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
        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"), null
            )?.use { if (it.moveToFirst()) return it.getString(0) }
        } catch (e: Exception) { }
        return null
    }

    private fun call(target: String) {
        val digits = target.filter { it.isDigit() }
        val number = if (digits.length >= 5) digits else findNumber(target)
        if (number == null) {
            speak("I could not find $target in your contacts, boss.")
            return
        }
        val canCall = checkSelfPermission(Manifest.permission.CALL_PHONE) == granted
        val action = if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        speak("Calling $target, boss.")
        startActivity(Intent(action, Uri.parse("tel:$number")))
    }

    private fun alarm(c: String) {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(c)
