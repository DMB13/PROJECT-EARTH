package com.example

import com.example.character.CharacterAppearance
import com.example.character.CharacterCatalog
import com.example.character.CharacterProfile
import com.example.character.NeutralCapabilityMetrics
import com.example.core.AppLanguage
import com.example.core.SeededRng
import com.example.geo.AircraftState
import com.example.geo.DetailLevel
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.GlobalPlayTestSpawner
import com.example.geo.KayangaDataset
import com.example.geo.OpenWorldMissionCatalog
import com.example.geo.WebMercator
import com.example.simulation.KayangaPopulationSeeder
import com.example.simulation.SimulationStepEngine
import com.example.simulation.WeatherState
import com.example.simulation.WorldClockState
import com.example.simulation.WorldEvent
import com.example.society.DoubleEntryLedger
import com.example.society.EconomyEngine
import com.example.society.JurisdictionResolver
import com.example.society.LegalEngine
import com.example.society.LegalStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectEarthUnitTests {

    @Test
    fun `geodesy 6 city wgs84 ecef enu round trip within 1 cm`() {
        val origin = KayangaDataset.KAYANGA_ORIGIN
        val testPlaces = KayangaDataset.gazetteerPlaces.filter {
            it.id in listOf("kayanga", "dar_es_salaam", "nairobi", "tokyo", "berlin", "sao_paulo")
        }
        assertEquals(6, testPlaces.size)

        for (place in testPlaces) {
            val ecef = Geodesy.geodeticToEcef(place.coord)
            val backGeo = Geodesy.ecefToGeodetic(ecef)
            val ecefErrorM = Geodesy.haversineMeters(place.coord, backGeo)
            assertTrue("${place.name} ECEF horizontal error too high: $ecefErrorM m", ecefErrorM < 0.01)
            assertTrue(
                "${place.name} ECEF altitude error too high",
                kotlin.math.abs(place.coord.elevationMeters - backGeo.elevationMeters) < 0.01
            )

            // Local floating-origin ENU round-trip
            val enu = Geodesy.geodeticToEnu(place.coord, origin)
            val backFromEnu = Geodesy.enuToGeodetic(enu, origin)
            val enuErrM = Geodesy.haversineMeters(place.coord, backFromEnu)
            assertTrue("${place.name} ENU error too high: $enuErrM m", enuErrM < 0.01)
        }

        // Slippy tile region/chunk check & 6 detail levels
        val region = Geodesy.regionId(origin)
        val chunk = Geodesy.chunkId(origin)
        assertEquals(12, region.zoom)
        assertEquals(15, chunk.zoom)
        assertEquals(DetailLevel.PLANETARY, DetailLevel.fromZoom(0.25f))
        assertEquals(DetailLevel.INTERACTIVE_OBJECT, DetailLevel.fromZoom(14.0f))
    }

    @Test
    fun `character neutral capability invariant holds across all profiles and presets`() {
        val baseline = NeutralCapabilityMetrics()
        for (preset in CharacterCatalog.presets) {
            val metrics = NeutralCapabilityMetrics.computeForCharacter(preset.appearance, preset.profile)
            assertEquals(baseline, metrics)
        }
        val altProfile = CharacterProfile(
            firstName = "Yuki",
            surname = "Sato",
            gender = "Female",
            nationality = "Japanese",
            birthplace = "Sapporo",
            primaryLanguage = AppLanguage.EN,
            occupation = "Engineer"
        )
        val altAppearance = CharacterAppearance(skinToneIndex = 0, heightCm = 152, scars = "Forearm Scar")
        assertEquals(baseline, NeutralCapabilityMetrics.computeForCharacter(altAppearance, altProfile))
        assertEquals("Yuki", CharacterCatalog.sanitizeFictionalName("Yuki"))
        assertEquals("Amani", CharacterCatalog.sanitizeFictionalName("admin"))
    }

    @Test
    fun `kayanga buildings enforce collision and separate visual vs enterable geometry`() {
        val market = KayangaDataset.buildings.first { it.id == "bld_market_01" }
        val silo = KayangaDataset.buildings.first { it.id == "bld_silo_locked" }
        assertTrue(market.isEnterable)
        assertFalse(silo.isEnterable)

        // Walking outside near market wall collides unless inside
        assertNotNull(KayangaDataset.collidesWithAnyBuilding(market.centerEastM, market.centerNorthM, null))
        assertNull(KayangaDataset.collidesWithAnyBuilding(market.centerEastM, market.centerNorthM, market.id))

        // A* routing connects western school to eastern court
        val route = KayangaDataset.findRoute(-80.0, -60.0, 95.0, -45.0)
        assertTrue(route.size >= 2)
    }

    @Test
    fun `double entry ledger survives 1000 day soak without imbalance`() {
        val report = EconomyEngine.run1000DayEconomySoak(seed = 20261124L)
        assertEquals(1000, report.daysSimulated)
        assertTrue(report.transactionsPosted >= 2000)
        assertTrue(report.invariantResult.isBalanced)
        assertEquals(report.invariantResult.totalDebitsTzs, report.invariantResult.totalCreditsTzs)
        assertEquals(DoubleEntryLedger.INITIAL_SYSTEM_MONEY_TZS, report.invariantResult.totalSystemSupplyTzs)

        // Idempotency key deduplication
        val ledger = DoubleEntryLedger()
        ledger.postTransaction("k1", 100L, "Test", DoubleEntryLedger.PLAYER_ACC_ID, DoubleEntryLedger.MARKET_COOP_ID, 5_000L)
        val afterFirst = ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID)
        ledger.postTransaction("k1", 100L, "Test Duplicate", DoubleEntryLedger.PLAYER_ACC_ID, DoubleEntryLedger.MARKET_COOP_ID, 5_000L)
        assertEquals(afterFirst, ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID))
    }

    @Test
    fun `autonomous ai residents complete 24 hour kayanga day routine`() {
        val seeded = KayangaPopulationSeeder.seedResidents()
        assertEquals(12, seeded.size)
        val (updated, report) = SimulationStepEngine.run24HourAutonomousDay(seeded, seed = 20261124L)
        assertEquals(1440, report.simulatedMinutes)
        assertTrue("Expected >= 90% routine completion, got ${report.completedRoutineShare}", report.completedRoutineShare >= 0.9)
        assertTrue(updated.sumOf { it.memories.size } >= seeded.size)
    }

    @Test
    fun `tanzania karagwe legal engine separates 5 stages and blocks low suspicion enforcement`() {
        val ruleset = JurisdictionResolver.resolve(KayangaDataset.KAYANGA_ORIGIN)
        assertEquals("TZ-KAG-KAR", ruleset.code)
        assertEquals("Simulation approximation, not legal advice.", ruleset.disclaimer)

        val ledger = DoubleEntryLedger()
        val e2e = LegalEngine.runEndToEndTheftScenario(ledger, worldMinute = 500L)
        assertEquals(LegalStage.JUDICIAL_DETERMINATION, e2e.stage)
        assertNotNull(e2e.reportedBy)
        assertNotNull(e2e.investigation)
        assertNotNull(e2e.enforcement)
        assertNotNull(e2e.judgment)
        assertTrue(ledger.verifyInvariant().isBalanced)

        // Low-confidence observation in poor lighting cannot advance past investigation (suspicion != guilt)
        var weak = LegalEngine.fileWitnessObservation(
            title = "Uncertain Night Sighting",
            incidentType = "Loitering",
            locationName = "B182 Road",
            suspectId = "res_08",
            suspectName = "Farida Kazimoto",
            suspectIsPlayer = false,
            observerId = "player",
            observerName = "Amani",
            distanceMeters = 75.0,
            lightingFactor = 0.25,
            statement = "Saw a silhouette far away in heavy rain.",
            worldMinute = 1300L
        )
        weak = LegalEngine.advanceToReported(weak, "Amani")
        weak = LegalEngine.advanceToInvestigation(weak)
        assertEquals(LegalStage.SUSPICION_INVESTIGATION, weak.stage)
        assertFalse(weak.investigation!!.reasonableGroundsMet)
        val blocked = LegalEngine.advanceToEnforcement(weak)
        assertEquals(LegalStage.SUSPICION_INVESTIGATION, blocked.stage)
        assertNull(blocked.enforcement)
    }

    @Test
    fun `geodesy fallback coordinates resolve safely outside kayanga`() {
        val tokyo = GeodeticCoord(35.6762, 139.6503, 40.0)
        val fallback = JurisdictionResolver.resolve(tokyo)
        assertEquals("FALLBACK-COMMON-LAW", fallback.code)
    }

    @Test
    fun `web mercator fractional tile projection aligns accurately worldwide`() {
        val points = listOf(
            KayangaDataset.KAYANGA_ORIGIN,
            GeodeticCoord(35.6762, 139.6503, 40.0),
            GeodeticCoord(-23.5505, -46.6333, 760.0),
            GeodeticCoord(52.5200, 13.4050, 34.0)
        )
        for (pt in points) {
            val tx = WebMercator.lonToFractionalTileX(pt.longitude, 17)
            val ty = WebMercator.latToFractionalTileY(pt.latitude, 17)
            val back = WebMercator.fractionalTileToLatLon(tx, ty, 17)
            val errM = Geodesy.haversineMeters(pt, back)
            assertTrue("WebMercator tile round-trip error $errM m too large", errM < 0.05)
        }
        assertTrue(OpenWorldMissionCatalog.defaultKayangaMissions().isNotEmpty())
    }

    @Test
    fun `aircraft flight steps continuously over wgs84 terrain and updates altitude`() {
        val initial = AircraftState(
            isActive = true,
            position = KayangaDataset.KAYANGA_ORIGIN.copy(elevationMeters = 2050.0),
            headingDeg = 90.0,
            airspeedMps = 60.0,
            verticalSpeedMps = 4.0
        )
        val after = initial.stepFlight(seconds = 5.0, windSpeedKmh = 14.0, windDirDeg = 180.0)
        assertTrue(after.position.longitude > initial.position.longitude)
        assertEquals(2070.0, after.position.elevationMeters, 0.5)
        assertTrue(after.flightPath.isNotEmpty())
        val distMoved = Geodesy.haversineMeters(initial.position, after.position)
        assertTrue("Expected aircraft flight movement >= 250m, got $distMoved", distMoved >= 250.0)
        assertTrue(after.distanceKm > 0.25)
    }

    @Test
    fun `global play-test vehicles and NPCs spawn and roam at arbitrary world coordinates`() {
        val tokyo = GeodeticCoord(35.6762, 139.6503, 40.0)
        val vehicles = GlobalPlayTestSpawner.spawnVehiclesAround(tokyo)
        val npcs = GlobalPlayTestSpawner.spawnNpcsAround(tokyo)

        assertEquals(2, vehicles.size)
        assertTrue(vehicles.all { Geodesy.haversineMeters(tokyo, it.resolvedPosition()) < 50.0 })
        assertEquals(6, npcs.size)
        assertTrue(npcs.all { Geodesy.haversineMeters(tokyo, it.position) < 30.0 })

        val moved = GlobalPlayTestSpawner.stepNpcs(npcs, 0.35)
        assertTrue(moved.zip(npcs).all { (next, previous) ->
            Geodesy.haversineMeters(next.position, previous.position) > 0.0
        })
        assertEquals(40.0, KayangaDataset.sampleElevationMeters(tokyo), 0.001)

        val aircraft = AircraftState(
            isActive = true,
            position = tokyo.copy(elevationMeters = 460.0),
            groundElevationMeters = 40.0,
            airspeedMps = 60.0
        ).stepFlight(seconds = 1.0)
        assertEquals(460.0, aircraft.position.elevationMeters, 0.1)
        assertEquals(420.0, aircraft.groundAglMeters(), 0.1)
    }

    @Test
    fun `legal engine completes stage 6 appeal and rehabilitation`() {
        val ledger = DoubleEntryLedger()
        val judged = LegalEngine.runEndToEndTheftScenario(ledger, worldMinute = 500L)
        assertEquals(LegalStage.JUDICIAL_DETERMINATION, judged.stage)
        val rehabbed = LegalEngine.advanceToAppealOrRehab(judged)
        assertEquals(LegalStage.APPEAL_REHABILITATION, rehabbed.stage)
        assertNotNull(rehabbed.appealOutcome)
        assertTrue(ledger.verifyInvariant().isBalanced)
    }

    @Test
    fun `autonomous residents form social ties and weather updates wind`() {
        val seeded = KayangaPopulationSeeder.seedResidents()
        val clock = WorldClockState(epochMinutes = 720L)
        val rng = SeededRng(42L)
        val events = mutableListOf<WorldEvent>()
        var current = seeded
        repeat(8) { idx ->
            current = SimulationStepEngine.stepResidents(
                residents = current,
                clock = clock.copy(epochMinutes = clock.epochMinutes + idx * 10L),
                deltaMinutes = 10,
                playerEastM = 0.0,
                playerNorthM = 0.0,
                rng = rng,
                eventSink = events
            )
        }
        assertTrue(current.any { it.relationships.size > 2 })
        val nextWeather = WeatherState.updateForClock(clock, rng, WeatherState())
        assertTrue(nextWeather.windSpeedKmh in 2.0..45.0)
        assertTrue(nextWeather.windDirectionDeg in 0.0..360.0)
    }

    @Test
    fun `two way market buy and sell preserves double entry conservation`() {
        val ledger = DoubleEntryLedger()
        val initialPlayer = ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID)
        ledger.postTransaction("buy_coffee_1", 500L, "Buy Coffee", DoubleEntryLedger.PLAYER_ACC_ID, DoubleEntryLedger.MARKET_COOP_ID, 6200L)
        ledger.postTransaction("sell_coffee_1", 520L, "Sell Coffee", DoubleEntryLedger.MARKET_COOP_ID, DoubleEntryLedger.PLAYER_ACC_ID, 5500L)
        assertEquals(initialPlayer - 700L, ledger.balanceOf(DoubleEntryLedger.PLAYER_ACC_ID))
        assertTrue(ledger.verifyInvariant().isBalanced)

        val altProfile = CharacterProfile(civilStatus = "Married", experienceSummary = "10 years agricultural logistics")
        assertEquals(NeutralCapabilityMetrics(), NeutralCapabilityMetrics.computeForCharacter(CharacterAppearance(), altProfile))
    }
}
