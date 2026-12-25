package com.scrabblelens.app

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.scrabblelens.app.data.Store
import com.scrabblelens.app.ui.GameViewModel
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** Plays a turn with a sample photo in place of the camera's picture. */
class PlayTurnTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(object : ExternalResource() {
            override fun before() { Store(instrumentation.targetContext).game = null }
        })
        .around(GrantPermissionRule.grant(Manifest.permission.CAMERA))
        .around(compose)

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun scan(asset: String) {
        val file = File(instrumentation.targetContext.cacheDir, asset)
        instrumentation.context.assets.open(asset).use { input -> file.outputStream().use(input::copyTo) }
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[GameViewModel::class.java].scan(Uri.fromFile(file))
        }
        compose.waitUntil(60_000) { compose.onAllNodesWithText(text(R.string.review_title)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun scannedWordIsScored() {
        screenshot("1-setup")
        compose.onNodeWithText(text(R.string.start_game)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.scan_move)).performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(text(R.string.camera_hint))).fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(3000)
        screenshot("2-camera")

        scan("board-bajki.jpg")
        compose.onNodeWithText("BAJKI").performScrollTo().assertIsDisplayed()
        screenshot("3-review")
        compose.onNodeWithText(text(R.string.confirm_points, 20)).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.now_playing, text(R.string.player_n, 2))).assertIsDisplayed()
        screenshot("4-game")

        // The same board again: nothing new to count
        scan("board-bajki.jpg")
        compose.onNodeWithText(text(R.string.problem_none)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.fix_grid)).performScrollTo().performClick()
        screenshot("5-corners")
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()

        compose.onNodeWithContentDescription(text(R.string.settings)).performClick()
        screenshot("6-settings")
    }
}
