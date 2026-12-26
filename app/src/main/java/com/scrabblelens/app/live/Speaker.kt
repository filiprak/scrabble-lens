package com.scrabblelens.app.live

import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import com.scrabblelens.app.R
import com.scrabblelens.app.game.MoveResult
import java.util.Locale

/**
 * Says what happened in the live mode. Always in Polish, whatever the app's language: the words of
 * the game are Polish and need a Polish voice.
 */
class Speaker(context: Context, private val onVoiceMissing: () -> Unit) {
    private val polish = Locale.forLanguageTag("pl-PL")
    private val resources = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(polish) }
    ).resources

    private var ready = false
    private var waiting: String? = null
    private val speech: TextToSpeech = TextToSpeech(context) { status -> start(status) }

    private fun start(status: Int) {
        val found = status == TextToSpeech.SUCCESS && speech.setLanguage(polish) >= TextToSpeech.LANG_AVAILABLE
        if (!found) {
            onVoiceMissing()
            return
        }
        ready = true
        waiting?.let(::say)
        waiting = null
    }

    private fun say(text: String) {
        if (ready) speech.speak(text, TextToSpeech.QUEUE_ADD, null, null) else waiting = text
    }

    fun say(text: Int, vararg args: Any) = say(resources.getString(text, *args))

    /** "bajki, 20 punktów." For several words also the sum. [next]: whose turn it is now. */
    fun sayMove(move: MoveResult.Play, next: String?) {
        // Lowercase: capitals may be spelled out letter by letter
        val parts = move.words.map { "${it.text.lowercase(polish)}, ${points(it.points)}" }.toMutableList()
        if (move.bonus > 0) parts += resources.getString(R.string.speech_bonus, points(move.bonus))
        if (parts.size > 1) parts += resources.getString(R.string.speech_total, points(move.points))
        if (next != null) parts += resources.getString(R.string.speech_next, next)
        say(parts.joinToString(". ", postfix = "."))
    }

    private fun points(count: Int) = resources.getQuantityString(R.plurals.speech_points, count, count)

    fun close() = speech.shutdown()
}
