package com.example.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.character.CharacterAppearance
import com.example.character.CharacterProfile
import com.example.character.InventoryStack
import com.example.character.PlayerCharacter
import com.example.core.AccessibilityConfig
import com.example.core.AppLanguage
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.geo.GeodeticCoord
import com.example.geo.KayangaDataset
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val AUTH_TAG = "Auth"

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val activity = context as? Activity
                ?: throw IllegalStateException("Activity context required for Credential Manager")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val language: String = "EN",
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = false,
    val colorBlindSafe: Boolean = false,
    val textScale: Double = 1.0,
    val activeCharacterId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CharacterDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firstName: String = "Amani",
    val surname: String = "Byaruhanga",
    val gender: String = "Non-binary",
    val birthYear: Long = 1998L,
    val nationality: String = "Tanzanian",
    val birthplace: String = "Bukoba",
    val primaryLanguage: String = "SW",
    val occupation: String = "Independent Trader",
    val simIdCode: String = "SIM-TZ-4092",
    val startLocationName: String = "Kayanga Central Plaza",
    val latitude: Double = KayangaDataset.KAYANGA_ORIGIN.latitude,
    val longitude: Double = KayangaDataset.KAYANGA_ORIGIN.longitude,
    val elevationMeters: Double = KayangaDataset.KAYANGA_ORIGIN.elevationMeters,
    val insideBuildingId: String? = null,
    val appearanceJson: String = "{}",
    val profileJson: String = "{}",
    val inventoryJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PlayerCharacter {
        val profJson = try { JSONObject(profileJson) } catch (_: Exception) { JSONObject() }
        val invArr = try { JSONArray(inventoryJson) } catch (_: Exception) { JSONArray() }
        val invList = (0 until invArr.length()).mapNotNull { i ->
            val o = invArr.optJSONObject(i) ?: return@mapNotNull null
            InventoryStack(
                itemId = o.optString("itemId", "item"),
                name = o.optString("name", "Item"),
                quantity = o.optInt("quantity", 1),
                unitWeightKg = o.optDouble("unitWeightKg", 0.5)
            )
        }
        val skillsArr = profJson.optJSONArray("skills") ?: JSONArray()
        val interestsArr = profJson.optJSONArray("interests") ?: JSONArray()
        return PlayerCharacter(
            id = id,
            userId = userId,
            profile = CharacterProfile(
                firstName = firstName,
                surname = surname,
                gender = gender,
                birthYear = birthYear.toInt(),
                nationality = nationality,
                birthplace = birthplace,
                citizenship = profJson.optString("citizenship", "Republic of Tanzania (Sim)"),
                residence = profJson.optString("residence", "Kayanga, Karagwe"),
                simIdCode = simIdCode,
                legalIdentityStatus = profJson.optString("legalIdentityStatus", "Verified Resident"),
                primaryLanguage = if (primaryLanguage == "EN") AppLanguage.EN else AppLanguage.SW,
                familyBackground = profJson.optString("familyBackground", "Extended household"),
                education = profJson.optString("education", "Secondary"),
                occupation = occupation,
                civilStatus = profJson.optString("civilStatus", "Single"),
                experienceSummary = profJson.optString("experienceSummary", "2 years regional trade"),
                skills = (0 until skillsArr.length()).map { skillsArr.getString(it) }.ifEmpty { listOf("Commerce") },
                interests = (0 until interestsArr.length()).map { interestsArr.getString(it) }.ifEmpty { listOf("Civics") },
                personality = profJson.optString("personality", "Observant")
            ),
            appearance = CharacterAppearance.fromJsonString(appearanceJson),
            startLocationName = startLocationName,
            position = GeodeticCoord(latitude, longitude, elevationMeters),
            insideBuildingId = insideBuildingId?.takeIf { it.isNotBlank() },
            inventory = invList
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WorldSnapshotDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val seed: Long = 20261124L,
    val worldEpochMinutes: Long = 480L,
    val timeScale: Long = 60L,
    val weatherCondition: String = "CLEAR",
    val temperatureC: Double = 22.4,
    val residentsJson: String = "[]",
    val ledgerJson: String = "{}",
    val legalCasesJson: String = "[]",
    val eventLogJson: String = "[]",
    val worldFlagsJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedTradeDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val recipientUid: String = "",
    val participantUids: List<String> = emptyList(),
    val senderName: String = "",
    val itemName: String = "",
    val quantity: Long = 1L,
    val priceTzs: Long = 0L,
    val message: String? = null,
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class WorldRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.wrapFirestoreFlow(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    fun observeUserSettings(userId: String): Flow<UserSettingsDoc?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreFlow(OperationType.GET, path, uid)
        )
    }

    suspend fun saveUserSettings(
        config: AccessibilityConfig,
        activeCharacterId: String?
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "language" to config.language.code,
                    "highContrast" to config.highContrast,
                    "reducedMotion" to config.reducedMotion,
                    "colorBlindSafe" to config.colorBlindSafe,
                    "textScale" to config.textScale.toDouble().coerceIn(0.85, 1.4),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeCharacterId.isNullOrBlank()) {
                    payload["activeCharacterId"] = activeCharacterId.take(128)
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "language" to config.language.code,
                    "highContrast" to config.highContrast,
                    "reducedMotion" to config.reducedMotion,
                    "colorBlindSafe" to config.colorBlindSafe,
                    "textScale" to config.textScale.toDouble().coerceIn(0.85, 1.4),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeCharacterId.isNullOrBlank()) {
                    updates["activeCharacterId"] = activeCharacterId.take(128)
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCharacters(userId: String): Flow<List<PlayerCharacter>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID mismatch" }
        val path = "users/$uid/characters"
        emitAll(
            db.collection("users").document(uid).collection("characters")
                .snapshots()
                .map { qs ->
                    qs.toObjects(CharacterDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.toDomain() }
                }
                .wrapFirestoreFlow(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveCharacter(character: PlayerCharacter): Result<Unit> {
        var path = "users/unknown/characters"
        return try {
            val uid = requireUserId()
            require(character.id.isNotBlank()) { "Character ID required" }
            path = "users/$uid/characters/${character.id}"
            val docRef = db.collection("users").document(uid).collection("characters").document(character.id)
            val snap = docRef.get().await()
            val invJson = JSONArray(character.inventory.map {
                JSONObject().apply {
                    put("itemId", it.itemId)
                    put("name", it.name)
                    put("quantity", it.quantity)
                    put("unitWeightKg", it.unitWeightKg)
                }
            }).toString()

            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "firstName" to character.profile.firstName.take(50),
                    "surname" to character.profile.surname.take(50),
                    "gender" to character.profile.gender.take(30),
                    "birthYear" to character.profile.birthYear.coerceIn(1920, 2030),
                    "nationality" to character.profile.nationality.take(60),
                    "birthplace" to character.profile.birthplace.take(80),
                    "primaryLanguage" to character.profile.primaryLanguage.code,
                    "occupation" to character.profile.occupation.take(60),
                    "simIdCode" to character.profile.simIdCode.take(32),
                    "startLocationName" to character.startLocationName.take(80),
                    "latitude" to character.position.latitude,
                    "longitude" to character.position.longitude,
                    "elevationMeters" to character.position.elevationMeters,
                    "appearanceJson" to character.appearance.toJsonString().take(4000),
                    "profileJson" to character.profile.toJsonString().take(4000),
                    "inventoryJson" to invJson.take(8000),
                    "insideBuildingId" to (character.insideBuildingId?.take(128) ?: ""),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "firstName" to character.profile.firstName.take(50),
                    "surname" to character.profile.surname.take(50),
                    "gender" to character.profile.gender.take(30),
                    "birthYear" to character.profile.birthYear.coerceIn(1920, 2030),
                    "nationality" to character.profile.nationality.take(60),
                    "birthplace" to character.profile.birthplace.take(80),
                    "primaryLanguage" to character.profile.primaryLanguage.code,
                    "occupation" to character.profile.occupation.take(60),
                    "startLocationName" to character.startLocationName.take(80),
                    "latitude" to character.position.latitude,
                    "longitude" to character.position.longitude,
                    "elevationMeters" to character.position.elevationMeters,
                    "insideBuildingId" to (character.insideBuildingId?.take(128) ?: ""),
                    "appearanceJson" to character.appearance.toJsonString().take(4000),
                    "profileJson" to character.profile.toJsonString().take(4000),
                    "inventoryJson" to invJson.take(8000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeWorldSnapshot(userId: String, worldId: String = "kayanga_main"): Flow<WorldSnapshotDoc?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID mismatch" }
        val path = "users/$uid/worlds/$worldId"
        emitAll(
            db.collection("users").document(uid).collection("worlds").document(worldId)
                .snapshots()
                .map { it.toObject(WorldSnapshotDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreFlow(OperationType.GET, path, uid)
        )
    }

    suspend fun saveWorldSnapshot(
        worldId: String = "kayanga_main",
        seed: Long,
        worldEpochMinutes: Long,
        timeScale: Int,
        weatherCondition: String,
        temperatureC: Double,
        residentsJson: String,
        ledgerJson: String,
        legalCasesJson: String,
        eventLogJson: String,
        worldFlagsJson: String
    ): Result<Unit> {
        var path = "users/unknown/worlds/$worldId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/worlds/$worldId"
            val docRef = db.collection("users").document(uid).collection("worlds").document(worldId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "seed" to seed,
                        "worldEpochMinutes" to worldEpochMinutes,
                        "timeScale" to timeScale.coerceIn(1, 1440),
                        "weatherCondition" to weatherCondition,
                        "temperatureC" to temperatureC,
                        "residentsJson" to residentsJson.take(250_000),
                        "ledgerJson" to ledgerJson.take(250_000),
                        "legalCasesJson" to legalCasesJson.take(150_000),
                        "eventLogJson" to eventLogJson.take(250_000),
                        "worldFlagsJson" to worldFlagsJson.take(32_000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "worldEpochMinutes" to worldEpochMinutes,
                        "timeScale" to timeScale.coerceIn(1, 1440),
                        "weatherCondition" to weatherCondition,
                        "temperatureC" to temperatureC,
                        "residentsJson" to residentsJson.take(250_000),
                        "ledgerJson" to ledgerJson.take(250_000),
                        "legalCasesJson" to legalCasesJson.take(150_000),
                        "eventLogJson" to eventLogJson.take(250_000),
                        "worldFlagsJson" to worldFlagsJson.take(32_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeSharedTrades(userId: String): Flow<List<SharedTradeDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID mismatch" }
        val path = "shared_trades"
        emitAll(
            db.collection("shared_trades")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { qs -> qs.toObjects(SharedTradeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreFlow(OperationType.LIST, path, uid)
        )
    }

    suspend fun createSharedTrade(
        tradeId: String,
        recipientUid: String,
        senderName: String,
        itemName: String,
        quantity: Int,
        priceTzs: Long,
        message: String?
    ): Result<Unit> {
        var path = "shared_trades/$tradeId"
        return try {
            val uid = requireUserId()
            require(recipientUid.isNotBlank() && recipientUid != uid) { "Valid other recipient UID required" }
            val payload = mutableMapOf<String, Any>(
                "senderUid" to uid,
                "recipientUid" to recipientUid.trim().take(128),
                "participantUids" to listOf(uid, recipientUid.trim().take(128)),
                "senderName" to senderName.take(60),
                "itemName" to itemName.take(80),
                "quantity" to quantity.coerceIn(1, 1000),
                "priceTzs" to priceTzs.coerceIn(0L, 100_000_000L),
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!message.isNullOrBlank()) {
                payload["message"] = message.take(300)
            }
            db.collection("shared_trades").document(tradeId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSharedTradeStatus(tradeId: String, newStatus: String): Result<Unit> {
        val path = "shared_trades/$tradeId"
        return try {
            requireUserId()
            require(newStatus in listOf("ACCEPTED", "DECLINED", "CANCELLED")) { "Invalid trade status" }
            db.collection("shared_trades").document(tradeId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
