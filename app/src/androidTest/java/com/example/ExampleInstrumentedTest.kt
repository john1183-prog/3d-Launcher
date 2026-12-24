package com.example

import android.content.Intent
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun applicationContextMatchesInstalledPackage() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        // BuildConfig generation is intentionally disabled in this lightweight app.
        assertEquals("com.aistudio.atrium.vkmqrx", appContext.packageName)
    }

    @Test
    fun mainActivityResumesWithBothRenderingAndComposeLayersAttached() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)

                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                assertNotNull("Activity content root must exist", content)
                assertTrue("Activity must attach its root container", content.childCount > 0)

                val root = content.getChildAt(0) as? ViewGroup
                assertNotNull("Launcher root container must be a ViewGroup", root)
                assertEquals("Launcher must attach the GL scene and Compose overlay", 2, root!!.childCount)
                assertTrue("First layer must be the OpenGL texture surface", root.getChildAt(0) is GLTextureView)
                assertTrue("Second layer must be the Compose interaction layer", root.getChildAt(1) is ComposeView)
                assertTrue("Launcher root must be visible", root.isShown)
            }
        }
    }

    @Test
    fun rendererSurvivesStopStartAndActivityRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            scenario.onActivity { activity ->
                assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)
                assertAttachedLauncherLayers(activity)
            }

            scenario.recreate()

            scenario.onActivity { activity ->
                assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)
                assertAttachedLauncherLayers(activity)
            }
        }
    }

    private fun assertAttachedLauncherLayers(activity: MainActivity) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("Activity content root must exist after lifecycle transition", content)
        val root = content.getChildAt(0) as? ViewGroup
        assertNotNull("Launcher root must remain attached after lifecycle transition", root)
        assertEquals("Both rendering and interaction layers must survive lifecycle transitions", 2, root!!.childCount)
        assertTrue("OpenGL texture surface must remain attached", root.getChildAt(0) is GLTextureView)
        assertTrue("Compose interaction layer must remain attached", root.getChildAt(1) is ComposeView)
    }

    @Test
    fun homeIntentFilterIsRegisteredByApplication() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val matchingActivities = context.packageManager.queryIntentActivities(
            homeIntent,
            PackageManager.MATCH_DEFAULT_ONLY,
        )

        assertTrue(
            "The application must register an eligible Android HOME activity",
            matchingActivities.any { it.activityInfo.packageName == context.packageName },
        )
    }
}
