class Voice(private val ctx: Context, private val onText: (String) -> Unit) {
    private val tts = TextToSpeech(ctx) { it -> }
    private val sr = SpeechRecognizer.createSpeechRecognizer(ctx)

    init {
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.let(onText)
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) {}
            override fun onPartialResults(b: Bundle?) {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
    }

    fun listen() = sr.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
    fun speak(t: String) { tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "j") }
}You are Jarvis. Reply ONLY with JSON:
{"say":"short spoken reply","action":"none|open_app|call|alarm|whatsapp","arg":"","arg2":""}
alarm: arg=hour(24h), arg2=minute. whatsapp: arg=contact, arg2=message.
val j = JSONObject(claudeReply)
voice.speak(j.getString("say"))
Actions.run(ctx, j.getString("action"), j.optString("arg"), j.optString("arg2"))
