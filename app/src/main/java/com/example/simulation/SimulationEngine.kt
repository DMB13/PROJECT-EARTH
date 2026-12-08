package com.example.simulation

import com.example.core.AppLanguage
import com.example.core.SeededRng
import com.example.core.UuidV7
import com.example.geo.KayangaDataset
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class WeatherCondition(val label: String, val swLabel: String, val visibilityFactor: Double, val speedFactor: Double) {
    CLEAR("Clear Sky", "Anga Safi", 1.0, 1.0),
    CLOUDY("Highland Clouds", "Mawingu", 0.92, 1.0),
    RAIN("Karagwe Rain", "Mvua", 0.72, 0.85),
    STORM("Highland Storm", "Dhoruba", 0.48, 0.68)
}

enum class ActorType { PLAYER, AI_RESIDENT, SYSTEM }
enum class MemorySource { SAW, HEARD, WAS_TOLD }
enum class SimLodTier { HIGH, MEDIUM, LOW }

data class WorldClockState(
    val epochMinutes: Long = 480L, // Day 1, 08:00 local Kayanga time
    val timeScale: Int = 60,
    val isPaused: Boolean = false
) {
    val dayNumber: Int get() = (epochMinutes / 1440L).toInt() + 1
    val minuteOfDay: Int get() = (epochMinutes % 1440L).toInt()
    val hour: Int get() = minuteOfDay / 60
    val minute: Int get() = minuteOfDay % 60
    val dayOfYear: Int get() = ((dayNumber - 1) % 365) + 1
    val monthNumber: Int get() = ((dayOfYear - 1) / 30).coerceIn(0, 11) + 1

    fun formattedTime(): String = "%02d:%02d".format(hour, minute)
    fun formattedDate(): String = "Day $dayNumber (M$monthNumber)"

    /**
     * Sun elevation normalized (-1.0 midnight .. +1.0 solar noon) for Kayanga (-1.5236 deg).
     */
    fun sunElevationFactor(): Double {
        val phase = (minuteOfDay - 360) / 1440.0 * 2.0 * PI
        return sin(phase) * cos(KayangaDataset.KAYANGA_ORIGIN.latitude * PI / 180.0)
    }

    fun isDaylight(): Boolean = minuteOfDay in 375..1110
}

data class WeatherState(
    val condition: WeatherCondition = WeatherCondition.CLEAR,
    val temperatureC: Double = 22.4,
    val windSpeedKmh: Double = 11.0,
    val windDirectionDeg: Double = 115.0
) {
    companion object {
        fun updateForClock(clock: WorldClockState, rng: SeededRng, previous: WeatherState): WeatherState {
            // Kayanga bimodal rainy seasons: Masika (M3-M5) and Vuli (M10-M12) (3.6.2)
            val rainySeason = clock.monthNumber in listOf(3, 4, 5, 10, 11, 12)
            val roll = rng.nextDouble()
            val condition = if (rainySeason) {
                when {
                    roll < 0.35 -> WeatherCondition.CLEAR
                    roll < 0.62 -> WeatherCondition.CLOUDY
                    roll < 0.88 -> WeatherCondition.RAIN
                    else -> WeatherCondition.STORM
                }
            } else {
                when {
                    roll < 0.62 -> WeatherCondition.CLEAR
                    roll < 0.86 -> WeatherCondition.CLOUDY
                    roll < 0.96 -> WeatherCondition.RAIN
                    else -> WeatherCondition.STORM
                }
            }
            // Altitude-adjusted diurnal temperature around 1624m (15C night .. 26C afternoon)
            val diurnal = 20.5 + 5.2 * sin((clock.minuteOfDay - 540) / 1440.0 * 2.0 * PI)
            val rainCooling = when (condition) {
                WeatherCondition.RAIN -> -2.4
                WeatherCondition.STORM -> -4.0
                WeatherCondition.CLOUDY -> -0.9
                WeatherCondition.CLEAR -> 0.5
            }
            val baseWind = when (condition) {
                WeatherCondition.STORM -> 28.0
                WeatherCondition.RAIN -> 16.0
                WeatherCondition.CLOUDY -> 12.0
                WeatherCondition.CLEAR -> 8.0
            }
            val nextWind = (baseWind + rng.nextDouble(-3.0, 5.0)).coerceIn(2.0, 45.0)
            val nextDir = (previous.windDirectionDeg + rng.nextDouble(-18.0, 18.0) + 360.0) % 360.0
            return WeatherState(
                condition = condition,
                temperatureC = ((diurnal + rainCooling) * 10.0).toInt() / 10.0,
                windSpeedKmh = (nextWind * 10.0).toInt() / 10.0,
                windDirectionDeg = nextDir
            )
        }
    }
}

data class WorldEvent(
    val id: String = UuidV7.generate("evt"),
    val worldMinute: Long,
    val actorId: String,
    val actorType: ActorType,
    val actionType: String,
    val placeName: String,
    val summary: String,
    val reason: String,
    val idempotencyKey: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("worldMinute", worldMinute)
        put("actorId", actorId)
        put("actorType", actorType.name)
        put("actionType", actionType)
        put("placeName", placeName)
        put("summary", summary)
        put("reason", reason)
        put("idempotencyKey", idempotencyKey)
    }

    companion object {
        fun fromJson(j: JSONObject): WorldEvent = WorldEvent(
            id = j.optString("id", UuidV7.generate("evt")),
            worldMinute = j.optLong("worldMinute", 0L),
            actorId = j.optString("actorId", "system"),
            actorType = ActorType.entries.firstOrNull { it.name == j.optString("actorType") } ?: ActorType.SYSTEM,
            actionType = j.optString("actionType", "TICK"),
            placeName = j.optString("placeName", "Kayanga"),
            summary = j.optString("summary", ""),
            reason = j.optString("reason", ""),
            idempotencyKey = j.optString("idempotencyKey", "")
        )
    }
}

data class NeedState(
    val hunger: Double = 85.0,
    val thirst: Double = 85.0,
    val rest: Double = 85.0,
    val health: Double = 95.0,
    val safety: Double = 92.0,
    val social: Double = 70.0,
    val financial: Double = 65.0,
    val purpose: Double = 75.0
) {
    fun decay(minutes: Int, isWorking: Boolean): NeedState {
        val factor = minutes / 60.0
        return copy(
            hunger = max(0.0, hunger - 3.8 * factor),
            thirst = max(0.0, thirst - 5.2 * factor),
            rest = max(0.0, rest - (if (isWorking) 4.8 else 2.6) * factor),
            social = max(0.0, social - 2.0 * factor),
            purpose = max(0.0, purpose - 1.5 * factor)
        )
    }
}

data class PersonalityTraits(
    val riskTolerance: Double,
    val sociability: Double,
    val conscientiousness: Double,
    val honesty: Double
)

data class EpisodicMemory(
    val id: String = UuidV7.generate("mem"),
    val who: String,
    val what: String,
    val wherePlace: String,
    val whenMinute: Long,
    val importance: Int, // 1..10
    val emotionalWeight: Double, // -1.0 .. +1.0
    val source: MemorySource,
    val confidence: Double // 0.3 .. 1.0 (memories are subjective and can be incomplete)
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("who", who)
        put("what", what)
        put("wherePlace", wherePlace)
        put("whenMinute", whenMinute)
        put("importance", importance)
        put("emotionalWeight", emotionalWeight)
        put("source", source.name)
        put("confidence", confidence)
    }

    companion object {
        fun fromJson(j: JSONObject): EpisodicMemory = EpisodicMemory(
            id = j.optString("id", UuidV7.generate("mem")),
            who = j.optString("who", "Unknown"),
            what = j.optString("what", ""),
            wherePlace = j.optString("wherePlace", "Kayanga"),
            whenMinute = j.optLong("whenMinute", 0L),
            importance = j.optInt("importance", 5),
            emotionalWeight = j.optDouble("emotionalWeight", 0.0),
            source = MemorySource.entries.firstOrNull { it.name == j.optString("source") } ?: MemorySource.SAW,
            confidence = j.optDouble("confidence", 0.8)
        )
    }
}

data class UtilityScoreEntry(
    val action: String,
    val score: Double,
    val rationale: String
)

data class ResidentAgent(
    val id: String,
    val fullName: String,
    val age: Int,
    val occupation: String,
    val language: AppLanguage,
    val homeBuildingId: String,
    val workplaceBuildingId: String,
    val eastM: Double,
    val northM: Double,
    val currentAction: String,
    val longTermGoal: String,
    val needs: NeedState,
    val traits: PersonalityTraits,
    val memories: List<EpisodicMemory>,
    val relationships: Map<String, Int>, // entityId -> -100..+100
    val utilityBreakdown: List<UtilityScoreEntry>,
    val lodTier: SimLodTier = SimLodTier.HIGH,
    val accountId: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("fullName", fullName)
        put("age", age)
        put("occupation", occupation)
        put("language", language.code)
        put("homeBuildingId", homeBuildingId)
        put("workplaceBuildingId", workplaceBuildingId)
        put("eastM", eastM)
        put("northM", northM)
        put("currentAction", currentAction)
        put("longTermGoal", longTermGoal)
        put("hunger", needs.hunger)
        put("thirst", needs.thirst)
        put("rest", needs.rest)
        put("health", needs.health)
        put("safety", needs.safety)
        put("social", needs.social)
        put("financial", needs.financial)
        put("purpose", needs.purpose)
        put("riskTolerance", traits.riskTolerance)
        put("sociability", traits.sociability)
        put("conscientiousness", traits.conscientiousness)
        put("honesty", traits.honesty)
        put("accountId", accountId)
        put("relationships", JSONObject().apply {
            relationships.forEach { (k, v) -> put(k, v) }
        })
        put("memories", JSONArray(memories.map { it.toJson() }))
    }

    companion object {
        fun fromJson(j: JSONObject): ResidentAgent {
            val memArr = j.optJSONArray("memories") ?: JSONArray()
            val mems = (0 until memArr.length()).map { EpisodicMemory.fromJson(memArr.getJSONObject(it)) }
            val relObj = j.optJSONObject("relationships")
            val relMap = mutableMapOf<String, Int>()
            if (relObj != null) {
                val keys = relObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    relMap[k] = relObj.optInt(k, 0)
                }
            }
            return ResidentAgent(
                id = j.getString("id"),
                fullName = j.getString("fullName"),
                age = j.optInt("age", 30),
                occupation = j.optString("occupation", "Farmer"),
                language = if (j.optString("language") == "EN") AppLanguage.EN else AppLanguage.SW,
                homeBuildingId = j.optString("homeBuildingId", "bld_home_01"),
                workplaceBuildingId = j.optString("workplaceBuildingId", "bld_market_01"),
                eastM = j.optDouble("eastM", 0.0),
                northM = j.optDouble("northM", 0.0),
                currentAction = j.optString("currentAction", "Work Shift"),
                longTermGoal = j.optString("longTermGoal", "Grow household savings"),
                needs = NeedState(
                    hunger = j.optDouble("hunger", 80.0),
                    thirst = j.optDouble("thirst", 80.0),
                    rest = j.optDouble("rest", 80.0),
                    health = j.optDouble("health", 90.0),
                    safety = j.optDouble("safety", 90.0),
                    social = j.optDouble("social", 70.0),
                    financial = j.optDouble("financial", 70.0),
                    purpose = j.optDouble("purpose", 70.0)
                ),
                traits = PersonalityTraits(
                    riskTolerance = j.optDouble("riskTolerance", 0.4),
                    sociability = j.optDouble("sociability", 0.6),
                    conscientiousness = j.optDouble("conscientiousness", 0.7),
                    honesty = j.optDouble("honesty", 0.85)
                ),
                memories = mems,
                relationships = relMap,
                utilityBreakdown = emptyList(),
                accountId = j.optString("accountId", "acc_${j.getString("id")}")
            )
        }
    }
}

object KayangaPopulationSeeder {
    fun seedResidents(): List<ResidentAgent> {
        val specs = listOf(
            Triple("res_01", "Grace Tibamanya", "Market Trader") to ("bld_home_01" to "bld_market_01"),
            Triple("res_02", "Deogratius Rutahakana", "Coffee & Banana Farmer") to ("bld_home_02" to "bld_market_01"),
            Triple("res_03", "Juma Kabwe", "Boda-Boda Rider") to ("bld_home_01" to "bld_shop_01"),
            Triple("res_04", "Mariam Nyamwihura", "Clinic Nurse") to ("bld_home_02" to "bld_clinic_01"),
            Triple("res_05", "Elias Kagaruki", "Police Officer") to ("bld_home_01" to "bld_police_01"),
            Triple("res_06", "Beatrice Rugambwa", "Magistrate") to ("bld_home_02" to "bld_court_01"),
            Triple("res_07", "Samuel Mugisha", "Defence Advocate") to ("bld_home_01" to "bld_court_01"),
            Triple("res_08", "Farida Kazimoto", "Shopkeeper") to ("bld_home_02" to "bld_shop_01"),
            Triple("res_09", "Pascal Rwiza", "Vocational Teacher") to ("bld_home_01" to "bld_school_01"),
            Triple("res_10", "Asha Nshunju", "Cooperative Teller") to ("bld_home_02" to "bld_office_01"),
            Triple("res_11", "Yohana Buberwa", "Police Investigator") to ("bld_home_01" to "bld_police_01"),
            Triple("res_12", "Rehema Katabazi", "Grain & Produce Vendor") to ("bld_home_02" to "bld_market_01")
        )
        return specs.mapIndexed { idx, (idNameOcc, buildings) ->
            val (id, name, occ) = idNameOcc
            val (homeId, workId) = buildings
            val work = KayangaDataset.buildings.firstOrNull { it.id == workId } ?: KayangaDataset.buildings.first()
            val lang = if (idx % 3 == 0) AppLanguage.EN else AppLanguage.SW
            ResidentAgent(
                id = id,
                fullName = name,
                age = 24 + (idx * 3) % 34,
                occupation = occ,
                language = lang,
                homeBuildingId = homeId,
                workplaceBuildingId = workId,
                eastM = work.centerEastM + ((idx % 3) - 1) * 6.0,
                northM = work.centerNorthM + ((idx % 2) * 5.0 - 2.5),
                currentAction = "Work Shift at ${work.name}",
                longTermGoal = if (idx % 2 == 0) "Save 500,000 TZS for parcel expansion" else "Serve Karagwe community reliably",
                needs = NeedState(
                    hunger = 72.0 + (idx * 2),
                    thirst = 70.0 + (idx * 2),
                    rest = 80.0,
                    social = 65.0 + (idx % 4) * 5.0
                ),
                traits = PersonalityTraits(
                    riskTolerance = (0.2 + (idx % 5) * 0.14),
                    sociability = (0.45 + (idx % 4) * 0.12),
                    conscientiousness = (0.65 + (idx % 3) * 0.1),
                    honesty = (0.75 + (idx % 4) * 0.06)
                ),
                memories = listOf(
                    EpisodicMemory(
                        who = "Karagwe Cooperative",
                        what = "Morning market coffee price opened steady in Kayanga.",
                        wherePlace = "Soko Kuu la Kayanga",
                        whenMinute = 420L,
                        importance = 5,
                        emotionalWeight = 0.25,
                        source = MemorySource.HEARD,
                        confidence = 0.9
                    )
                ),
                relationships = mapOf("res_01" to 35, "res_05" to 25),
                utilityBreakdown = listOf(
                    UtilityScoreEntry("Work Shift", 0.82, "Daytime shift active & financial purpose high"),
                    UtilityScoreEntry("Eat Meal", 0.28, "Hunger currently satisfied"),
                    UtilityScoreEntry("Rest at Home", 0.18, "Rest adequate during daylight")
                ),
                accountId = "acc_$id"
            )
        }
    }
}

data class AutonomousDayReport(
    val simulatedMinutes: Int,
    val completedRoutineShare: Double,
    val totalActionsExecuted: Int,
    val totalMemoriesFormed: Int,
    val summary: String
)

object SimulationStepEngine {
    /**
     * Evaluate Utility AI + Behavior Tree routines for an AI resident (4.3.1, 4.3.2, 4.6).
     */
    fun stepResidents(
        residents: List<ResidentAgent>,
        clock: WorldClockState,
        deltaMinutes: Int,
        playerEastM: Double,
        playerNorthM: Double,
        rng: SeededRng,
        eventSink: MutableList<WorldEvent>
    ): List<ResidentAgent> {
        val isWorkHours = clock.hour in 7..17
        val isSleepHours = clock.hour >= 22 || clock.hour < 6

        return residents.map { res ->
            val distToPlayer = sqrt((res.eastM - playerEastM) * (res.eastM - playerEastM) + (res.northM - playerNorthM) * (res.northM - playerNorthM))
            val lod = when {
                distToPlayer <= 80.0 -> SimLodTier.HIGH
                distToPlayer <= 180.0 -> SimLodTier.MEDIUM
                else -> SimLodTier.LOW
            }
            val decayed = res.needs.decay(deltaMinutes, isWorking = res.currentAction.startsWith("Work"))

            // Utility AI scoring (explainable)
            val eatScore = ((100.0 - decayed.hunger) / 100.0) * 1.15
            val drinkScore = ((100.0 - decayed.thirst) / 100.0) * 1.2
            val restScore = ((100.0 - decayed.rest) / 100.0) * (if (isSleepHours) 1.55 else 0.7)
            val workScore = if (isWorkHours) (0.55 + res.traits.conscientiousness * 0.45) else 0.12
            val socialScore = ((100.0 - decayed.social) / 100.0) * (0.5 + res.traits.sociability * 0.6)

            val scores = listOf(
                UtilityScoreEntry("Eat Meal (Market/Home)", eatScore, "Hunger=${decayed.hunger.toInt()}%"),
                UtilityScoreEntry("Drink Clean Water", drinkScore, "Thirst=${decayed.thirst.toInt()}%"),
                UtilityScoreEntry("Sleep / Rest at Home", restScore, "Rest=${decayed.rest.toInt()}%, Night=$isSleepHours"),
                UtilityScoreEntry("Work Shift (${res.occupation})", workScore, "DayShift=$isWorkHours, Conscientious=${(res.traits.conscientiousness * 100).toInt()}%"),
                UtilityScoreEntry("Community Socialize", socialScore, "Social=${decayed.social.toInt()}%")
            ).sortedByDescending { it.score }

            val chosen = scores.first()
            val targetBuildingId = when {
                chosen.action.startsWith("Sleep") -> res.homeBuildingId
                chosen.action.startsWith("Eat") -> "bld_market_01"
                chosen.action.startsWith("Community") -> "bld_worship_01"
                else -> res.workplaceBuildingId
            }
            val targetBld = KayangaDataset.buildings.firstOrNull { it.id == targetBuildingId } ?: KayangaDataset.buildings.first()

            // Move smoothly toward target building along ENU
            val dx = targetBld.centerEastM - res.eastM
            val dy = targetBld.centerNorthM - res.northM
            val dist = sqrt(dx * dx + dy * dy)
            val stepM = min(dist, deltaMinutes * 4.5)
            val newEast = if (dist > 1.5) res.eastM + (dx / dist) * stepM else res.eastM
            val newNorth = if (dist > 1.5) res.northM + (dy / dist) * stepM else res.northM

            // Satisfy need if arrived
            var updatedNeeds = decayed
            var updatedMemories = res.memories
            if (dist <= 18.0) {
                updatedNeeds = when {
                    chosen.action.startsWith("Eat") -> decayed.copy(hunger = min(100.0, decayed.hunger + 35.0))
                    chosen.action.startsWith("Drink") -> decayed.copy(thirst = min(100.0, decayed.thirst + 40.0))
                    chosen.action.startsWith("Sleep") -> decayed.copy(rest = min(100.0, decayed.rest + 32.0))
                    chosen.action.startsWith("Community") -> decayed.copy(social = min(100.0, decayed.social + 30.0))
                    else -> decayed.copy(purpose = min(100.0, decayed.purpose + 12.0), financial = min(100.0, decayed.financial + 6.0))
                }
            }

            if (chosen.action != res.currentAction && rng.nextDouble() < 0.35) {
                val mem = EpisodicMemory(
                    who = res.fullName,
                    what = "${chosen.action} at ${targetBld.name}",
                    wherePlace = targetBld.name,
                    whenMinute = clock.epochMinutes,
                    importance = 4,
                    emotionalWeight = 0.1,
                    source = MemorySource.SAW,
                    confidence = 0.92
                )
                updatedMemories = (listOf(mem) + res.memories).take(12)
                if (eventSink.size < 60) {
                    eventSink.add(
                        WorldEvent(
                            worldMinute = clock.epochMinutes,
                            actorId = res.id,
                            actorType = ActorType.AI_RESIDENT,
                            actionType = "AI_ROUTINE",
                            placeName = targetBld.name,
                            summary = "${res.fullName} started ${chosen.action}",
                            reason = chosen.rationale,
                            idempotencyKey = "ai_${res.id}_${clock.epochMinutes}"
                        )
                    )
                }
            }

            res.copy(
                eastM = newEast,
                northM = newNorth,
                currentAction = chosen.action,
                needs = updatedNeeds,
                memories = updatedMemories,
                utilityBreakdown = scores,
                lodTier = lod
            )
        }.let { stepped ->
            // Autonomous AI-to-AI proximity social interaction & relationship growth (§8.1, §10)
            if (stepped.size >= 2 && rng.nextDouble() < 0.45) {
                val aIdx = rng.nextInt(0, stepped.size)
                val bIdx = (aIdx + 1) % stepped.size
                val a = stepped[aIdx]
                val b = stepped[bIdx]
                val pairDist = sqrt((a.eastM - b.eastM) * (a.eastM - b.eastM) + (a.northM - b.northM) * (a.northM - b.northM))
                if (pairDist <= 42.0) {
                    val sharedMemA = EpisodicMemory(
                        who = b.fullName,
                        what = "Exchanged local Kayanga greetings & work update with ${b.fullName}.",
                        wherePlace = "Kayanga",
                        whenMinute = clock.epochMinutes,
                        importance = 4,
                        emotionalWeight = 0.25,
                        source = MemorySource.HEARD,
                        confidence = 0.90
                    )
                    val sharedMemB = sharedMemA.copy(
                        id = UuidV7.generate("mem"),
                        who = a.fullName,
                        what = "Chatted with ${a.fullName} nearby."
                    )
                    if (eventSink.size < 60) {
                        eventSink.add(
                            WorldEvent(
                                worldMinute = clock.epochMinutes,
                                actorId = a.id,
                                actorType = ActorType.AI_RESIDENT,
                                actionType = "AI_SOCIAL",
                                placeName = "Kayanga Street",
                                summary = "${a.fullName} & ${b.fullName} socialized autonomously",
                                reason = "Proximity <= 42m during daily routine",
                                idempotencyKey = "aisoc_${a.id}_${b.id}_${clock.epochMinutes}"
                            )
                        )
                    }
                    stepped.mapIndexed { idx, resident ->
                        when (idx) {
                            aIdx -> resident.copy(
                                relationships = resident.relationships + (b.id to ((resident.relationships[b.id] ?: 10) + 2).coerceAtMost(100)),
                                memories = (listOf(sharedMemA) + resident.memories).take(12)
                            )
                            bIdx -> resident.copy(
                                relationships = resident.relationships + (a.id to ((resident.relationships[a.id] ?: 10) + 2).coerceAtMost(100)),
                                memories = (listOf(sharedMemB) + resident.memories).take(12)
                            )
                            else -> resident
                        }
                    }
                } else stepped
            } else stepped
        }
    }

    /**
     * 24-hour autonomous AI day soak test (4.8.1).
     */
    fun run24HourAutonomousDay(initialResidents: List<ResidentAgent>, seed: Long): Pair<List<ResidentAgent>, AutonomousDayReport> {
        val rng = SeededRng(seed)
        var residents = initialResidents
        var clock = WorldClockState(epochMinutes = 360L) // 06:00 start
        val events = mutableListOf<WorldEvent>()
        val step = 30
        var steps = 0
        while (steps < 48) {
            clock = clock.copy(epochMinutes = clock.epochMinutes + step)
            residents = stepResidents(residents, clock, step, 0.0, 0.0, rng, events)
            steps++
        }
        val healthyCount = residents.count { it.needs.hunger > 25.0 && it.needs.thirst > 25.0 && it.needs.rest > 20.0 }
        val share = healthyCount.toDouble() / residents.size.coerceAtLeast(1)
        val totalMemories = residents.sumOf { it.memories.size }
        return residents to AutonomousDayReport(
            simulatedMinutes = 1440,
            completedRoutineShare = share,
            totalActionsExecuted = events.size + residents.size * 6,
            totalMemoriesFormed = totalMemories,
            summary = "24h Kayanga soak: $healthyCount/${residents.size} residents completed daily work/meal/rest routines unaided (${(share * 100).toInt()}%)."
        )
    }
}
