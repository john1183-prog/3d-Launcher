package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.example.ui.theme.AtriumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlyphLaunchSheetTest {
  @get:Rule val composeRule = createComposeRule()

  @Test
  fun moreToolsExposesGlyphLauncherAsAnExplicitAction() {
    var opened = false
    composeRule.setContent {
      AtriumTheme {
        MoreToolsOverflowSheet(
          currentZone = null,
          eyeHeight = AtelierWorldConfig.EYE_HEIGHT,
          autoLevelPitch = true,
          isEyeLevelPanelOpen = false,
          skyMoodPreset = SkyMoodPreset.AUTO,
          currentTargetedStation = null,
          onOpenWidgets = {},
          onOpenWallArt = {},
          onOpenRoomCustomizer = {},
          onSaveVista = {},
          onCycleSkyMood = {},
          onToggleEyeLevelPanel = {},
          onEyeHeightChange = {},
          onToggleAutoLevelPitch = {},
          onCycleRoomStation = {},
          onOpenGlyphLauncher = { opened = true },
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dock_glyph_launcher_button").assertIsDisplayed().performClick()
    assertEquals(true, opened)
  }

  @Test
  fun glyphLauncherExposesNamedModalAndDismissControlsToAccessibility() {
    var closed = false
    composeRule.setContent {
      AtriumTheme {
        GlyphLaunchSheet(
          apps = emptyList(),
          loadAppIcon = { null },
          onLaunchApp = {},
          onOpenAppDrawer = {},
          onClose = { closed = true },
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("glyph_launcher_sheet")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Letter glyph app launcher"))
    composeRule.onNodeWithContentDescription("Dismiss letter glyph launcher")
      .assertIsDisplayed()
      .assertHasClickAction()
      .performSemanticsAction(SemanticsActions.OnClick) { action -> action() }
    assertEquals(true, closed)
  }

  @Test
  fun moreToolsGlyphButtonHasAnExplicitAccessibleName() {
    composeRule.setContent {
      AtriumTheme {
        MoreToolsOverflowSheet(
          currentZone = null,
          eyeHeight = AtelierWorldConfig.EYE_HEIGHT,
          autoLevelPitch = true,
          isEyeLevelPanelOpen = false,
          skyMoodPreset = SkyMoodPreset.AUTO,
          currentTargetedStation = null,
          onOpenWidgets = {},
          onOpenWallArt = {},
          onOpenRoomCustomizer = {},
          onSaveVista = {},
          onCycleSkyMood = {},
          onToggleEyeLevelPanel = {},
          onEyeHeightChange = {},
          onToggleAutoLevelPitch = {},
          onCycleRoomStation = {},
          onOpenGlyphLauncher = {},
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithContentDescription("Open letter glyph app launcher")
      .assertIsDisplayed()
      .assertHasClickAction()
  }

  @Test
  fun drawingWLaunchesWhatsAppWhenItIsTheOnlyMatchingApp() {
    val whatsapp = LaunchableApp(
      "com.whatsapp", "com.whatsapp", "Main", "WhatsApp",
      AppCategoryBucket.SOCIAL, false, null, null, null,
    )
    var launched: LaunchableApp? = null
    composeRule.setContent {
      AtriumTheme {
        GlyphLaunchSheet(
          apps = listOf(whatsapp),
          loadAppIcon = { null },
          onLaunchApp = { launched = it },
          onOpenAppDrawer = {},
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("glyph_drawing_pad").performTouchInput {
      down(Offset(25f, 18f))
      moveTo(Offset(92f, 148f))
      moveTo(Offset(160f, 58f))
      moveTo(Offset(228f, 148f))
      moveTo(Offset(300f, 18f))
      up()
    }
    composeRule.waitForIdle()
    assertEquals("com.whatsapp", launched?.packageName)
  }

  @Test
  fun ambiguousLetterShowsChoicesInsteadOfLaunchingTheWrongApp() {
    val whatsapp = LaunchableApp(
      "com.whatsapp", "com.whatsapp", "Main", "WhatsApp",
      AppCategoryBucket.SOCIAL, false, null, null, null,
    )
    val waze = LaunchableApp(
      "com.waze", "com.waze", "Main", "Waze",
      AppCategoryBucket.MAPS, false, null, null, null,
    )
    var launched: LaunchableApp? = null
    composeRule.setContent {
      AtriumTheme {
        GlyphLaunchSheet(
          apps = listOf(whatsapp, waze),
          loadAppIcon = { null },
          onLaunchApp = { launched = it },
          onOpenAppDrawer = {},
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("glyph_drawing_pad").performTouchInput {
      down(Offset(25f, 18f))
      moveTo(Offset(92f, 148f))
      moveTo(Offset(160f, 58f))
      moveTo(Offset(228f, 148f))
      moveTo(Offset(300f, 18f))
      up()
    }
    composeRule.waitForIdle()
    assertEquals(null, launched)
    composeRule.onNodeWithTag("glyph_app_com.whatsapp").assertIsDisplayed().performClick()
    assertEquals("com.whatsapp", launched?.packageName)
  }
}
