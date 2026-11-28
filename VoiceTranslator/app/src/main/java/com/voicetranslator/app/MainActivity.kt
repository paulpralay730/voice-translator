package com.voicetranslator.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/**
 * Voice Translator
 *  1. Listens with the phone's speech recognizer in the "From" language.
 *  2. Translates the text on-device with Google ML Kit into the "To" language.
 *  3. Shows both texts and (optionally) reads the translation aloud.
 */
class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    /** speechTag = BCP-47 tag for recognition / text-to-speech, mlkitCode = ML Kit translation language. */
    data class Lang(val name: String, val speechTag: String, val mlkitCode: String)

    private val languages = listOf(
        Lang("Chinese (Mandarin, Simplified)", "zh-CN", TranslateLanguage.CHINESE),
        Lang("Chinese (Mandarin, Taiwan)", "zh-TW", TranslateLanguage.CHINESE),
        Lang("Chinese (Cantonese)", "yue-Hant-HK", TranslateLanguage.CHINESE),
        Lang("English (US)", "en-US", TranslateLanguage.ENGLISH),
        Lang("English (UK)", "en-GB", TranslateLanguage.ENGLISH),
        Lang("English (India)", "en-IN", TranslateLanguage.ENGLISH),
        Lang("Hindi", "hi-IN", TranslateLanguage.HINDI),
        Lang("Bengali", "bn-IN", TranslateLanguage.BENGALI),
        Lang("Tamil", "ta-IN", TranslateLanguage.TAMIL),
        Lang("Telugu", "te-IN", TranslateLanguage.TELUGU),
        Lang("Marathi", "mr-IN", TranslateLanguage.MARATHI),
        Lang("Gujarati", "gu-IN", TranslateLanguage.GUJARATI),
        Lang("Kannada", "kn-IN", TranslateLanguage.KANNADA),
        Lang("Urdu", "ur-PK", TranslateLanguage.URDU),
        Lang("Japanese", "ja-JP", TranslateLanguage.JAPANESE),
        Lang("Korean", "ko-KR", TranslateLanguage.KOREAN),
        Lang("Vietnamese", "vi-VN", TranslateLanguage.VIETNAMESE),
        Lang("Thai", "th-TH", TranslateLanguage.THAI),
        Lang("Indonesian", "id-ID", TranslateLanguage.INDONESIAN),
        Lang("Malay", "ms-MY", TranslateLanguage.MALAY),
        Lang("Spanish", "es-ES", TranslateLanguage.SPANISH),
        Lang("French", "fr-FR", TranslateLanguage.FRENCH),
        Lang("German", "de-DE", TranslateLanguage.GERMAN),
        Lang("Italian", "it-IT", TranslateLanguage.ITALIAN),
        Lang("Portuguese (Brazil)", "pt-BR", TranslateLanguage.PORTUGUESE),
        Lang("Russian", "ru-RU", TranslateLanguage.RUSSIAN),
        Lang("Ukrainian", "uk-UA", TranslateLanguage.UKRAINIAN),
        Lang("Polish", "pl-PL", TranslateLanguage.POLISH),
        Lang("Dutch", "nl-NL", TranslateLanguage.DUTCH),
        Lang("Turkish", "tr-TR", TranslateLanguage.TURKISH),
        Lang("Arabic", "ar-SA", TranslateLanguage.ARABIC),
        Lang("Persian (Farsi)", "fa-IR", TranslateLanguage.PERSIAN),
        Lang("Hebrew", "he-IL", TranslateLanguage.HEBREW),
        Lang("Greek", "el-GR", TranslateLanguage.GREEK),
        Lang("Swedish", "sv-SE", TranslateLanguage.SWEDISH)
    )

    // Views
    private lateinit var fromSpinner: Spinner
    private lateinit var toSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var liveText: TextView
    private lateinit var hintText: TextView
    private lateinit var conversation: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var micButton: Button
    private lateinit var speakSwitch: SwitchCompat
    private lateinit var continuousSwitch: SwitchCompat

    // Engines
    private var recognizer: SpeechRecognizer? = null
    private var translator: Translator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    // State
    private var isListening = false        // user wants the mic on
    private var modelReady = false
    private var suppressSpinnerEvents = false
    private var utteranceCounter = 0
    private val handler = Handler(Looper.getMainLooper())

    private val from: Lang get() = languages[fromSpinner.selectedItemPosition]
    private val to: Lang get() = languages[toSpinner.selectedItemPosition]

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else setStatus("Microphone permission is needed to listen. You can allow it in Settings → Apps → Voice Translator.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        fromSpinner = findViewById(R.id.fromSpinner)
        toSpinner = findViewById(R.id.toSpinner)
        statusText = findViewById(R.id.statusText)
        liveText = findViewById(R.id.liveText)
        hintText = findViewById(R.id.hintText)
        conversation = findViewById(R.id.conversation)
        scroll = findViewById(R.id.scroll)
        micButton = findViewById(R.id.micButton)
        speakSwitch = findViewById(R.id.speakSwitch)
        continuousSwitch = findViewById(R.id.continuousSwitch)

        val names = languages.map { it.name }
        val adapterFrom = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        val adapterTo = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        fromSpinner.adapter = adapterFrom
        toSpinner.adapter = adapterTo

        // Defaults (remembered between launches): Chinese (Mandarin) -> English (US)
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        suppressSpinnerEvents = true
        fromSpinner.setSelection(prefs.getInt("from", 0).coerceIn(0, languages.size - 1))
        toSpinner.setSelection(prefs.getInt("to", 3).coerceIn(0, languages.size - 1))
        speakSwitch.isChecked = prefs.getBoolean("speak", true)
        continuousSwitch.isChecked = prefs.getBoolean("continuous", true)
        handler.post { suppressSpinnerEvents = false }

        val spinnerListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressSpinnerEvents) return
                onLanguagesChanged()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        fromSpinner.onItemSelectedListener = spinnerListener
        toSpinner.onItemSelectedListener = spinnerListener

        findViewById<Button>(R.id.swapButton).setOnClickListener {
            val f = fromSpinner.selectedItemPosition
            val t = toSpinner.selectedItemPosition
            suppressSpinnerEvents = true
            fromSpinner.setSelection(t)
            toSpinner.setSelection(f)
            handler.post {
                suppressSpinnerEvents = false
                onLanguagesChanged()
            }
        }

        findViewById<Button>(R.id.clearButton).setOnClickListener {
            conversation.removeAllViews()
            conversation.addView(hintText)
            liveText.text = ""
        }

        micButton.setOnClickListener {
            if (isListening) stopListening() else requestMicAndStart()
        }

        speakSwitch.setOnCheckedChangeListener { _, checked -> savePrefs(); if (!checked) tts?.stop() }
        continuousSwitch.setOnCheckedChangeListener { _, _ -> savePrefs() }

        tts = TextToSpeech(this, this)
        prepareTranslator()
    }

    // ---------------------------------------------------------------- translation

    private fun onLanguagesChanged() {
        val wasListening = isListening
        if (wasListening) stopListening()
        savePrefs()
        prepareTranslator()
        if (wasListening) requestMicAndStart()
    }

    private fun prepareTranslator() {
        translator?.close()
        translator = null
        modelReady = false

        if (from.mlkitCode == to.mlkitCode) {
            modelReady = true
            setStatus("Same language selected — the app will just transcribe what it hears.")
            return
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(from.mlkitCode)
            .setTargetLanguage(to.mlkitCode)
            .build()
        val t = Translation.getClient(options)
        translator = t

        setStatus("Preparing ${from.name} → ${to.name}… (first time: downloading a ~30 MB language pack)")
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                if (translator === t) {
                    modelReady = true
                    setStatus("Ready: ${from.name} → ${to.name}. Translation works offline for this pair.")
                }
            }
            .addOnFailureListener { e ->
                if (translator === t) {
                    setStatus("Could not download the language pack. Check your internet connection and pick the languages again. (${e.message})")
                }
            }
    }

    private fun translate(original: String) {
        val bubble = addBubble(original, isTranslation = false)
        val t = translator
        if (from.mlkitCode == to.mlkitCode || t == null) {
            afterTurn()
            return
        }
        if (!modelReady) {
            setStatus("Still downloading the language pack — this sentence will be translated when it is ready.")
        }
        // downloadModelIfNeeded() returns at once when the pack is already on the phone
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .onSuccessTask { t.translate(original) }
            .addOnSuccessListener { translated ->
                addBubble(translated, isTranslation = true, anchor = bubble)
                if (speakSwitch.isChecked) speak(translated) else afterTurn()
            }
            .addOnFailureListener { e ->
                addBubble("⚠ Translation failed: ${e.message}", isTranslation = true, anchor = bubble)
                afterTurn()
            }
    }

    // ---------------------------------------------------------------- speech recognition

    private fun requestMicAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("No speech recognition service found. Install or update the \"Google\" app (or \"Speech Recognition & Synthesis by Google\") from the Play Store.")
            return
        }
        isListening = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micButton.text = getString(R.string.stop)
        micButton.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
        listenOnce()
    }

    private fun listenOnce() {
        if (!isListening) return
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(recognitionListener)
            }
        }
        val tag = from.speechTag
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra("android.speech.extra.ONLY_RETURN_LANGUAGE_PREFERENCE", true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", 1500L)
            putExtra("android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", 1500L)
        }
        liveText.text = "Listening (${from.name})…"
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            setStatus("Could not start the microphone: ${e.message}")
            stopListening()
        }
    }

    private fun stopListening() {
        isListening = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micButton.text = getString(R.string.start)
        micButton.setBackgroundColor(ContextCompat.getColor(this, R.color.brand))
        liveText.text = ""
    }

    /** Called after a sentence has been translated (and spoken). Restarts the mic in continuous mode. */
    private fun afterTurn() {
        if (isListening && continuousSwitch.isChecked) {
            handler.postDelayed({ listenOnce() }, 250)
        } else if (isListening) {
            stopListening()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            liveText.text = "Translating…"
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) liveText.text = text
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
            liveText.text = ""
            if (text.isNullOrEmpty()) {
                afterTurn()
            } else {
                translate(text)   // mic stays off while translating/speaking, then afterTurn() restarts it
            }
        }

        override fun onError(error: Int) {
            if (!isListening) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    liveText.text = ""
                    if (continuousSwitch.isChecked) handler.postDelayed({ listenOnce() }, 200)
                    else stopListening()
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> {
                    recognizer?.destroy()
                    recognizer = null
                    handler.postDelayed({ listenOnce() }, 500)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    stopListening()
                    setStatus("Microphone permission was denied.")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> {
                    stopListening()
                    setStatus("Speech recognition needs an internet connection for ${from.name} on this phone (or download the offline speech pack in Google app settings).")
                }
                12, 13 -> { // ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE (Android 12+)
                    stopListening()
                    setStatus("This phone's speech recognizer does not support ${from.name} right now. Try connecting to the internet, or update the Google app.")
                }
                else -> {
                    stopListening()
                    setStatus("Speech recognition error ($error). Tap Start listening to try again.")
                }
            }
        }
    }

    // ---------------------------------------------------------------- text to speech

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                runOnUiThread { afterTurn() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread { afterTurn() }
            }
        })
    }

    private fun speak(text: String) {
        val engine = tts
        if (!ttsReady || engine == null) {
            afterTurn()
            return
        }
        val result = engine.setLanguage(Locale.forLanguageTag(to.speechTag))
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            setStatus("No voice installed for ${to.name}. Add it in Settings → Text-to-speech → Install voice data.")
            afterTurn()
            return
        }
        utteranceCounter += 1
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utt$utteranceCounter")
    }

    // ---------------------------------------------------------------- UI helpers

    private fun addBubble(text: String, isTranslation: Boolean, anchor: View? = null): TextView {
        if (hintText.parent != null) conversation.removeView(hintText)
        val dp = resources.displayMetrics.density
        val tv = TextView(this).apply {
            this.text = text
            setTextIsSelectable(false)
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(if (isTranslation) ContextCompat.getColor(this@MainActivity, R.color.brand) else Color.WHITE)
                if (!isTranslation) setStroke((1 * dp).toInt(), Color.parseColor("#DDE2EA"))
            }
            if (isTranslation) {
                setTextColor(Color.WHITE)
                textSize = 19f
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { speak(text) }
            } else {
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink))
                textSize = 16f
            }
            setOnLongClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("text", text))
                Toast.makeText(this@MainActivity, "Copied", Toast.LENGTH_SHORT).show()
                true
            }
        }
        val label = TextView(this).apply {
            this.text = if (isTranslation) to.name else from.name
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.muted))
        }
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isTranslation) Gravity.END else Gravity.START
            addView(label)
            addView(tv)
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = ((if (isTranslation) 4 else 14) * dp).toInt()
        }
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            if (isTranslation) marginStart = (40 * dp).toInt() else marginEnd = (40 * dp).toInt()
        }

        // Put the translation right after its original sentence
        val anchorBlock = anchor?.parent as? View
        val index = if (anchorBlock != null) conversation.indexOfChild(anchorBlock) + 1 else conversation.childCount
        conversation.addView(block, index, lp)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    private fun setStatus(msg: String) {
        statusText.text = msg
    }

    private fun savePrefs() {
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("from", fromSpinner.selectedItemPosition)
            .putInt("to", toSpinner.selectedItemPosition)
            .putBoolean("speak", speakSwitch.isChecked)
            .putBoolean("continuous", continuousSwitch.isChecked)
            .apply()
    }

    override fun onPause() {
        super.onPause()
        if (isListening) stopListening()
        tts?.stop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        translator?.close()
        tts?.shutdown()
        super.onDestroy()
    }
}
