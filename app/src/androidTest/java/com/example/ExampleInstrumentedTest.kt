package com.example

import android.content.Intent
import android.content.pm.PackageManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
    fun rendererRecoversAfterViewDetachAndReattachDuringUnwind() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val drawEntered = CountDownLatch(1)
            val releaseDraw = CountDownLatch(1)
            val firstDraw = AtomicBoolean(true)
            lateinit var testContainer: FrameLayout
            lateinit var testGlView: GLTextureView

            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                    .getChildAt(0) as ViewGroup
                testContainer = FrameLayout(activity)
                testGlView = GLTextureView(
                    context = activity,
                    renderer = object : android.opengl.GLSurfaceView.Renderer {
                        override fun onSurfaceCreated(
                            gl: javax.microedition.khronos.opengles.GL10?,
                            config: javax.microedition.khronos.egl.EGLConfig?,
                        ) = Unit

                        override fun onSurfaceChanged(
                            gl: javax.microedition.khronos.opengles.GL10?,
                            width: Int,
                            height: Int,
                        ) = Unit

                        override fun onDrawFrame(
                            gl: javax.microedition.khronos.opengles.GL10?,
                        ) {
                            if (firstDraw.compareAndSet(true, false)) {
                                drawEntered.countDown()
                                releaseDraw.await(30, TimeUnit.SECONDS)
                            }
                        }
                    },
                    onRendererUnavailable = {},
                    onGlContextCreated = {},
                )
                testContainer.addView(
                    testGlView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                root.addView(
                    testContainer,
                    0,
                    ViewGroup.LayoutParams(320, 320),
                )
                // Test views do not receive MainActivity's lifecycle forwarding.
                // Resume explicitly so the private renderer is allowed to draw.
                testGlView.onResume()
            }

            try {
                assertTrue(
                    "The test renderer must enter its first draw before detachment",
                    drawEntered.await(30, TimeUnit.SECONDS),
                )

                // Keep the old GL thread inside onDrawFrame while detaching and
                // reattaching the same view. The bounded detach join must not
                // create a second EGL owner; the old thread must hand off first.
                scenario.onActivity {
                    testContainer.removeView(testGlView)
                    assertTrue(
                        "The retiring GL thread must still be alive after the bounded detach join",
                        testGlView.hasLiveRenderThread,
                    )
                    testContainer.addView(
                        testGlView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            } finally {
                releaseDraw.countDown()
            }

            waitForPresentedFrame(
                testGlView,
                2L,
                "detach/reattach while the previous GL thread is unwinding",
            )
            scenario.onActivity {
                testContainer.removeView(testGlView)
                (testContainer.parent as? ViewGroup)?.removeView(testContainer)
            }
        }
    }

    @Test
    fun permanentRendererStopCannotBeUndoneByResume() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var glView: GLTextureView
            scenario.onActivity { activity ->
                glView = launcherGlView(activity)
            }
            waitForPresentedFrame(glView, 1L, "permanent-stop test startup")

            val renderThreadStopped = CountDownLatch(1)
            scenario.onActivity {
                glView.stopRenderingAndRun { renderThreadStopped.countDown() }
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
            assertTrue(
                "The cleanup callback must run after EGL teardown",
                renderThreadStopped.await(5, TimeUnit.SECONDS),
            )
        }
    }

    @Test
    fun staleSurfaceCallbacksCannotMutateReplacementSurface() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = GLTextureView(
            context,
            object : android.opengl.GLSurfaceView.Renderer {
                override fun onSurfaceCreated(
                    gl: javax.microedition.khronos.opengles.GL10?,
                    config: javax.microedition.khronos.egl.EGLConfig?,
                ) = Unit

                override fun onSurfaceChanged(
                    gl: javax.microedition.khronos.opengles.GL10?,
                    width: Int,
                    height: Int,
                ) = Unit

                override fun onDrawFrame(
                    gl: javax.microedition.khronos.opengles.GL10?,
                ) = Unit
            },
            {},
            {},
        )
        val retiring = android.graphics.SurfaceTexture(0)
        val replacement = android.graphics.SurfaceTexture(0)
        try {
            view.onSurfaceTextureAvailable(retiring, 120, 240)
            view.onSurfaceTextureAvailable(replacement, 360, 640)

            // Deliver callbacks from the retired surface after its replacement.
            view.onSurfaceTextureSizeChanged(retiring, 1, 1)
            assertTrue(
                "A stale destroy callback must not claim ownership of the replacement",
                view.onSurfaceTextureDestroyed(retiring),
            )

            assertSameSurface(replacement, readSurfaceTexture(view))
            assertEquals(360, readSurfaceDimension(view, "surfaceWidth"))
            assertEquals(640, readSurfaceDimension(view, "surfaceHeight"))
        } finally {
            retiring.release()
            replacement.release()
        }
    }

    private fun readSurfaceTexture(view: GLTextureView): android.graphics.SurfaceTexture? {
        val field = GLTextureView::class.java.getDeclaredField("surfaceTexture")
        field.isAccessible = true
        return field.get(view) as? android.graphics.SurfaceTexture
    }

    private fun readSurfaceDimension(view: GLTextureView, fieldName: String): Int {
        val field = GLTextureView::class.java.getDeclaredField(fieldName)
        field.isAccessible = true
        return field.getInt(view)
    }

    private fun assertSameSurface(
        expected: android.graphics.SurfaceTexture,
        actual: android.graphics.SurfaceTexture?,
    ) {
        assertTrue("The replacement SurfaceTexture must remain current", expected === actual)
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
