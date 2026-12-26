package com.scrabblelens.app.live

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.scrabblelens.app.R
import com.scrabblelens.app.game.MoveResult
import java.util.Locale

enum class Voice(val locale: Locale) {
    Polish(Locale.forLanguageTag("pl-PL")),
    English(Locale.US),
}

/** [voice] is null if the phone has no usable voice; [muted]: the media volume is at zero. */
data class SpeechStatus(val voice: Voice?, val muted: Boolean)

/**
 * Says what happened in the live mode. The words are Polish, so a Polish voice of any speech engine
 * on the phone comes first; without one, an English voice reads English sentences with the words
 * respelled. A voice that fails while speaking (often one that isn't downloaded) is replaced by
 * the next, which says the sentence again. Use on the main thread.
 */
class Speaker(private val context: Context, private val onStatus: (SpeechStatus) -> Unit) {
    /** A sentence in the language of the voice that will say it. */
    private class Phrases(val voice: Voice, val resources: Resources) {
        fun word(word: String) =
            if (voice == Voice.English) Pronunciation.forEnglish(word)
            else word.lowercase(voice.locale) // capitals may be spelled out letter by letter

        fun points(count: Int) = resources.getQuantityString(R.plurals.speech_points, count, count)
    }

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)

    /** What is left to try: every engine (null = the phone's default) in Polish, then in English. */
    private val options: ArrayDeque<Pair<String?, Voice>>

    private var speech: TextToSpeech? = null
    private var phrases: Phrases? = null
    /** Tells callbacks of a replaced engine from those of the current one. */
    private var attempt = 0
    private var sentences = 0

    /** Sentences not finished yet, by utterance id, in order. */
    private val open = LinkedHashMap<String, Phrases.() -> String>()

    init {
        val engines = context.packageManager
            .queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
            .map { it.serviceInfo.packageName }
        options = ArrayDeque(Voice.entries.flatMap { voice -> (listOf(null) + engines).map { it to voice } })
        tryNext()
    }

    private fun tryNext() {
        val current = ++attempt
        phrases = null
        speech?.shutdown()
        speech = null
        val (engine, voice) = options.removeFirstOrNull() ?: run {
            open.clear()
            report()
            return
        }
        // Posted, because an engine may answer before the constructor returns
        speech = TextToSpeech(context, { status -> main.post { if (current == attempt) start(status, voice) } }, engine)
        main.postDelayed({ if (current == attempt && phrases == null) tryNext() }, START_TIMEOUT)
    }

    private fun start(status: Int, voice: Voice) {
        if (phrases != null) return
        val speech = speech ?: return
        val usable = status == TextToSpeech.SUCCESS &&
            speech.setLanguage(voice.locale) >= TextToSpeech.LANG_AVAILABLE &&
            speech.voice?.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        if (!usable) return tryNext()

        val current = attempt
        speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) { main.post { open.remove(id) } }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = failed()
            override fun onError(id: String, errorCode: Int) = failed()
            private fun failed() { main.post { if (current == attempt) tryNext() } }
        })
        val configuration = Configuration(context.resources.configuration).apply { setLocale(voice.locale) }
        phrases = Phrases(voice, context.createConfigurationContext(configuration).resources)
        report()
        for ((id, sentence) in open.toList()) if (!speak(id, sentence)) return tryNext()
    }

    private fun speak(id: String, sentence: Phrases.() -> String): Boolean {
        val phrases = phrases ?: return true // said once a voice is ready
        return speech?.speak(phrases.sentence(), TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS
    }

    private fun report() =
        onStatus(SpeechStatus(phrases?.voice, muted = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0))

    private fun say(sentence: Phrases.() -> String) {
        if (phrases == null && speech == null) return report() // no voice at all
        val id = "${sentences++}"
        open[id] = sentence
        if (phrases != null) report() // the volume may have changed
        if (!speak(id, sentence)) tryNext()
    }

    fun say(text: Int, vararg args: Any) = say { resources.getString(text, *args) }

    fun sayUnknown(words: List<String>) =
        say { resources.getString(R.string.speech_unknown, words.joinToString(", ") { word(it) }) }

    /** "bajki, 20 punktów." For several words also the sum. [next]: whose turn it is now. */
    fun sayMove(move: MoveResult.Play, next: String?) = say {
        val parts = move.words.map { "${word(it.text)}, ${points(it.points)}" }.toMutableList()
        if (move.bonus > 0) parts += resources.getString(R.string.speech_bonus, points(move.bonus))
        if (parts.size > 1) parts += resources.getString(R.string.speech_total, points(move.points))
        if (next != null) parts += resources.getString(R.string.speech_next, next)
        parts.joinToString(". ", postfix = ".")
    }

    fun close() {
        attempt++
        open.clear()
        options.clear()
        speech?.shutdown()
        speech = null
        phrases = null
    }

    private companion object {
        const val START_TIMEOUT = 6000L
    }
}
