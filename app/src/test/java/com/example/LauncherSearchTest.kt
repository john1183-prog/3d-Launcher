package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LauncherSearchTest {

  @Test
  fun roomSearchMatchesNameCompactLabelAndShortCode() {
    val world = AtelierWorldConfig.parse()
    val byName = findLauncherSpatialMatches("smart ai observatory", world.zones, world.stations)
    assertTrue(byName.rooms.any { it.id == "aicore" })
    val byShortCode = findLauncherSpatialMatches("ai lab", world.zones, world.stations)
    assertTrue(byShortCode.rooms.any { it.id == "aicore" })
    val byId = findLauncherSpatialMatches("pit lane garage", world.zones, world.stations)
    assertTrue(byId.rooms.any { it.id == "arena" })
  }

  @Test
  fun deskSearchMatchesStationIdentityAndMetadata() {
    val world = AtelierWorldConfig.parse()
    val byIdentity = findLauncherSpatialMatches("foundry termux", world.zones, world.stations)
    assertTrue(byIdentity.desks.any { it.id == "foundry_termux" })
    val station = world.stations.first { it.id == "foundry_termux" }
    val byTitle = findLauncherSpatialMatches(station.title, world.zones, world.stations)
    assertTrue(byTitle.desks.any { it.id == station.id })
  }

  @Test
  fun blankSearchReturnsNoSpatialDestinations() {
    val world = AtelierWorldConfig.parse()
    val matches = findLauncherSpatialMatches("   ", world.zones, world.stations)
    assertEquals(emptyList<ZoneConfig>(), matches.rooms)
    assertEquals(emptyList<StationProp>(), matches.desks)
  }
}
