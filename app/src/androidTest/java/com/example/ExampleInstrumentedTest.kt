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
    fun rendererSurvivesStopStartAndActivityRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            lateinit var initialGlView: GLTextureView
            scenario.onActivity { activity ->
                assertAttachedLauncherLayers(activity)
                initialGlView = launcherGlView(activity)
            }
            waitForPresentedFrame(initialGlView, 1L, "initial Activity launch")
            val firstPresentation = initialGlView.presentedFrameCount

            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(Lifecycle.State.CREATED, scenario.state)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            waitForPresentedFrame(initialGlView, firstPresentation + 1L, "stop/start cycle")

            // Repeat recreation to exercise the handoff where a replacement
            // SurfaceTexture can arrive before the previous GL thread has exited.
            repeat(2) { recreation ->
                scenario.recreate()
                assertEquals(Lifecycle.State.RESUMED, scenario.state)

                lateinit var recreatedGlView: GLTextureView
                scenario.onActivity { activity ->
                    assertAttachedLauncherLayers(activity)
                    recreatedGlView = launcherGlView(activity)
                }
                waitForPresentedFrame(
                    recreatedGlView,
                    1L,
                    "Activity recreation ${recreation + 1}",
                )
            }
        }
    }

    private fun launcherGlView(activity: MainActivity): GLTextureView {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0) as ViewGroup
        return root.getChildAt(0) as GLTextureView
    }

    private fun waitForPresentedFrame(view: GLTextureView, minimumCount: Long, phase: String) {
        val deadline = android.os.SystemClock.uptimeMillis() + 30_000L
        while (view.presentedFrameCount < minimumCount &&
            android.os.SystemClock.uptimeMillis() < deadline
        ) {
            android.os.SystemClock.sleep(10L)
        }
        assertTrue(
            "The renderer must present a frame after $phase (count=${view.presentedFrameCount}, live=${view.hasLiveRenderThread})",
            view.presentedFrameCount >= minimumCount,
        )
    }

    private fun assertAttachedLauncherLayers(activity: MainActivity) {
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

    @Test
    fun permanentRendererStopCannotBeUndoneByResume() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var glView: GLTextureView
            scenario.onActivity { activity ->
                glView = launcherGlView(activity)
            }
            waitForPresentedFrame(glView, 1L, "permanent-stop test startup")

            scenario.onActivity {
                glView.stopRendering()
                glView.onResume()
                assertTrue(
                    "A permanent 2D fallback must not restart rendering on resume",
                    glView.isPermanentlyStopped,
                )
            }

            // Poll from the instrumentation thread so UI callbacks remain runnable.
            val stopDeadline = android.os.SystemClock.uptimeMillis() + 5_000L
            while (glView.hasLiveRenderThread &&
                android.os.SystemClock.uptimeMillis() < stopDeadline
            ) {
                android.os.SystemClock.sleep(10L)
            }
            assertTrue(
                "The GL render thread must terminate after permanent stop",
                !glView.hasLiveRenderThread,
            )
        }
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
