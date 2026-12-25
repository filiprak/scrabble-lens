package com.scrabblelens.app.data

import android.content.Context
import androidx.core.content.edit
import com.scrabblelens.app.game.LetterValues

/** The current game and settings, kept in the app's private storage. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("scrabble-lens", Context.MODE_PRIVATE)

    var game: Game?
        get() = prefs.getString("game", null)?.let(Game::fromJson)
        set(value) = prefs.edit { putString("game", value?.toJson()) }

    var letterValues: LetterValues
        get() = LetterValues.decode(prefs.getString("letter_values", null).orEmpty())
        set(value) = prefs.edit { putString("letter_values", value.encode()) }

    /** Lets the updater read releases of the private GitHub repository. */
    var githubToken: String
        get() = prefs.getString("github_token", null).orEmpty()
        set(value) = prefs.edit { putString("github_token", value) }
}
