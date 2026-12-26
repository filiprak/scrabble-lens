package com.scrabblelens.app

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scrabblelens.app.ui.AppRoot
import com.scrabblelens.app.ui.ScrabbleLensTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC // the volume keys set the speech, not the ringer
        setContent { ScrabbleLensTheme { AppRoot() } }
    }
}
