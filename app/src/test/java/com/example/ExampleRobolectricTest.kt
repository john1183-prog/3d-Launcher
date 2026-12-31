package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.AtriumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun systemWidgetPickerResultMustMatchAllocatedIdAndSuccessfulResult() {
    val allocated = 42
    assertEquals(
      allocated,
      resolveSystemWidgetPickResultId(Activity.RESULT_OK, Activity.RESULT_OK, allocated, allocated),
    )
    assertEquals(
      AppWidgetManager.INVALID_APPWIDGET_ID,
      resolveSystemWidgetPickResultId(Activity.RESULT_CANCELED, Activity.RESULT_OK, allocated, allocated),
    )
    assertEquals(
      AppWidgetManager.INVALID_APPWIDGET_ID,
      resolveSystemWidgetPickResultId(Activity.RESULT_OK, Activity.RESULT_OK, allocated, AppWidgetManager.INVALID_APPWIDGET_ID),
    )
    assertEquals(
      AppWidgetManager.INVALID_APPWIDGET_ID,
      resolveSystemWidgetPickResultId(Activity.RESULT_OK, Activity.RESULT_OK, allocated, allocated + 1),
    )
    assertEquals(
      AppWidgetManager.INVALID_APPWIDGET_ID,
      resolveSystemWidgetPickResultId(Activity.RESULT_OK, Activity.RESULT_OK, AppWidgetManager.INVALID_APPWIDGET_ID, allocated),
    )
  }

  @Test
  fun widgetConsentOnlyFinalizesSuccessfulResultWithRestoredProviderAndValidId() {
    val allocated = 73
    assertTrue(
      shouldFinalizeWidgetConsentResult(Activity.RESULT_OK, Activity.RESULT_OK, allocated, true),
    )
    assertFalse(
      shouldFinalizeWidgetConsentResult(Activity.RESULT_CANCELED, Activity.RESULT_OK, allocated, true),
    )
    assertFalse(
      shouldFinalizeWidgetConsentResult(Activity.RESULT_OK, Activity.RESULT_OK, allocated, false),
    )
    assertFalse(
      shouldFinalizeWidgetConsentResult(
        Activity.RESULT_OK,
        Activity.RESULT_OK,
        AppWidgetManager.INVALID_APPWIDGET_ID,
        true,
      ),
    )
  }

  @Test
  fun phoneQuickActionUsesSafeDialIntentWithoutCallPermission() {
    val intent = createPhoneDialIntent()
    assertEquals(Intent.ACTION_DIAL, intent.action)
    assertEquals("tel", intent.data?.scheme)
    assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    assertTrue(intent.action != Intent.ACTION_CALL)
  }

  @Test
  fun workProfileLaunchNeverFallsBackToPersonalPackageManagerLaunch() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val prefs = base.getSharedPreferences("test_work_profile_launch_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()
    var startedIntent: Intent? = null
    val context = object : ContextWrapper(base) {
      override fun startActivity(intent: Intent) {
        startedIntent = intent
      }
    }
    val router = AppRouterAndStorage(context, prefs)
    val workApp = LaunchableApp(
      "com.sample.work|work|Main", "com.sample.work", "Main", "Work App",
      AppCategoryBucket.OTHER, true, null, null, null,
    )

    assertFalse(router.launchApp(workApp))
    assertNull(startedIntent)
  }

  @Test
  fun iconDecodingRejectsMainThreadAndAllowsBackgroundDispatcher() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_icon_dispatcher_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()
    val router = AppRouterAndStorage(context, prefs)
    val app = LaunchableApp(
      "com.sample.icon-dispatch", "com.sample.icon-dispatch", "Main", "Icon",
      AppCategoryBucket.OTHER, false, null, null, null,
    )

    val mainThreadFailure = runCatching { router.loadAppIconBitmap(app) }.exceptionOrNull()
    assertTrue(mainThreadFailure is IllegalStateException)

    val result = AtomicReference<Bitmap?>()
    val failure = AtomicReference<Throwable?>()
    val worker = Thread {
      try {
        result.set(router.loadAppIconBitmap(app))
      } catch (error: Throwable) {
        failure.set(error)
      }
    }
    worker.start()
    worker.join(5_000)

    assertTrue(!worker.isAlive)
    assertNull(failure.get())
    assertNull(result.get())
  }

  @Test
  fun malformedWidgetRecordDoesNotDiscardLaterValidWidgets() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_widget_restore_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear()
      .putString(
        "custom_widgets_json",
        """[{"id":"broken","kind":"UNKNOWN_KIND"},{"id":"valid_note","kind":"SMART_NOTE","frameStyle":"BRASS","span":"WIDE_2X1"}]""",
      )
      .commit()

    val store = WidgetAndPosterStore(context, prefs)

    assertEquals(listOf("valid_note"), store.getWidgets().map { it.id })
  }

  @Test
  fun `app name matches Atrium`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Atrium", context.getString(R.string.app_name))
  }

  @Test
  fun `router persists bindings, pins, work profile splits, arrival tray, and modular sockets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_atelier_router_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val router = AppRouterAndStorage(context, prefs)
    val apps = listOf(
      LaunchableApp("com.android.chrome", "com.android.chrome", "Main", "Chrome", AppCategoryBucket.OTHER, false, null, null, null),
      LaunchableApp("com.anthropic.claude", "com.anthropic.claude", "Main", "Claude", AppCategoryBucket.PRODUCTIVITY, false, null, null, null),
      LaunchableApp("com.anthropic.claude|work|Main", "com.anthropic.claude", "Main", "Claude", AppCategoryBucket.PRODUCTIVITY, true, null, null, null),
      LaunchableApp("com.spotify.music", "com.spotify.music", "Main", "Spotify", AppCategoryBucket.AUDIO, false, null, null, null),
      LaunchableApp("com.example.game1", "com.example.game1", "Main", "Apex Drift", AppCategoryBucket.GAME, false, null, null, null),
      LaunchableApp("com.example.game2", "com.example.game2", "Main", "Tactics Arena", AppCategoryBucket.GAME, false, null, null, null),
    )

    val world = AtelierWorldConfig.parse()

    val claudePersonal = world.stations.first { it.id == "ai_claude_personal" }
    val claudeWork = world.stations.first { it.id == "ai_claude_work" }
    assertEquals("com.anthropic.claude", router.resolveAppForStation(claudePersonal, apps)?.key)
    assertEquals("com.anthropic.claude|work|Main", router.resolveAppForStation(claudeWork, apps)?.key)

    val spotify = apps.first { it.packageName == "com.spotify.music" }
    val jukebox = world.stations.first { it.id == "arena_jukebox" }
    assertEquals("com.spotify.music", router.resolveAppForStation(jukebox, apps)?.packageName)

    router.bindAppToStation("foundry_termux", spotify)
    val routerReloaded = AppRouterAndStorage(context, prefs)
    val termux = world.stations.first { it.id == "foundry_termux" }
    assertEquals("com.spotify.music", routerReloaded.resolveAppForStation(termux, apps)?.packageName)

    routerReloaded.togglePinApp(spotify)
    assertTrue(routerReloaded.isPinned(spotify.key))
    val frequent = routerReloaded.computeFrequentApps(apps, limit = 4)
    assertTrue(frequent.size <= 4)
    assertEquals("com.spotify.music", frequent.first().packageName)

    routerReloaded.recordPackageAdded("com.example.game2")
    assertEquals("com.example.game2", routerReloaded.getArrivalApp(apps)?.packageName)

    val dynamicSockets = routerReloaded.buildDynamicSockets(world, apps)
    assertTrue(dynamicSockets.any { it.zoneId == "arena" && it.isDynamicSocket })
  }

  @Test
  fun `frequent app cache refreshes after launches pins and catalog replacement`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_frequent_app_cache_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()
    val router = AppRouterAndStorage(context, prefs)
    val first = LaunchableApp(
      "com.sample.orchid", "com.sample.orchid", "Main", "Orchid",
      AppCategoryBucket.OTHER, false, null, null, null,
    )
    val second = LaunchableApp(
      "com.sample.quartz", "com.sample.quartz", "Main", "Quartz",
      AppCategoryBucket.OTHER, false, null, null, null,
    )
    val third = LaunchableApp(
      "com.sample.cobalt", "com.sample.cobalt", "Main", "Cobalt",
      AppCategoryBucket.OTHER, false, null, null, null,
    )
    val apps = listOf(first, second, third)

    assertEquals(first.key, router.computeFrequentApps(apps, limit = 3).first().key)
    router.recordAppLaunch(second)
    assertEquals(second.key, router.computeFrequentApps(apps, limit = 3).first().key)

    router.togglePinApp(third)
    assertEquals(third.key, router.computeFrequentApps(apps, limit = 3).first().key)

    val replacement = third.copy(label = "Cobalt Updated")
    val refreshedCatalog = listOf(first, second, replacement)
    assertTrue(router.computeFrequentApps(refreshedCatalog, limit = 3).first() === replacement)
  }

  @Test
  fun `pure 3D viewport has no on-screen buttons and swipe-up room dock launches camera, drawer, and binding`() {
    val world = AtelierWorldConfig.parse()
    val apps = listOf(
      LaunchableApp("com.android.chrome", "com.android.chrome", "Main", "Chrome", AppCategoryBucket.OTHER, false, null, null, null),
      LaunchableApp("com.example.notes", "com.example.notes", "Main", "Field Notes", AppCategoryBucket.PRODUCTIVITY, false, null, null, null),
    )
    var cameraTapped = false
    var resetTapped = false
    var settingsOpened = false
    var boundResult: Pair<String, String>? = null
    var uiState by mutableStateOf(
      AtriumUiState(
        currentZone = world.zones.first(),
        activeStations = world.stations,
        installedApps = apps,
        frequentApps = apps,
        zoneAppCounts = mapOf("bridge" to 4, "aicore" to 12, "arena" to 2),
      )
    )

    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = uiState,
          world = world,
          onMoveInput = { _, _ -> },
          onLookDelta = { _, _ -> },
          onSurfaceTap = { _, _ -> },
          onQuickCamera = { cameraTapped = true },
          onResetSpawn = { resetTapped = true },
          onOpenRoomDock = { uiState = uiState.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { uiState = uiState.copy(isRoomDockOpen = false, isEyeLevelPanelOpen = false) },
          onOpenMoreTools = { uiState = uiState.copy(isRoomDockOpen = false, isMoreToolsOpen = true) },
          onCloseMoreTools = { uiState = uiState.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false) },
          onOpenDrawer = { uiState = uiState.copy(isDrawerOpen = true) },
          onCloseDrawer = { uiState = uiState.copy(isDrawerOpen = false, searchQuery = "") },
          onSearchChange = { q -> uiState = uiState.copy(searchQuery = q) },
          onLaunchApp = {},
          onStartBindAppToStation = { app -> uiState = uiState.copy(appPendingStationBind = app) },
          onConfirmBindAppToStation = { station, app ->
            boundResult = station.id to app.packageName
            uiState = uiState.copy(appPendingStationBind = null)
          },
          onDismissBindSheet = { uiState = uiState.copy(appPendingStationBind = null) },
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onOpenSettings = { settingsOpened = true },
          onTogglePinApp = {},
          onWalkToZone = {},
          isPinned = { false },
        )
      }
    }

    composeTestRule.waitForIdle()
    // Confirm old persistent HUD buttons, top bars, and Settings are completely hidden on main viewport
    composeTestRule.onNodeWithTag("quick_camera_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("open_drawer_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("open_widgets_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("reset_spawn_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("zone_quick_bar").assertDoesNotExist()
    composeTestRule.onNodeWithTag("compass_bar").assertDoesNotExist()
    composeTestRule.onNodeWithTag("corner_minimap").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_settings_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_customize_room_button").assertDoesNotExist()

    // Bottom curve handle opens the Frosted Dark Crystal room dock with 4 primary buttons + More
    composeTestRule.onNodeWithTag("bottom_dock_handle").assertIsDisplayed().performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("room_teleport_dock").assertIsDisplayed()
    composeTestRule.onNodeWithTag("crystal_preview_bridge", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_camera_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_apps_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_spawn_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_settings_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_more_button").assertIsDisplayed()
    // Secondary tools are tucked cleanly into MoreToolsOverflowSheet (not cluttering the primary dock)
    composeTestRule.onNodeWithTag("dock_widgets_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_art_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_customize_room_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_save_vista_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_sky_mood_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("dock_eye_level_button").assertDoesNotExist()

    composeTestRule.onNodeWithTag("dock_camera_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(cameraTapped)

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_settings_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(settingsOpened)

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_spawn_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(resetTapped)

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_apps_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_drawer_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("drawer_search_input").performTextInput("Notes")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_tile_com.example.notes").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Pin Field Notes to Hot-Desk Halo").assertExists()
    // The tile's geometric center is now the separate pin target below the icon.
    // Long-press within the 52 dp icon region to exercise app binding, not pinning.
    composeTestRule.onNodeWithTag("app_tile_com.example.notes")
      .performTouchInput { longClick(androidx.compose.ui.geometry.Offset(26f * composeTestRule.density.density, 26f * composeTestRule.density.density)) }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("prop_binding_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("prop_binding_list")
      .performScrollToNode(hasTestTag("bind_prop_foundry_termux"))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bind_prop_foundry_termux").performClick()
    composeTestRule.waitForIdle()
    assertEquals("foundry_termux" to "com.example.notes", boundResult)
  }

  @Test
  fun `widget and poster store persists customization, wall slot exclusivity, and write-ups`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_widgets_posters_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val store = WidgetAndPosterStore(context, prefs)
    assertTrue(store.getWidgets().any { it.wallSlot == WidgetWallSlot.BRIDGE_WALL })
    assertTrue(store.getPosters().containsKey("bridge_poster_0"))

    val added = store.addSmartWidget(
      kind = WidgetKind.SMART_NOTE,
      label = "Bridge Note",
      header = "MORNING GOALS",
      note = "Sketch floorplan and test widgets",
      style = WidgetFrameStyle.TERRACOTTA,
      targetWallSlot = WidgetWallSlot.BRIDGE_WALL,
    )
    store.updateWidgetCustomization(added.copy(span = WidgetSpan.TALL_2X2))

    val reloaded = WidgetAndPosterStore(context, prefs)
    val bridgeMounted = reloaded.getWidgets().filter { it.wallSlot == WidgetWallSlot.BRIDGE_WALL }
    assertEquals(1, bridgeMounted.size)
    assertEquals("MORNING GOALS", bridgeMounted.first().customHeader)
    assertEquals(WidgetSpan.TALL_2X2, bridgeMounted.first().span)

    val customPoster = WallPosterConfig(
      propId = "sanctuary_poster_0",
      mode = PosterMode.WRITE_UP,
      title = "ARCHITECT'S NOTE",
      body = "Stay curious and keep frames uncluttered.",
      theme = PosterTheme.TERRACOTTA,
      artPreset = PosterArtPreset.BAUHAUS_LOFT,
    )
    reloaded.savePoster(customPoster)
    val reloadedAgain = WidgetAndPosterStore(context, prefs)
    val savedPoster = reloadedAgain.getPoster("sanctuary_poster_0")
    assertEquals("ARCHITECT'S NOTE", savedPoster.title)
    assertEquals(PosterTheme.TERRACOTTA, savedPoster.theme)
  }

  @Test
  fun `single-finger look up does not open drawer, while two-finger swipe up and dock widget-poster editors work`() {
    val world = AtelierWorldConfig.parse()
    var lookPitchSum = 0f
    var savedPoster: WallPosterConfig? = null
    var updatedWidget: CustomWidgetItem? = null

    val initialWidget = CustomWidgetItem(
      id = "w1",
      kind = WidgetKind.SMART_NOTE,
      label = "Focus",
      customHeader = "OLD HEADER",
      customNote = "Body",
      wallSlot = WidgetWallSlot.BRIDGE_WALL,
    )

    var uiState by mutableStateOf(
      AtriumUiState(
        currentZone = world.zones.first(),
        activeStations = world.stations,
        widgets = listOf(initialWidget),
        wallPosters = mapOf(
          "bridge_poster_0" to WallPosterConfig(
            propId = "bridge_poster_0",
            mode = PosterMode.WRITE_UP,
            title = "WELCOME",
            body = "Initial note",
            theme = PosterTheme.PARCHMENT,
            artPreset = PosterArtPreset.NOCTURNE_GRID,
          )
        ),
      )
    )

    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = uiState,
          world = world,
          onMoveInput = { _, _ -> },
          onLookDelta = { _, dpitch -> lookPitchSum += dpitch },
          onSurfaceTap = { _, _ -> },
          onQuickCamera = {},
          onResetSpawn = {},
          onOpenRoomDock = { uiState = uiState.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { uiState = uiState.copy(isRoomDockOpen = false, isEyeLevelPanelOpen = false) },
          onOpenMoreTools = { uiState = uiState.copy(isRoomDockOpen = false, isMoreToolsOpen = true) },
          onCloseMoreTools = { uiState = uiState.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false) },
          onOpenDrawer = { uiState = uiState.copy(isDrawerOpen = true) },
          onCloseDrawer = { uiState = uiState.copy(isDrawerOpen = false) },
          onOpenWidgets = { slot -> uiState = uiState.copy(isWidgetsOpen = true, widgetFocusSlot = slot) },
          onCloseWidgets = { uiState = uiState.copy(isWidgetsOpen = false, widgetFocusSlot = null) },
          onOpenPosterEditor = { id -> uiState = uiState.copy(editingPosterPropId = id) },
          onClosePosterEditor = { uiState = uiState.copy(editingPosterPropId = null) },
          onSavePoster = { cfg ->
            savedPoster = cfg
            uiState = uiState.copy(
              wallPosters = uiState.wallPosters + (cfg.propId to cfg),
              editingPosterPropId = null,
            )
          },
          onUpdateWidget = { w ->
            updatedWidget = w
            uiState = uiState.copy(widgets = uiState.widgets.map { if (it.id == w.id) w else it })
          },
          onSearchChange = {},
          onLaunchApp = {},
          onStartBindAppToStation = {},
          onConfirmBindAppToStation = { _, _ -> },
          onDismissBindSheet = {},
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onTogglePinApp = {},
          onWalkToZone = {},
          isPinned = { false },
        )
      }
    }

    composeTestRule.waitForIdle()

    // 1. Single-finger drag-world swipe up tilts camera DOWN (dpitch < 0) and does NOT open drawer
    composeTestRule.onNodeWithTag("navigation_touch_surface").performTouchInput {
      val start = androidx.compose.ui.geometry.Offset(width * 0.75f, height * 0.85f)
      val end = androidx.compose.ui.geometry.Offset(width * 0.75f, height * 0.25f)
      down(start)
      moveTo(end)
      up()
    }
    composeTestRule.waitForIdle()
    assertTrue("Drag-world swipe up should tilt pitch down (dpitch < 0)", lookPitchSum < 0f)
    assertEquals(false, uiState.isDrawerOpen)

    // 2. Two-finger swipe up on look surface opens App Drawer
    composeTestRule.onNodeWithTag("navigation_touch_surface").performTouchInput {
      val f1Start = androidx.compose.ui.geometry.Offset(width * 0.40f, height * 0.80f)
      val f2Start = androidx.compose.ui.geometry.Offset(width * 0.60f, height * 0.80f)
      down(0, f1Start)
      down(1, f2Start)
      moveTo(0, androidx.compose.ui.geometry.Offset(width * 0.40f, height * 0.35f))
      moveTo(1, androidx.compose.ui.geometry.Offset(width * 0.60f, height * 0.35f))
      up(0)
      up(1)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_drawer_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("drawer_close_button").performClick()
    composeTestRule.waitForIdle()

    // 3. Widgets customization via Room Dock -> More Tools overflow sheet
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_more_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_tools_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_widgets_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("widgets_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("customize_widget_w1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("widgets_list").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("widget_style_TERRACOTTA").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(WidgetFrameStyle.TERRACOTTA, updatedWidget?.frameStyle)
    composeTestRule.onNodeWithTag("widgets_close_button").performClick()
    composeTestRule.waitForIdle()

    // 4. Wall Art editor via Room Dock -> More Tools overflow sheet
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_more_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_art_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("poster_editor_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poster_title_input").performTextReplacement("WELCOME 2026")
    composeTestRule.onNodeWithTag("poster_save_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("WELCOME 2026", savedPoster?.title)
  }

  @Test
  fun `split look surface, 4-way bottom motion zone, swipe-up room teleporter, and eye level controls work`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_nav_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val router = AppRouterAndStorage(context, prefs)
    assertEquals(AppRouterAndStorage.DEFAULT_EYE_HEIGHT, router.getEyeHeight(), 0.01f)
    assertEquals(true, router.isAutoLevelPitchEnabled())
    router.setEyeHeight(2.30f)
    router.setAutoLevelPitchEnabled(false)
    val routerReloaded = AppRouterAndStorage(context, prefs)
    assertEquals(2.30f, routerReloaded.getEyeHeight(), 0.01f)
    assertEquals(false, routerReloaded.isAutoLevelPitchEnabled())

    val world = AtelierWorldConfig.parse()
    var signedYawSum = 0f
    var signedPitchSum = 0f
    val recordedMoves = mutableListOf<Pair<Float, Float>>()
    var lastTraveled: Pair<String, Boolean>? = null

    var uiState by mutableStateOf(
      AtriumUiState(
        currentZone = world.zones.first(),
        activeStations = world.stations,
        playerX = world.spawnX,
        playerZ = world.spawnZ,
        playerYawDeg = world.spawnYawDeg,
      )
    )

    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = uiState,
          world = world,
          onMoveInput = { strafe, forward -> recordedMoves.add(strafe to forward) },
          onLookDelta = { dyaw, dpitch ->
            signedYawSum += dyaw
            signedPitchSum += dpitch
          },
          onSurfaceTap = { _, _ -> },
          onQuickCamera = {},
          onResetSpawn = {},
          onOpenRoomDock = { uiState = uiState.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { uiState = uiState.copy(isRoomDockOpen = false, isEyeLevelPanelOpen = false) },
          onOpenMoreTools = { uiState = uiState.copy(isRoomDockOpen = false, isMoreToolsOpen = true) },
          onCloseMoreTools = { uiState = uiState.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false) },
          onOpenDrawer = { uiState = uiState.copy(isDrawerOpen = true) },
          onCloseDrawer = { uiState = uiState.copy(isDrawerOpen = false) },
          onSearchChange = {},
          onLaunchApp = {},
          onStartBindAppToStation = {},
          onConfirmBindAppToStation = { _, _ -> },
          onDismissBindSheet = {},
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onTogglePinApp = {},
          onTravelToZone = { zone, instant ->
            lastTraveled = zone.id to instant
            uiState = uiState.copy(currentZone = zone)
          },
          onToggleEyeLevelPanel = {
            uiState = uiState.copy(isEyeLevelPanelOpen = !uiState.isEyeLevelPanelOpen)
          },
          onEyeHeightChange = { h ->
            uiState = uiState.copy(eyeHeight = h)
          },
          onToggleAutoLevelPitch = {
            uiState = uiState.copy(autoLevelPitch = !uiState.autoLevelPitch)
          },
          isPinned = { false },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("navigation_touch_surface").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bottom_motion_zone").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bottom_dock_handle").assertIsDisplayed()

    // 1. Drag-world check on upper look zone
    composeTestRule.onNodeWithTag("navigation_touch_surface").performTouchInput {
      val start = androidx.compose.ui.geometry.Offset(width * 0.22f, height * 0.45f)
      val end = androidx.compose.ui.geometry.Offset(width * 0.42f, height * 0.72f)
      down(start)
      moveTo(end)
      up()
    }
    composeTestRule.waitForIdle()
    assertTrue("Drag-world swipe right should yield negative yaw", signedYawSum < 0f)
    assertTrue("Drag-world swipe down should yield positive pitch", signedPitchSum > 0f)

    // 2. Lower motion zone produces strictly 4-way cardinal inputs (one axis always 0) and zeros on release
    recordedMoves.clear()
    composeTestRule.onNodeWithTag("bottom_motion_zone").performTouchInput {
      val start = androidx.compose.ui.geometry.Offset(width * 0.16f, height * 0.55f)
      val end = androidx.compose.ui.geometry.Offset(width * 0.18f, height * 0.10f)
      down(start)
      moveTo(end)
      up()
    }
    composeTestRule.waitForIdle()
    assertTrue("Bottom motion drag must emit cardinal forward input", recordedMoves.any { (s, f) -> s == 0f && f > 0.3f })
    assertTrue("Every emitted move must be strictly cardinal (no diagonals)", recordedMoves.all { (s, f) -> s == 0f || f == 0f })
    assertEquals(0f to 0f, recordedMoves.last())

    recordedMoves.clear()
    composeTestRule.onNodeWithTag("bottom_motion_zone").performTouchInput {
      val start = androidx.compose.ui.geometry.Offset(width * 0.78f, height * 0.45f)
      val end = androidx.compose.ui.geometry.Offset(width * 0.94f, height * 0.47f)
      down(start)
      moveTo(end)
      up()
    }
    composeTestRule.waitForIdle()
    assertTrue("Bottom motion drag must emit cardinal right input", recordedMoves.any { (s, f) -> s > 0.3f && f == 0f })
    assertTrue("Every emitted move must be strictly cardinal (no diagonals)", recordedMoves.all { (s, f) -> s == 0f || f == 0f })
    assertEquals(0f to 0f, recordedMoves.last())

    // 3. Swipe up bottom curve handle -> Room Teleport Dock -> More Tools (Eye Level) -> Horizontal Room Teleport
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("room_teleport_dock").assertIsDisplayed()
    composeTestRule.onNodeWithTag("room_teleport_list").assertIsDisplayed()

    // Eye Level controls inside More Tools overflow sheet
    composeTestRule.onNodeWithTag("dock_more_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_tools_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_eye_level_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("eye_level_panel").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("eye_preset_high").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(2.30f, uiState.eyeHeight, 0.01f)
    composeTestRule.onNodeWithTag("auto_level_toggle").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(false, uiState.autoLevelPitch)
    composeTestRule.onNodeWithTag("eye_level_close_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_tools_close_button").performClick()
    composeTestRule.waitForIdle()

    // Reopen dock, scroll horizontal room strip to Arena and tap -> instant panoramic teleport & dock closes
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("room_teleport_list")
      .performScrollToNode(hasTestTag("teleport_room_arena"))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("teleport_room_arena").performClick()
    composeTestRule.waitForIdle()
    assertEquals("arena" to true, lastTraveled)
    composeTestRule.onNodeWithTag("room_teleport_dock").assertDoesNotExist()
  }

  @Test
  fun `room customization store persists room themes, sky mood, and capped vistas`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_room_custom_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val store = RoomCustomizationStore(context, prefs)
    store.saveRoomCustomization(
      RoomCustomization(
        zoneId = "aicore",
        customName = "Prompt Lab",
        palette = RoomPalettePreset.MIDNIGHT_NEON,
        floorFinish = RoomFloorFinish.STEEL_GRID,
        accentOverride = RoomAccentColor.VIOLET,
        quietMute = true,
      )
    )
    store.setSkyMoodPreset(SkyMoodPreset.DUSK)

    for (i in 1..10) {
      store.addVista(
        CameraVista(
          id = "v$i",
          name = "Vista $i",
          zoneId = "bridge",
          x = 0.2f * i,
          z = 1.5f,
          yawDeg = 15f * i,
          pitchDeg = -5f,
        )
      )
    }

    val reloaded = RoomCustomizationStore(context, prefs)
    val custom = reloaded.getRoomCustomizations()["aicore"]
    assertEquals("Prompt Lab", custom?.customName)
    assertEquals(RoomPalettePreset.MIDNIGHT_NEON, custom?.palette)
    assertEquals(RoomFloorFinish.STEEL_GRID, custom?.floorFinish)
    assertEquals(RoomAccentColor.VIOLET, custom?.accentOverride)
    assertEquals(true, custom?.quietMute)
    assertEquals(SkyMoodPreset.DUSK, reloaded.getSkyMoodPreset())

    val vistas = reloaded.getSavedVistas()
    assertEquals(8, vistas.size)
    assertEquals("v10", vistas.first().id)

    val afterDelete = reloaded.deleteVista("v10")
    assertEquals(7, afterDelete.size)

    reloaded.resetRoomCustomization("aicore")
    assertEquals(false, reloaded.getRoomCustomizations().containsKey("aicore"))
  }

  @Test
  fun `room customizer, vistas, drawer 3D desk jumps, and diegetic target carousel work`() {
    val world = AtelierWorldConfig.parse()
    val notesApp = LaunchableApp(
      "com.example.notes",
      "com.example.notes",
      "Main",
      "Field Notes",
      AppCategoryBucket.PRODUCTIVITY,
      false,
      null,
      null,
      null,
    )
    val foundryStation = world.stations.first { it.id == "foundry_termux" }
    val bridgeCamera = world.stations.first { it.id == "bridge_camera" }

    var inspectedStationId: String? = null
    var cycledStep: Int? = null
    var visitedStationId: String? = null
    var jumpedVistaId: String? = null
    var resetRoomId: String? = null

    var uiState by mutableStateOf(
      AtriumUiState(
        currentZone = world.zones.first(),
        targetedStation = bridgeCamera,
        targetedStationResolvedName = "System Camera",
        activeStations = world.stations,
        installedApps = listOf(notesApp),
        appToStationMap = mapOf(notesApp.key to foundryStation),
        playerX = 0.3f,
        playerZ = 2.1f,
        playerYawDeg = 42f,
      )
    )

    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = uiState,
          world = world,
          onMoveInput = { _, _ -> },
          onLookDelta = { _, _ -> },
          onSurfaceTap = { _, _ -> },
          onInspectStation = { st -> inspectedStationId = st.id },
          onCycleRoomStation = { step -> cycledStep = step },
          onVisitStation = { st ->
            visitedStationId = st.id
            uiState = uiState.copy(isDrawerOpen = false)
          },
          onQuickCamera = {},
          onResetSpawn = {},
          onOpenRoomDock = { uiState = uiState.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { uiState = uiState.copy(isRoomDockOpen = false, isEyeLevelPanelOpen = false) },
          onOpenMoreTools = { uiState = uiState.copy(isRoomDockOpen = false, isMoreToolsOpen = true) },
          onCloseMoreTools = { uiState = uiState.copy(isMoreToolsOpen = false, isEyeLevelPanelOpen = false) },
          onOpenDrawer = { uiState = uiState.copy(isDrawerOpen = true) },
          onCloseDrawer = { uiState = uiState.copy(isDrawerOpen = false, searchQuery = "") },
          onSearchChange = { q -> uiState = uiState.copy(searchQuery = q) },
          onLaunchApp = {},
          onStartBindAppToStation = {},
          onConfirmBindAppToStation = { _, _ -> },
          onDismissBindSheet = {},
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onTogglePinApp = {},
          onSelectVista = { v ->
            jumpedVistaId = v.id
            uiState = uiState.copy(isRoomDockOpen = false)
          },
          onSaveVista = {
            val v = CameraVista(
              id = "vista_test_1",
              name = "Bridge #1",
              zoneId = "bridge",
              x = uiState.playerX,
              z = uiState.playerZ,
              yawDeg = uiState.playerYawDeg,
              pitchDeg = uiState.playerPitchDeg,
            )
            uiState = uiState.copy(savedVistas = listOf(v) + uiState.savedVistas)
          },
          onDeleteVista = { v ->
            uiState = uiState.copy(savedVistas = uiState.savedVistas.filterNot { it.id == v.id })
          },
          onOpenRoomCustomizer = { zid ->
            uiState = uiState.copy(isRoomCustomizerOpen = true, customizingZoneId = zid ?: "bridge")
          },
          onCloseRoomCustomizer = { uiState = uiState.copy(isRoomCustomizerOpen = false) },
          onSaveRoomCustomization = { custom ->
            uiState = uiState.copy(
              worldCustomizations = uiState.worldCustomizations + (custom.zoneId to custom),
            )
          },
          onResetRoomCustomization = { zid ->
            resetRoomId = zid
            uiState = uiState.copy(worldCustomizations = uiState.worldCustomizations - zid)
          },
          onSelectSkyMood = { mood -> uiState = uiState.copy(skyMoodPreset = mood) },
          onCycleSkyMood = { uiState = uiState.copy(skyMoodPreset = SkyMoodPreset.DUSK) },
          isPinned = { false },
        )
      }
    }

    composeTestRule.waitForIdle()

    // 1. Diegetic target label is bottom-docked (clearing center sightline), taps inspect, swipes step carousel
    val rootCenterY = composeTestRule.onRoot().getBoundsInRoot().let { (it.top + it.bottom) / 2f }
    val telemetryBounds = composeTestRule.onNodeWithTag("diegetic_target_label").assertIsDisplayed().getBoundsInRoot()
    assertTrue("Target telemetry strip must be docked in the lower viewport away from center reticle", telemetryBounds.top > rootCenterY)
    composeTestRule.onNodeWithTag("diegetic_target_label").performClick()
    composeTestRule.waitForIdle()
    assertEquals("bridge_camera", inspectedStationId)

    composeTestRule.onNodeWithTag("diegetic_target_label").performTouchInput { swipeRight() }
    composeTestRule.waitForIdle()
    assertEquals(1, cycledStep)

    composeTestRule.onNodeWithTag("diegetic_target_label").performTouchInput { swipeLeft() }
    composeTestRule.waitForIdle()
    assertEquals(-1, cycledStep)

    // 2. Open dock -> More Tools -> save a vista -> returns to dock and jump to it
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_more_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_save_vista_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("teleport_vista_vista_test_1").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("vista_test_1", jumpedVistaId)
    composeTestRule.onNodeWithTag("room_teleport_dock").assertDoesNotExist()

    // 3. Reopen dock -> More Tools -> Room Customizer -> customize room & sky mood -> reset -> close
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_more_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_customize_room_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("room_customizer_sheet").assertIsDisplayed()

    composeTestRule.onNodeWithTag("room_custom_tab_aicore").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("room_name_input").performTextReplacement("Neural Sanctum")
    composeTestRule.onNodeWithTag("room_palette_WARM_OAK").performClick()
    composeTestRule.onNodeWithTag("room_floor_OAK").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("room_accent_AMBER").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("sky_mood_NOCTURNE").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    val savedAiCustom = uiState.worldCustomizations["aicore"]
    assertEquals("Neural Sanctum", savedAiCustom?.customName)
    assertEquals(RoomPalettePreset.WARM_OAK, savedAiCustom?.palette)
    assertEquals(RoomFloorFinish.OAK, savedAiCustom?.floorFinish)
    assertEquals(RoomAccentColor.AMBER, savedAiCustom?.accentOverride)
    assertEquals(SkyMoodPreset.NOCTURNE, uiState.skyMoodPreset)

    composeTestRule.onNodeWithTag("reset_room_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("aicore", resetRoomId)
    composeTestRule.onNodeWithTag("room_customizer_close_button").performClick()
    composeTestRule.waitForIdle()

    // 4. Open App Drawer -> search "Notes" -> jump directly to 3D desk match
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_apps_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_search_input").performTextInput("Notes")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_desk_jumps_row").assertIsDisplayed()
    composeTestRule.onNodeWithTag("visit_station_foundry_termux").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("foundry_termux", visitedStationId)
    composeTestRule.onNodeWithTag("app_drawer_sheet").assertDoesNotExist()
  }

  @Test
  fun `home view mode and camera pose persist and HUD pill switches between 3D and Easy Mode seamlessly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_view_mode_pose_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val router = AppRouterAndStorage(context, prefs)
    assertEquals(HomeViewMode.SPATIAL_3D, router.getHomeViewMode())
    assertEquals(null, router.getLastCameraPose())

    router.setHomeViewMode(HomeViewMode.EASY_HOME)
    router.saveLastCameraPose(-6.4f, 0.35f, -92f, -3.5f)
    val reloaded = AppRouterAndStorage(context, prefs)
    assertEquals(HomeViewMode.EASY_HOME, reloaded.getHomeViewMode())
    val restoredPose = reloaded.getLastCameraPose()
    assertEquals(-6.4f, restoredPose!!.x, 0.001f)
    assertEquals(0.35f, restoredPose.z, 0.001f)
    assertEquals(-92f, restoredPose.yawDeg, 0.001f)

    val world = AtelierWorldConfig.parse()
    val notesApp = LaunchableApp(
      "com.example.notes",
      "com.example.notes",
      "Main",
      "Field Notes",
      AppCategoryBucket.PRODUCTIVITY,
      false,
      null,
      null,
      null,
    )
    val termuxStation = world.stations.first { it.id == "foundry_termux" }
    var launchedPkg: String? = null
    var visitedStationId: String? = null

    var uiState by mutableStateOf(
      AtriumUiState(
        currentZone = world.zones.first(),
        activeStations = world.stations,
        installedApps = listOf(notesApp),
        frequentApps = listOf(notesApp),
        appToStationMap = mapOf(notesApp.key to termuxStation),
        viewMode = HomeViewMode.SPATIAL_3D,
        telemetry = TelemetrySnapshot("9:41 AM", "MON • DEC 14", 82, false, "NOMINAL", 45, "64 GB FREE", 9.6f),
        powerSaveActive = true,
        activeAlertPackages = setOf("com.example.notes"),
      )
    )

    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = uiState,
          world = world,
          onMoveInput = { _, _ -> },
          onLookDelta = { _, _ -> },
          onSurfaceTap = { _, _ -> },
          onVisitStation = { st -> visitedStationId = st.id },
          onQuickCamera = {},
          onResetSpawn = {},
          onOpenRoomDock = { uiState = uiState.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { uiState = uiState.copy(isRoomDockOpen = false) },
          onOpenGlyphLauncher = { uiState = uiState.copy(isGlyphLauncherOpen = true) },
          onCloseGlyphLauncher = { uiState = uiState.copy(isGlyphLauncherOpen = false) },
          onOpenDrawer = { uiState = uiState.copy(isDrawerOpen = true) },
          onCloseDrawer = { uiState = uiState.copy(isDrawerOpen = false) },
          onSearchChange = { q -> uiState = uiState.copy(searchQuery = q) },
          onLaunchApp = { app -> launchedPkg = app.packageName },
          onStartBindAppToStation = {},
          onConfirmBindAppToStation = { _, _ -> },
          onDismissBindSheet = {},
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onTogglePinApp = {},
          onToggleViewMode = {
            uiState = uiState.copy(
              viewMode = if (uiState.viewMode == HomeViewMode.SPATIAL_3D) {
                HomeViewMode.EASY_HOME
              } else {
                HomeViewMode.SPATIAL_3D
              },
              isRoomDockOpen = false,
            )
          },
          isPinned = { false },
        )
      }
    }

    composeTestRule.waitForIdle()
    // 1. Toggle Easy Mode from the swipe-up room dock
    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_easy_mode_toggle").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // 2. Easy Mode smoked overlay displays telemetry, alerts, search, and room shelves
    composeTestRule.onNodeWithTag("easy_mode_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("easy_glyph_launcher_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("glyph_launcher_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Close glyph launcher").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_mode_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("easy_alert_com.example.notes").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("com.example.notes", launchedPkg)

    // 3. Searching & clicking jump-to-desk jumps cleanly back into 3D mode at that station
    composeTestRule.onNodeWithTag("easy_search_input").performTextInput("Field")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_jump_foundry_termux")
      .assertIsDisplayed()
      .also {
        val bounds = it.getBoundsInRoot()
        assertTrue("Jump target width must be at least 48dp", (bounds.right - bounds.left).value >= 48f)
        assertTrue("Jump target height must be at least 48dp", (bounds.bottom - bounds.top).value >= 48f)
      }
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals("foundry_termux", visitedStationId)
    assertEquals(HomeViewMode.SPATIAL_3D, uiState.viewMode)
    composeTestRule.onNodeWithTag("easy_mode_dashboard").assertDoesNotExist()

    // 4. Persistent top-right HUD pill switches right back to Easy Mode and back to 3D View
    composeTestRule.onNodeWithTag("hud_mode_toggle_pill").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_mode_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hud_mode_toggle_pill").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_mode_dashboard").assertDoesNotExist()
  }
  @Test
  fun spatialSearchFindsRoomsAndDesksInDrawerAndEasyHome() {
    val world = AtelierWorldConfig.parse()
    var state by mutableStateOf(
      AtriumUiState(currentZone = world.zones.first(), activeStations = world.stations)
    )
    var visitedRoom: String? = null
    var visitedDesk: String? = null
    composeTestRule.setContent {
      AtriumTheme {
        AtriumOverlay(
          state = state,
          world = world,
          onMoveInput = { _, _ -> },
          onLookDelta = { _, _ -> },
          onSurfaceTap = { _, _ -> },
          onVisitStation = { visitedDesk = it.id },
          onQuickCamera = {},
          onResetSpawn = {},
          onOpenRoomDock = { state = state.copy(isRoomDockOpen = true) },
          onCloseRoomDock = { state = state.copy(isRoomDockOpen = false) },
          onOpenDrawer = { state = state.copy(isDrawerOpen = true) },
          onCloseDrawer = { state = state.copy(isDrawerOpen = false, searchQuery = "") },
          onSearchChange = { state = state.copy(searchQuery = it) },
          onLaunchApp = {},
          onStartBindAppToStation = {},
          onConfirmBindAppToStation = { _, _ -> },
          onDismissBindSheet = {},
          onPickAppForStation = { _, _ -> },
          onDismissStationPicker = {},
          onTogglePinApp = {},
          onWalkToZone = { visitedRoom = it.id },
          onToggleViewMode = {
            state = state.copy(
              viewMode = if (state.viewMode == HomeViewMode.SPATIAL_3D) HomeViewMode.EASY_HOME else HomeViewMode.SPATIAL_3D,
              searchQuery = "",
              isRoomDockOpen = false,
            )
          },
          isPinned = { false },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_apps_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_search_input").performTextInput("Smart AI Observatory")
    composeTestRule.waitForIdle()
    val roomResult = composeTestRule.onNodeWithTag("drawer_room_match_aicore")
    roomResult.assertIsDisplayed()
    val roomBounds = roomResult.getBoundsInRoot()
    assertTrue("Room search target must be at least 48dp wide", (roomBounds.right - roomBounds.left).value >= 48f)
    assertTrue("Room search target must be at least 48dp tall", (roomBounds.bottom - roomBounds.top).value >= 48f)
    roomResult.performClick()
    composeTestRule.waitForIdle()
    assertEquals("aicore", visitedRoom)
    composeTestRule.onNodeWithTag("app_drawer_sheet").assertDoesNotExist()

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_apps_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_search_input").performTextInput("bridge camera")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_desk_match_bridge_camera").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("bridge_camera", visitedDesk)

    composeTestRule.onNodeWithTag("bottom_dock_handle").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dock_easy_mode_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_search_input").performTextInput("Smart AI Observatory")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_search_room_aicore").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("aicore", visitedRoom)
    assertEquals(HomeViewMode.SPATIAL_3D, state.viewMode)

    composeTestRule.onNodeWithTag("hud_mode_toggle_pill").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_search_input").performTextInput("bridge camera")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("easy_search_desk_bridge_camera").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("bridge_camera", visitedDesk)
    assertEquals(HomeViewMode.SPATIAL_3D, state.viewMode)
  }

  @Test
  fun `lamp preset cycles and persists as an Atrium visual preference`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_lamp_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val router = AppRouterAndStorage(context, prefs)
    assertEquals(LampPreset.BALANCED, router.getLampPreset())
    assertEquals(LampPreset.DAYLIGHT, router.cycleLampPreset())
    assertEquals(LampPreset.DAYLIGHT, AppRouterAndStorage(context, prefs).getLampPreset())
    assertEquals(LampPreset.NIGHT_DIM, router.cycleLampPreset())
    assertEquals(LampPreset.BALANCED, router.cycleLampPreset())
  }

}
