package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import kotlin.random.Random

enum class AppLanguage(val code: String, val displayName: String) {
    EN("EN", "English"),
    SW("SW", "Kiswahili")
}

enum class PerformanceProfile(val label: String, val maxSse: Double, val renderScale: Float, val weatherParticles: Int) {
    LOW("Low (Battery/RAM)", 4.0, 0.75f, 12),
    MEDIUM("Medium (Balanced)", 2.0, 1.0f, 32),
    HIGH("High (Detail)", 1.0, 1.25f, 64),
    DATA_SAVER("Data-Saver Offline", 4.0, 0.85f, 8)
}

data class AccessibilityConfig(
    val language: AppLanguage = AppLanguage.EN,
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = false,
    val colorBlindSafe: Boolean = false,
    val textScale: Float = 1.0f,
    val performanceProfile: PerformanceProfile = PerformanceProfile.MEDIUM
)

object UuidV7 {
    private val secureRandom = SecureRandom()

    fun generate(prefix: String = ""): String {
        val timestamp = System.currentTimeMillis()
        val randA = secureRandom.nextInt(1 shl 12)
        val msb = ((timestamp and 0xFFFFFFFFFFFFL) shl 16) or (0x7L shl 12) or (randA.toLong() and 0xFFFL)
        val randB = secureRandom.nextLong()
        val lsb = (0x2L shl 62) or (randB and 0x3FFFFFFFFFFFFFFFL)
        val uuid = UUID(msb, lsb).toString()
        return if (prefix.isNotBlank()) "${prefix}_$uuid" else uuid
    }
}

class SeededRng(val seed: Long) {
    private val random = Random(seed)

    fun nextInt(from: Int, until: Int): Int = random.nextInt(from, until)
    fun nextDouble(): Double = random.nextDouble()
    fun nextDouble(from: Double, until: Double): Double = random.nextDouble(from, until)
    fun nextBoolean(): Boolean = random.nextBoolean()
    fun <T> pick(items: List<T>): T = items[random.nextInt(items.size)]
}

data class DataLicenseRecord(
    val id: String,
    val source: String,
    val license: String,
    val attributionText: String,
    val scope: String,
    val status: String
)

object DataLicenseRegister {
    val records = listOf(
        DataLicenseRecord(
            id = "osm",
            source = "OpenStreetMap Contributors",
            license = "ODbL 1.0",
            attributionText = "© OpenStreetMap contributors (ODbL)",
            scope = "Kayanga roads, footprints, POIs, boundaries",
            status = "Active (Offline Region Pack)"
        ),
        DataLicenseRecord(
            id = "copernicus",
            source = "Copernicus GLO-30 DEM",
            license = "Copernicus Free & Open Licence",
            attributionText = "© European Union / ESA Copernicus DEM",
            scope = "Karagwe 30m elevation terrain model",
            status = "Active (Cached DEM)"
        ),
        DataLicenseRecord(
            id = "natural_earth",
            source = "Natural Earth",
            license = "Public Domain",
            attributionText = "Made with Natural Earth",
            scope = "Planetary coastlines and country borders",
            status = "Active (Bundled)"
        ),
        DataLicenseRecord(
            id = "tz_census_2022",
            source = "Tanzania 2022 Census Structure (Aggregated)",
            license = "Public Demographic Reference",
            attributionText = "Calibrated from published 2022 Karagwe age/occupation stats",
            scope = "AI resident demographic seed",
            status = "Active (Procedural Seed)"
        ),
        DataLicenseRecord(
            id = "tz_statutes",
            source = "Tanzania Penal & Road Traffic Public Statutes",
            license = "Simulation Approximation",
            attributionText = "Simulation approximation — not legal advice",
            scope = "TZ-KAG-KAR Jurisdiction Ruleset v1",
            status = "Self-Reviewed (Gate G5 Pending)"
        )
    )
}

private const val APP_CHECK_TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(APP_CHECK_TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(APP_CHECK_TAG, "No debug token found in Intent extra.")
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(APP_CHECK_TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(APP_CHECK_TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(APP_CHECK_TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(APP_CHECK_TAG, "recaptcha_site_key string resource not found.")
            }
        }
    } catch (e: Exception) {
        Log.e(APP_CHECK_TAG, "Failed to initialize Firebase App Check", e)
    }
}

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
