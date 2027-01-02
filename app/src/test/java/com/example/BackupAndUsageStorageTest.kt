package com.example

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndUsageStorageTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs(name: String): SharedPreferences =
    context.getSharedPreferences(name, Context.MODE_PRIVATE)

  private fun app(packageName: String, label: String) = LaunchableApp(
    key = packageName,
    packageName = packageName,
    activityName = "$packageName.MainActivity",
    label = label,
    category = AppCategoryBucket.OTHER,
    isWorkProfile = false,
    userHandle = null,
    icon = null,
    rawIconBitmap = null,
  )

  @Test
  fun legacyUsageDataMigratesAndStopsLivingInBackedUpRouterPreferences() {
    val durable = prefs("atrium_atelier_router_prefs")
    val usage = prefs("atrium_usage_prefs")
    durable.edit().clear().putString("launch_counts_json", """{"pkg.one":4,"pkg.two":2}""")
      .putString("arrival_pkgs_json", """["pkg.two"]""").commit()
    usage.edit().clear().commit()

    val router = AppRouterAndStorage(context)
    val one = app("pkg.one", "One")
    val two = app("pkg.two", "Two")

    assertEquals(listOf(one, two), router.computeFrequentApps(listOf(two, one), 2))
    assertEquals(two, router.getArrivalApp(listOf(one, two)))
    assertFalse(durable.contains("launch_counts_json"))
    assertFalse(durable.contains("arrival_pkgs_json"))
    assertEquals("""{"pkg.one":4,"pkg.two":2}""", usage.getString("launch_counts_json", null))
    assertEquals("""["pkg.two"]""", usage.getString("arrival_pkgs_json", null))
  }

  @Test
  fun existingUsageDestinationWinsAndInjectedStoresKeepTheirExplicitSemantics() {
    val durable = prefs("atrium_atelier_router_prefs")
    val usage = prefs("atrium_usage_prefs")
    durable.edit().clear()
      .putString("launch_counts_json", """{"pkg.legacy":99}""")
      .putString("arrival_pkgs_json", """["pkg.legacy"]""").commit()
    usage.edit().clear()
      .putString("launch_counts_json", """{"pkg.current":3}""")
      .putString("arrival_pkgs_json", """["pkg.current"]""").commit()

    val router = AppRouterAndStorage(context)
    val current = app("pkg.current", "Current")
    assertEquals(listOf(current), router.computeFrequentApps(listOf(current), 1))
    assertEquals(current, router.getArrivalApp(listOf(current)))
    assertFalse(durable.contains("launch_counts_json"))
    assertFalse(durable.contains("arrival_pkgs_json"))
    assertEquals("""{"pkg.current":3}""", usage.getString("launch_counts_json", null))
    assertEquals("""["pkg.current"]""", usage.getString("arrival_pkgs_json", null))

    val injected = context.getSharedPreferences("atrium_injected_router_test", Context.MODE_PRIVATE)
    injected.edit().clear().putString("launch_counts_json", """{"pkg.injected":7}""").commit()
    val injectedRouter = AppRouterAndStorage(context, prefs = injected)
    assertEquals(listOf(app("pkg.injected", "Injected")), injectedRouter.computeFrequentApps(
      listOf(app("pkg.injected", "Injected")), 1
    ))
    assertTrue(injected.contains("launch_counts_json"))
  }

  @Test
  fun backupRulesIncludeDurableStateAndExcludeTransientUsagePreferences() {
    val expectedPrefs = setOf(
      "atrium_atelier_router_prefs.xml",
      "atrium_widgets_posters_prefs.xml",
      "atrium_room_customization_prefs.xml",
    )
    val backup = parseIncludes(R.xml.backup_rules)
    val expectedBackup = expectedPrefs.map { "sharedpref:$it" }.toSet() + "file:posters/"
    assertEquals(expectedBackup, backup.toSet())

    val extraction = parseIncludes(R.xml.data_extraction_rules)
    val expectedExtraction = expectedPrefs.flatMap { listOf("sharedpref:$it", "sharedpref:$it") }
      .toSet() + "file:posters/"
    assertEquals(expectedExtraction, extraction.toSet())
    assertEquals(2, extraction.count { it == "file:posters/" })
    for (pref in expectedPrefs) {
      assertEquals(2, extraction.count { it == "sharedpref:$pref" })
    }
  }

  private fun parseIncludes(resourceId: Int): List<String> {
    val parser = context.resources.getXml(resourceId)
    val result = mutableListOf<String>()
    try {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name == "include") {
          val domain = parser.getAttributeValue(null, "domain")
          val path = parser.getAttributeValue(null, "path")
          if (domain != null && path != null) result += "$domain:$path"
        }
        event = parser.next()
      }
    } finally {
      parser.close()
    }
    return result
  }
}
