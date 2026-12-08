package com.example.society

import com.example.core.UuidV7
import com.example.geo.Geodesy
import com.example.geo.GeodeticCoord
import com.example.geo.KayangaDataset
import org.json.JSONArray
import org.json.JSONObject

/**
 * Distinct record stages enforced by Spec §5.8 and Roadmap 5.7.1:
 * Suspicion is never guilt.
 */
enum class LegalStage(val label: String) {
    OBSERVATION("1. Witness Observation"),
    REPORTED("2. Formal Report"),
    SUSPICION_INVESTIGATION("3. Suspicion, Investigation & Evidence"),
    ENFORCEMENT_PROSECUTION("4. Enforcement & Prosecution"),
    JUDICIAL_DETERMINATION("5. Judicial Determination & Sentence"),
    APPEAL_REHABILITATION("6. Appeal / Rehabilitation Complete")
}

enum class VerdictType { PENDING, CONVICTED, ACQUITTED, DISMISSED, REHABILITATED }

data class JurisdictionRuleset(
    val code: String,
    val country: String,
    val region: String,
    val district: String,
    val version: String,
    val reviewStatus: String,
    val disclaimer: String,
    val theftCitation: String,
    val falseReportCitation: String,
    val reasonableGroundsThreshold: Double
)

object JurisdictionResolver {
    private val tanzaniaKaragwe = JurisdictionRuleset(
        code = "TZ-KAG-KAR",
        country = "Tanzania",
        region = "Kagera",
        district = "Karagwe",
        version = "v1.0-2026",
        reviewStatus = "Self-Reviewed (Gate G5 Pending External Legal Review)",
        disclaimer = "Simulation approximation, not legal advice.",
        theftCitation = "TZ Penal Code Cap. 16 §258 (Sim Approximation)",
        falseReportCitation = "TZ Penal Code Cap. 16 §122 (False Information Sim)",
        reasonableGroundsThreshold = 0.60
    )

    private val commonLawFallback = JurisdictionRuleset(
        code = "FALLBACK-COMMON-LAW",
        country = "Global",
        region = "Template",
        district = "Common Law Family",
        version = "v1.0-template",
        reviewStatus = "Draft Template",
        disclaimer = "Simulation approximation, not legal advice.",
        theftCitation = "Common Law Larceny Template §1.1",
        falseReportCitation = "Public Mischief Template §2.4",
        reasonableGroundsThreshold = 0.65
    )

    fun resolve(coord: GeodeticCoord): JurisdictionRuleset {
        val distMeters = Geodesy.haversineMeters(coord, KayangaDataset.KAYANGA_ORIGIN)
        return if (distMeters <= 50_000.0) tanzaniaKaragwe else commonLawFallback
    }
}

data class WitnessObservationRecord(
    val observerId: String,
    val observerName: String,
    val distanceMeters: Double,
    val lightingFactor: Double,
    val perceivedConfidence: Double,
    val statement: String,
    val observedAtMinute: Long
)

data class InvestigationRecord(
    val officerName: String,
    val suspicionScore: Double, // >= threshold needed to advance to enforcement
    val reasonableGroundsMet: Boolean,
    val physicalEvidence: List<String>,
    val suspectInterviewSummary: String
)

data class EnforcementRecord(
    val arrestingOfficer: String,
    val defenceLawyerName: String,
    val bailGranted: Boolean,
    val bailTzs: Long,
    val plea: String
)

data class JudicialRecord(
    val magistrateName: String,
    val standardOfProof: String,
    val verdict: VerdictType,
    val sentenceSummary: String,
    val fineTzs: Long,
    val citationApplied: String
)

data class LegalCaseRecord(
    val id: String = UuidV7.generate("case"),
    val title: String,
    val incidentType: String,
    val locationName: String,
    val suspectId: String,
    val suspectName: String,
    val suspectIsPlayer: Boolean,
    val rulesetCode: String,
    val rulesetVersion: String,
    val stage: LegalStage,
    val observation: WitnessObservationRecord,
    val reportedBy: String? = null,
    val investigation: InvestigationRecord? = null,
    val enforcement: EnforcementRecord? = null,
    val judgment: JudicialRecord? = null,
    val appealOutcome: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("incidentType", incidentType)
        put("locationName", locationName)
        put("suspectId", suspectId)
        put("suspectName", suspectName)
        put("suspectIsPlayer", suspectIsPlayer)
        put("rulesetCode", rulesetCode)
        put("rulesetVersion", rulesetVersion)
        put("stage", stage.name)
        put("obsName", observation.observerName)
        put("obsConf", observation.perceivedConfidence)
        put("obsStatement", observation.statement)
        put("obsTime", observation.observedAtMinute)
        put("reportedBy", reportedBy ?: "")
        put("invOfficer", investigation?.officerName ?: "")
        put("invScore", investigation?.suspicionScore ?: 0.0)
        put("invGrounds", investigation?.reasonableGroundsMet ?: false)
        put("invEvidence", investigation?.physicalEvidence?.joinToString("; ") ?: "")
        put("enfLawyer", enforcement?.defenceLawyerName ?: "")
        put("enfPlea", enforcement?.plea ?: "")
        put("verdict", judgment?.verdict?.name ?: VerdictType.PENDING.name)
        put("sentence", judgment?.sentenceSummary ?: "")
        put("fineTzs", judgment?.fineTzs ?: 0L)
        put("appealOutcome", appealOutcome ?: "")
    }

    companion object {
        fun fromJson(j: JSONObject): LegalCaseRecord {
            return LegalCaseRecord(
                id = j.optString("id", UuidV7.generate("case")),
                title = j.optString("title", "Incident"),
                incidentType = j.optString("incidentType", "Petty Theft"),
                locationName = j.optString("locationName", "Kayanga"),
                suspectId = j.optString("suspectId", "res_03"),
                suspectName = j.optString("suspectName", "Unknown"),
                suspectIsPlayer = j.optBoolean("suspectIsPlayer", false),
                rulesetCode = j.optString("rulesetCode", "TZ-KAG-KAR"),
                rulesetVersion = j.optString("rulesetVersion", "v1.0-2026"),
                stage = LegalStage.entries.firstOrNull { it.name == j.optString("stage") } ?: LegalStage.OBSERVATION,
                observation = WitnessObservationRecord(
                    observerId = "witness",
                    observerName = j.optString("obsName", "Witness"),
                    distanceMeters = 12.0,
                    lightingFactor = 0.9,
                    perceivedConfidence = j.optDouble("obsConf", 0.78),
                    statement = j.optString("obsStatement", ""),
                    observedAtMinute = j.optLong("obsTime", 480L)
                ),
                reportedBy = j.optString("reportedBy").takeIf { it.isNotBlank() },
                investigation = j.optString("invOfficer").takeIf { it.isNotBlank() }?.let { off ->
                    InvestigationRecord(
                        officerName = off,
                        suspicionScore = j.optDouble("invScore", 0.0),
                        reasonableGroundsMet = j.optBoolean("invGrounds", false),
                        physicalEvidence = j.optString("invEvidence").split("; ").filter { it.isNotBlank() },
                        suspectInterviewSummary = "Formal interview recorded at Kayanga Police Post."
                    )
                },
                enforcement = j.optString("enfLawyer").takeIf { it.isNotBlank() }?.let { law ->
                    EnforcementRecord(
                        arrestingOfficer = "Officer Elias Kagaruki",
                        defenceLawyerName = law,
                        bailGranted = true,
                        bailTzs = 20_000L,
                        plea = j.optString("enfPlea", "Not Guilty")
                    )
                },
                judgment = j.optString("sentence").takeIf { it.isNotBlank() }?.let { sent ->
                    JudicialRecord(
                        magistrateName = "Magistrate Beatrice Rugambwa",
                        standardOfProof = "Beyond Reasonable Doubt",
                        verdict = VerdictType.entries.firstOrNull { it.name == j.optString("verdict") } ?: VerdictType.CONVICTED,
                        sentenceSummary = sent,
                        fineTzs = j.optLong("fineTzs", 0L),
                        citationApplied = "TZ Penal Code Cap. 16 §258 (Sim Approximation)"
                    )
                },
                appealOutcome = j.optString("appealOutcome").takeIf { it.isNotBlank() }
            )
        }

        fun serializeList(cases: List<LegalCaseRecord>): String =
            JSONArray(cases.map { it.toJson() }).toString()

        fun deserializeList(raw: String): List<LegalCaseRecord> = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object LegalEngine {
    fun fileWitnessObservation(
        title: String,
        incidentType: String,
        locationName: String,
        suspectId: String,
        suspectName: String,
        suspectIsPlayer: Boolean,
        observerId: String,
        observerName: String,
        distanceMeters: Double,
        lightingFactor: Double,
        statement: String,
        worldMinute: Long
    ): LegalCaseRecord {
        val ruleset = JurisdictionResolver.resolve(KayangaDataset.KAYANGA_ORIGIN)
        val confidence = ((1.0 - (distanceMeters / 80.0)) * lightingFactor).coerceIn(0.25, 0.96)
        return LegalCaseRecord(
            title = title,
            incidentType = incidentType,
            locationName = locationName,
            suspectId = suspectId,
            suspectName = suspectName,
            suspectIsPlayer = suspectIsPlayer,
            rulesetCode = ruleset.code,
            rulesetVersion = ruleset.version,
            stage = LegalStage.OBSERVATION,
            observation = WitnessObservationRecord(
                observerId = observerId,
                observerName = observerName,
                distanceMeters = distanceMeters,
                lightingFactor = lightingFactor,
                perceivedConfidence = confidence,
                statement = statement,
                observedAtMinute = worldMinute
            )
        )
    }

    fun advanceToReported(caseRecord: LegalCaseRecord, reporterName: String): LegalCaseRecord {
        if (caseRecord.stage != LegalStage.OBSERVATION) return caseRecord
        return caseRecord.copy(stage = LegalStage.REPORTED, reportedBy = reporterName)
    }

    fun advanceToInvestigation(caseRecord: LegalCaseRecord): LegalCaseRecord {
        if (caseRecord.stage != LegalStage.REPORTED) return caseRecord
        val ruleset = JurisdictionResolver.resolve(KayangaDataset.KAYANGA_ORIGIN)
        val evidence = listOf(
            "Market stall inventory discrepancy log",
            "Witness statement (${(caseRecord.observation.perceivedConfidence * 100).toInt()}% confidence)"
        )
        val suspicion = (caseRecord.observation.perceivedConfidence * 0.65 + 0.25).coerceIn(0.0, 0.98)
        return caseRecord.copy(
            stage = LegalStage.SUSPICION_INVESTIGATION,
            investigation = InvestigationRecord(
                officerName = "Investigator Yohana Buberwa",
                suspicionScore = suspicion,
                reasonableGroundsMet = suspicion >= ruleset.reasonableGroundsThreshold,
                physicalEvidence = evidence,
                suspectInterviewSummary = "${caseRecord.suspectName} questioned under caution."
            )
        )
    }

    fun advanceToEnforcement(caseRecord: LegalCaseRecord, plea: String = "Not Guilty"): LegalCaseRecord {
        if (caseRecord.stage != LegalStage.SUSPICION_INVESTIGATION) return caseRecord
        val inv = caseRecord.investigation ?: return caseRecord
        if (!inv.reasonableGroundsMet) return caseRecord
        return caseRecord.copy(
            stage = LegalStage.ENFORCEMENT_PROSECUTION,
            enforcement = EnforcementRecord(
                arrestingOfficer = "Officer Elias Kagaruki",
                defenceLawyerName = "Advocate Samuel Mugisha",
                bailGranted = true,
                bailTzs = 25_000L,
                plea = plea
            )
        )
    }

    fun advanceToJudgment(
        caseRecord: LegalCaseRecord,
        ledger: DoubleEntryLedger,
        worldMinute: Long
    ): LegalCaseRecord {
        if (caseRecord.stage != LegalStage.ENFORCEMENT_PROSECUTION) return caseRecord
        val ruleset = JurisdictionResolver.resolve(KayangaDataset.KAYANGA_ORIGIN)
        val score = caseRecord.investigation?.suspicionScore ?: 0.5
        val guilty = score >= 0.72
        val fine = if (guilty) 35_000L else 0L
        if (guilty) {
            val suspectAccId = if (caseRecord.suspectIsPlayer) DoubleEntryLedger.PLAYER_ACC_ID else "acc_${caseRecord.suspectId}"
            if (ledger.balanceOf(suspectAccId) >= fine) {
                ledger.postTransaction(
                    idempotencyKey = "fine_${caseRecord.id}",
                    worldMinute = worldMinute,
                    description = "Court fine & restitution (${caseRecord.title})",
                    fromAccountId = suspectAccId,
                    toAccountId = DoubleEntryLedger.TREASURY_ID,
                    amountTzs = fine,
                    rail = "Karagwe Court Registry"
                )
            }
        }
        return caseRecord.copy(
            stage = LegalStage.JUDICIAL_DETERMINATION,
            judgment = JudicialRecord(
                magistrateName = "Magistrate Beatrice Rugambwa",
                standardOfProof = "Beyond Reasonable Doubt",
                verdict = if (guilty) VerdictType.CONVICTED else VerdictType.ACQUITTED,
                sentenceSummary = if (guilty) "Convicted: ${fine} TZS fine & 12h community service" else "Acquitted: reasonable doubt remaining",
                fineTzs = fine,
                citationApplied = ruleset.theftCitation
            )
        )
    }

    fun advanceToAppealOrRehab(caseRecord: LegalCaseRecord): LegalCaseRecord {
        if (caseRecord.stage != LegalStage.JUDICIAL_DETERMINATION) return caseRecord
        val wasConvicted = caseRecord.judgment?.verdict == VerdictType.CONVICTED
        val summary = if (wasConvicted) {
            "Community service & restitution completed; record rehabilitated under Karagwe Probation review."
        } else {
            "Acquittal confirmed; record sealed without penalty."
        }
        return caseRecord.copy(
            stage = LegalStage.APPEAL_REHABILITATION,
            appealOutcome = summary
        )
    }

    /**
     * Full Milestone 5.10.1 scripted end-to-end theft -> witness -> report -> suspicion -> arrest -> trial -> judgment.
     */
    fun runEndToEndTheftScenario(ledger: DoubleEntryLedger, worldMinute: Long): LegalCaseRecord {
        var record = fileWitnessObservation(
            title = "Soko Kuu Coffee Sack Theft",
            incidentType = "Market Theft",
            locationName = "Soko Kuu la Kayanga",
            suspectId = "res_03",
            suspectName = "Juma Kabwe",
            suspectIsPlayer = false,
            observerId = "res_01",
            observerName = "Grace Tibamanya",
            distanceMeters = 9.5,
            lightingFactor = 0.95,
            statement = "Observed suspect carrying unbilled 10kg coffee sack near Stall 4.",
            worldMinute = worldMinute
        )
        record = advanceToReported(record, "Grace Tibamanya")
        record = advanceToInvestigation(record)
        record = advanceToEnforcement(record, plea = "Guilty with Mitigation")
        record = advanceToJudgment(record, ledger, worldMinute + 120L)
        return record
    }
}
