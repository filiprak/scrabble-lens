package com.scrabblelens.app.data

import android.content.Context
import androidx.core.content.edit
import com.scrabblelens.app.game.LetterValues

/** The current game and settings, kept in the app's private storage. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("scrabble-lens", Context.MODE_PRIVATE)

    init {
        // Up to 1.2.0 the updater needed a GitHub token; don't leave it on the phone
        if (prefs.contains("github_token")) prefs.edit { remove("github_token") }
    }

    var game: Game?
        get() = prefs.getString("game", null)?.let(Game::fromJson)
        set(value) = prefs.edit { putString("game", value?.toJson()) }

    /** Count clear moves without asking. */
    var autoCount: Boolean
        get() = prefs.getBoolean("auto_count", true)
        set(value) = prefs.edit { putBoolean("auto_count", value) }

    var letterValues: LetterValues
        get() = LetterValues.decode(prefs.getString("letter_values", null).orEmpty())
        set(value) = prefs.edit { putString("letter_values", value.encode()) }
}
