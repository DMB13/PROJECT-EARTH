package com.example.character

import com.example.core.AppLanguage
import com.example.core.SeededRng
import com.example.core.UuidV7
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.KayangaDataset
import org.json.JSONArray
import org.json.JSONObject

enum class CreatorMode { CUSTOM, PREDEFINED, GUIDED }
enum class LightingPreset(val label: String) { DAYLIGHT("Daylight"), DUSK("Dusk"), STUDIO("Studio") }

data class CharacterAppearance(
    val schemaVersion: Int = 1,
    val faceShape: String = "Oval",
    val eyeStyle: String = "Almond",
    val noseStyle: String = "Balanced",
    val lipStyle: String = "Medium",
    val earStyle: String = "Standard",
    val jawline: String = "Defined",
    val skinToneIndex: Int = 4, // 0..7 full spectrum
    val skinTexture: String = "Smooth",
    val hairStyle: String = "Short Locs",
    val hairLength: String = "Medium",
    val hairColorHex: String = "#1F1A17",
    val facialHair: String = "None",
    val heightCm: Int = 170,
    val build: String = "Athletic",
    val scars: String = "None",
    val clothingStyle: String = "Kitenge",
    val accessory: String = "None"
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("faceShape", faceShape)
        put("eyeStyle", eyeStyle)
        put("noseStyle", noseStyle)
        put("lipStyle", lipStyle)
        put("earStyle", earStyle)
        put("jawline", jawline)
        put("skinToneIndex", skinToneIndex)
        put("skinTexture", skinTexture)
        put("hairStyle", hairStyle)
        put("hairLength", hairLength)
        put("hairColorHex", hairColorHex)
        put("facialHair", facialHair)
        put("heightCm", heightCm)
        put("build", build)
        put("scars", scars)
        put("clothingStyle", clothingStyle)
        put("accessory", accessory)
    }.toString()

    companion object {
        fun fromJsonString(raw: String): CharacterAppearance {
            return try {
                val j = JSONObject(raw)
                CharacterAppearance(
                    schemaVersion = j.optInt("schemaVersion", 1),
                    faceShape = j.optString("faceShape", "Oval"),
                    eyeStyle = j.optString("eyeStyle", "Almond"),
                    noseStyle = j.optString("noseStyle", "Balanced"),
                    lipStyle = j.optString("lipStyle", "Medium"),
                    earStyle = j.optString("earStyle", "Standard"),
                    jawline = j.optString("jawline", "Defined"),
                    skinToneIndex = j.optInt("skinToneIndex", 4).coerceIn(0, 7),
                    skinTexture = j.optString("skinTexture", "Smooth"),
                    hairStyle = j.optString("hairStyle", "Short Locs"),
                    hairLength = j.optString("hairLength", "Medium"),
                    hairColorHex = j.optString("hairColorHex", "#1F1A17"),
                    facialHair = j.optString("facialHair", "None"),
                    heightCm = j.optInt("heightCm", 170).coerceIn(145, 205),
                    build = j.optString("build", "Athletic"),
                    scars = j.optString("scars", "None"),
                    clothingStyle = j.optString("clothingStyle", "Kitenge"),
                    accessory = j.optString("accessory", "None")
                )
            } catch (_: Exception) {
                CharacterAppearance()
            }
        }
    }
}

/**
 * Profile schema v1 (§5.3).
 * Hard Rule A4: Appearance, gender, nationality, and background NEVER determine abilities or social value.
 */
data class CharacterProfile(
    val firstName: String = "Amani",
    val surname: String = "Byaruhanga",
    val gender: String = "Non-binary",
    val birthYear: Int = 1998,
    val nationality: String = "Tanzanian",
    val birthplace: String = "Bukoba", // Independent from start location (2.2.4)
    val citizenship: String = "Republic of Tanzania (Sim)",
    val residence: String = "Kayanga, Karagwe",
    val simIdCode: String = "SIM-TZ-4092", // Fictional ID only (2.2.6)
    val legalIdentityStatus: String = "Verified Resident",
    val primaryLanguage: AppLanguage = AppLanguage.SW,
    val familyBackground: String = "Extended agricultural household",
    val education: String = "Secondary & Vocational",
    val occupation: String = "Independent Trader",
    val civilStatus: String = "Single",
    val experienceSummary: String = "2 years regional trade",
    val skills: List<String> = listOf("Commerce", "Swahili/English"),
    val interests: List<String> = listOf("Coffee Farming", "Local Civics"),
    val personality: String = "Observant & Pragmatic"
) {
    fun computedAge(worldYear: Int = 2026): Int = (worldYear - birthYear).coerceAtLeast(18)

    fun toJsonString(): String = JSONObject().apply {
        put("familyBackground", familyBackground)
        put("education", education)
        put("civilStatus", civilStatus)
        put("experienceSummary", experienceSummary)
        put("citizenship", citizenship)
        put("residence", residence)
        put("legalIdentityStatus", legalIdentityStatus)
        put("skills", JSONArray(skills))
        put("interests", JSONArray(interests))
        put("personality", personality)
    }.toString()
}

/**
 * Neutral baseline capability metrics invariant across all demographic and visual attributes (2.2.5).
 */
data class NeutralCapabilityMetrics(
    val baseStamina: Int = 100,
    val baseWalkSpeedMps: Double = 1.6,
    val baseRunSpeedMps: Double = 4.2,
    val baseCarryCapacityKg: Double = 25.0,
    val baseSocialStanding: Int = 50
) {
    companion object {
        fun computeForCharacter(
            @Suppress("UNUSED_PARAMETER") appearance: CharacterAppearance,
            @Suppress("UNUSED_PARAMETER") profile: CharacterProfile
        ): NeutralCapabilityMetrics = NeutralCapabilityMetrics()
    }
}

data class InventoryStack(
    val itemId: String,
    val name: String,
    val quantity: Int,
    val unitWeightKg: Double
) {
    val totalWeightKg: Double get() = quantity * unitWeightKg
}

data class CharacterPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val appearance: CharacterAppearance,
    val profile: CharacterProfile
)

data class PlayerCharacter(
    val id: String = UuidV7.generate("chr"),
    val userId: String = "",
    val profile: CharacterProfile = CharacterProfile(),
    val appearance: CharacterAppearance = CharacterAppearance(),
    val startLocationName: String = "Kayanga Central Plaza",
    val position: GeodeticCoord = KayangaDataset.KAYANGA_ORIGIN,
    val insideBuildingId: String? = null,
    val ridingVehicleId: String? = null,
    val inventory: List<InventoryStack> = listOf(
        InventoryStack("item_water", "Clean Water Flask", 2, 0.5),
        InventoryStack("item_coffee", "Kagera Coffee Beans (kg)", 3, 1.0)
    ),
    val capabilities: NeutralCapabilityMetrics = NeutralCapabilityMetrics.computeForCharacter(appearance, profile)
) {
    fun exportJson(): String = JSONObject().apply {
        put("id", id)
        put("firstName", profile.firstName)
        put("surname", profile.surname)
        put("gender", profile.gender)
        put("birthYear", profile.birthYear)
        put("nationality", profile.nationality)
        put("birthplace", profile.birthplace)
        put("primaryLanguage", profile.primaryLanguage.code)
        put("occupation", profile.occupation)
        put("simIdCode", profile.simIdCode)
        put("startLocationName", startLocationName)
        put("latitude", position.latitude)
        put("longitude", position.longitude)
        put("elevationMeters", position.elevationMeters)
        put("appearance", JSONObject(appearance.toJsonString()))
        put("profile", JSONObject(profile.toJsonString()))
    }.toString(2)
}

object CharacterCatalog {
    val faceShapes = listOf("Oval", "Round", "Square", "Heart", "Diamond")
    val hairStyles = listOf("Short Locs", "Braids", "Afro Fade", "Twists", "Headwrap", "Wavy Crop", "Long Straight", "Bald")
    val clothingStyles = listOf("Kitenge", "Kanga", "Kanzu", "Everyday", "Work", "School Uniform", "Formal")
    val accessories = listOf("None", "Reading Glasses", "Sun Hat", "Woven Satchel", "Wristwatch")
    val builds = listOf("Slim", "Average", "Athletic", "Broad")
    val scars = listOf("None", "Forearm Scar", "Eyebrow Nick", "Cheek Mark")
    val skinTonePalette = listOf(
        0xFFF6D7C3L, 0xFFEAC0A2L, 0xFFD69F79L, 0xFFB87B54L,
        0xFF8D5534L, 0xFF6E3F24L, 0xFF4F2B17L, 0xFF361C0EL
    )

    val presets = listOf(
        CharacterPreset(
            id = "preset_trader",
            title = "Karagwe Market Trader",
            subtitle = "Kitenge wear, Short Locs, Commerce background",
            appearance = CharacterAppearance(skinToneIndex = 5, hairStyle = "Short Locs", clothingStyle = "Kitenge", accessory = "Woven Satchel"),
            profile = CharacterProfile(firstName = "Neema", surname = "Rwegoshora", gender = "Female", nationality = "Tanzanian", birthplace = "Kayanga", occupation = "Market Trader", primaryLanguage = AppLanguage.SW)
        ),
        CharacterPreset(
            id = "preset_farmer",
            title = "Nyakahanga Agronomist",
            subtitle = "Work wear, Afro Fade, Coffee & Banana cultivation",
            appearance = CharacterAppearance(skinToneIndex = 6, hairStyle = "Afro Fade", clothingStyle = "Work", facialHair = "Short Beard", accessory = "Sun Hat"),
            profile = CharacterProfile(firstName = "Baraka", surname = "Kamugisha", gender = "Male", nationality = "Tanzanian", birthplace = "Mwanza", occupation = "Coffee Farmer", primaryLanguage = AppLanguage.SW)
        ),
        CharacterPreset(
            id = "preset_clerk",
            title = "Civic Legal Clerk",
            subtitle = "Formal attire, Braids, Jurisprudence & Swahili",
            appearance = CharacterAppearance(skinToneIndex = 4, hairStyle = "Braids", clothingStyle = "Formal", accessory = "Reading Glasses"),
            profile = CharacterProfile(firstName = "Sora", surname = "Takahashi", gender = "Non-binary", nationality = "Japanese", birthplace = "Osaka", occupation = "Legal Clerk", primaryLanguage = AppLanguage.EN)
        ),
        CharacterPreset(
            id = "preset_boda",
            title = "Boda-Boda Logistics Rider",
            subtitle = "Everyday jacket, Twists, Transport specialist",
            appearance = CharacterAppearance(skinToneIndex = 5, hairStyle = "Twists", clothingStyle = "Everyday", accessory = "Wristwatch"),
            profile = CharacterProfile(firstName = "Juma", surname = "Mushi", gender = "Male", nationality = "Tanzanian", birthplace = "Arusha", occupation = "Transport Rider", primaryLanguage = AppLanguage.SW)
        )
    )

    fun guidedAppearance(climatePref: String, stylePref: String, toneIdx: Int): CharacterAppearance {
        val clothes = when (stylePref) {
            "Traditional" -> "Kitenge"
            "Professional" -> "Formal"
            "Outdoor" -> "Work"
            else -> "Everyday"
        }
        val hair = when (climatePref) {
            "Warm Highlands" -> "Short Locs"
            "Breezy" -> "Braids"
            else -> "Afro Fade"
        }
        return CharacterAppearance(
            skinToneIndex = toneIdx.coerceIn(0, 7),
            hairStyle = hair,
            clothingStyle = clothes,
            accessory = if (stylePref == "Outdoor") "Sun Hat" else "Reading Glasses"
        )
    }

    fun randomizeAppearance(seed: Long): CharacterAppearance {
        val rng = SeededRng(seed)
        return CharacterAppearance(
            faceShape = rng.pick(faceShapes),
            skinToneIndex = rng.nextInt(0, skinTonePalette.size),
            hairStyle = rng.pick(hairStyles),
            clothingStyle = rng.pick(clothingStyles),
            accessory = rng.pick(accessories),
            build = rng.pick(builds),
            heightCm = rng.nextInt(154, 194),
            scars = rng.pick(scars)
        )
    }

    private val blockedNameTerms = listOf("admin", "police_official_real", "president", "god")
    fun sanitizeFictionalName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z\\-' ]"), "").take(40)
        return if (cleaned.lowercase() in blockedNameTerms || cleaned.isBlank()) "Amani" else cleaned
    }
}
