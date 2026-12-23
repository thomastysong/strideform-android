package app.strideform

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ProfileUiTest {
    @get:Rule val ui = createComposeRule()

    @Test fun exportToDocumentAndConfirmRestoreIntoEmptyJournal() {
        val original = Journal(profile = "Sam", routines = listOf(programs.first()))
        val state = mutableStateOf(original)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val document = File(context.cacheDir, "profile-test.json")
        // Return an app-private URI in place of Android's external document picker.
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                                             input: I, options: ActivityOptionsCompat?) {
                    dispatchResult(requestCode, Uri.fromFile(document))
                }
            }
        }
        ui.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                MaterialTheme(colorScheme = scheme) {
                    App(state.value) { change -> state.value = state.value.edited(change) }
                }
            }
        }
        ui.onNodeWithContentDescription("Profile and backup").performClick()
        ui.onNodeWithText("Export").performScrollTo().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText("Backup exported.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(original, document.inputStream().use(::readBackup).journal)
        ui.runOnIdle { state.value = Journal() }
        ui.onNodeWithText("Import").performScrollTo().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText("Restore journal?").fetchSemanticsNodes().isNotEmpty() }
        ui.runOnIdle { assertEquals(Journal(), state.value) }
        ui.onNodeWithText("Restore").performClick()
        ui.runOnIdle { assertEquals(original, state.value) }
        document.delete()
    }
}
