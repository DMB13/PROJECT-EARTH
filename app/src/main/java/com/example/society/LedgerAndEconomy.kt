package com.example.society

import com.example.core.SeededRng
import com.example.core.UuidV7
import com.example.geo.KayangaDataset
import com.example.simulation.WeatherCondition
import org.json.JSONArray
import org.json.JSONObject

enum class AccountType { PERSONAL, BUSINESS, PUBLIC_INSTITUTIONAL, ESCROW }

data class LedgerAccount(
    val id: String,
    val ownerName: String,
    val type: AccountType,
    val currency: String = "TZS",
    val balanceMinorUnits: Long = 0L // Integer minor units (1 TZS = 1 unit for display clarity)
)

data class JournalLine(
    val accountId: String,
    val debitTzs: Long = 0L,
    val creditTzs: Long = 0L
)

data class JournalEntry(
    val id: String = UuidV7.generate("txn"),
    val idempotencyKey: String,
    val worldMinute: Long,
    val description: String,
    val rail: String = "KageraPay", // Fictional payment brand (D10)
    val lines: List<JournalLine>
)

class DoubleEntryLedger(
    initialAccounts: List<LedgerAccount> = defaultAccounts(),
    initialEntries: List<JournalEntry> = emptyList()
) {
    private val _accounts = initialAccounts.associateBy { it.id }.toMutableMap()
    private val _entries = initialEntries.toMutableList()
    private val processedKeys = initialEntries.map { it.idempotencyKey }.toMutableSet()

    val accounts: List<LedgerAccount> get() = _accounts.values.toList()
    val entries: List<JournalEntry> get() = _entries.toList()

    fun getOrCreateAccount(id: String, ownerName: String, type: AccountType, initialSeedTzs: Long = 0L): LedgerAccount {
        return _accounts.getOrPut(id) {
            LedgerAccount(id = id, ownerName = ownerName, type = type, balanceMinorUnits = initialSeedTzs)
        }
    }

    fun balanceOf(accountId: String): Long = _accounts[accountId]?.balanceMinorUnits ?: 0L

    /**
     * Enforces strict double-entry conservation: sum(debits) == sum(credits) (5.1.1, 5.1.2).
     * Debit increases receiver/asset balance; Credit decreases payer/source balance in this user-centric subledger
     * while total net delta across all accounts always sums to 0!
     */
    fun postTransaction(
        idempotencyKey: String,
        worldMinute: Long,
        description: String,
        fromAccountId: String,
        toAccountId: String,
        amountTzs: Long,
        rail: String = "KageraPay"
    ): Result<JournalEntry> {
        if (idempotencyKey in processedKeys) {
            val existing = _entries.first { it.idempotencyKey == idempotencyKey }
            return Result.success(existing)
        }
        if (amountTzs <= 0L) return Result.failure(IllegalArgumentException("Transaction amount must be > 0 TZS"))
        if (fromAccountId == toAccountId) return Result.failure(IllegalArgumentException("Source and destination must differ"))

        val fromAcc = _accounts[fromAccountId]
            ?: return Result.failure(IllegalArgumentException("Unknown source account: $fromAccountId"))
        val toAcc = _accounts[toAccountId]
            ?: return Result.failure(IllegalArgumentException("Unknown destination account: $toAccountId"))

        if (fromAcc.type == AccountType.PERSONAL && fromAcc.balanceMinorUnits < amountTzs) {
            return Result.failure(IllegalStateException("Insufficient TZS balance in ${fromAcc.ownerName}"))
        }

        val lines = listOf(
            JournalLine(accountId = fromAccountId, debitTzs = 0L, creditTzs = amountTzs),
            JournalLine(accountId = toAccountId, debitTzs = amountTzs, creditTzs = 0L)
        )
        val totalDebits = lines.sumOf { it.debitTzs }
        val totalCredits = lines.sumOf { it.creditTzs }
        check(totalDebits == totalCredits) { "Ledger imbalance: debits=$totalDebits credits=$totalCredits" }

        _accounts[fromAccountId] = fromAcc.copy(balanceMinorUnits = fromAcc.balanceMinorUnits - amountTzs)
        _accounts[toAccountId] = toAcc.copy(balanceMinorUnits = toAcc.balanceMinorUnits + amountTzs)

        val entry = JournalEntry(
            idempotencyKey = idempotencyKey,
            worldMinute = worldMinute,
            description = description,
            rail = rail,
            lines = lines
        )
        _entries.add(0, entry)
        processedKeys.add(idempotencyKey)
        return Result.success(entry)
    }

    /**
     * Conservation of money invariant: total TZS across all accounts equals initial minted reserve (5.1.5).
     */
    fun verifyInvariant(): LedgerInvariantResult {
        val totalDebits = _entries.sumOf { e -> e.lines.sumOf { it.debitTzs } }
        val totalCredits = _entries.sumOf { e -> e.lines.sumOf { it.creditTzs } }
        val systemSum = _accounts.values.sumOf { it.balanceMinorUnits }
        return LedgerInvariantResult(
            isBalanced = totalDebits == totalCredits && systemSum == INITIAL_SYSTEM_MONEY_TZS,
            totalDebitsTzs = totalDebits,
            totalCreditsTzs = totalCredits,
            totalSystemSupplyTzs = systemSum,
            entryCount = _entries.size
        )
    }

    fun toJsonString(): String = JSONObject().apply {
        put("accounts", JSONArray(_accounts.values.map { acc ->
            JSONObject().apply {
                put("id", acc.id)
                put("ownerName", acc.ownerName)
                put("type", acc.type.name)
                put("balance", acc.balanceMinorUnits)
            }
        }))
        put("entries", JSONArray(_entries.take(60).map { e ->
            JSONObject().apply {
                put("id", e.id)
                put("idempotencyKey", e.idempotencyKey)
                put("worldMinute", e.worldMinute)
                put("description", e.description)
                put("rail", e.rail)
                put("amount", e.lines.sumOf { it.debitTzs })
                put("fromId", e.lines.firstOrNull { it.creditTzs > 0 }?.accountId ?: "")
                put("toId", e.lines.firstOrNull { it.debitTzs > 0 }?.accountId ?: "")
            }
        }))
    }.toString()

    companion object {
        const val TREASURY_ID = "acc_karagwe_treasury"
        const val MARKET_COOP_ID = "acc_soko_kuu_coop"
        const val PLAYER_ACC_ID = "acc_player_main"
        const val INITIAL_SYSTEM_MONEY_TZS = 50_000_000L

        fun defaultAccounts(): List<LedgerAccount> = listOf(
            LedgerAccount(TREASURY_ID, "Karagwe District Public Treasury", AccountType.PUBLIC_INSTITUTIONAL, balanceMinorUnits = 45_000_000L),
            LedgerAccount(MARKET_COOP_ID, "Soko Kuu Cooperative Enterprise", AccountType.BUSINESS, balanceMinorUnits = 3_500_000L),
            LedgerAccount(PLAYER_ACC_ID, "Player KageraPay Wallet", AccountType.PERSONAL, balanceMinorUnits = 250_000L),
            LedgerAccount("acc_res_01", "Grace Tibamanya (Trader)", AccountType.PERSONAL, balanceMinorUnits = 180_000L),
            LedgerAccount("acc_res_02", "Deogratius Rutahakana (Farmer)", AccountType.PERSONAL, balanceMinorUnits = 210_000L),
            LedgerAccount("acc_res_03", "Juma Kabwe (Boda Rider)", AccountType.PERSONAL, balanceMinorUnits = 140_000L),
            LedgerAccount("acc_res_04", "Mariam Nyamwihura (Nurse)", AccountType.PERSONAL, balanceMinorUnits = 220_000L),
            LedgerAccount("acc_res_05", "Elias Kagaruki (Officer)", AccountType.PERSONAL, balanceMinorUnits = 160_000L),
            LedgerAccount("acc_res_06", "Beatrice Rugambwa (Magistrate)", AccountType.PERSONAL, balanceMinorUnits = 190_000L),
            LedgerAccount("acc_res_07", "Samuel Mugisha (Advocate)", AccountType.PERSONAL, balanceMinorUnits = 150_000L)
        )

        fun fromJsonString(raw: String): DoubleEntryLedger {
            return try {
                val root = JSONObject(raw)
                val accArr = root.optJSONArray("accounts") ?: return DoubleEntryLedger()
                val accounts = (0 until accArr.length()).map { i ->
                    val j = accArr.getJSONObject(i)
                    LedgerAccount(
                        id = j.getString("id"),
                        ownerName = j.getString("ownerName"),
                        type = AccountType.entries.firstOrNull { it.name == j.optString("type") } ?: AccountType.PERSONAL,
                        balanceMinorUnits = j.optLong("balance", 0L)
                    )
                }
                val entArr = root.optJSONArray("entries") ?: JSONArray()
                val entries = (0 until entArr.length()).map { i ->
                    val j = entArr.getJSONObject(i)
                    val amt = j.optLong("amount", 0L)
                    JournalEntry(
                        id = j.optString("id", UuidV7.generate("txn")),
                        idempotencyKey = j.optString("idempotencyKey", UuidV7.generate("idem")),
                        worldMinute = j.optLong("worldMinute", 0L),
                        description = j.optString("description", ""),
                        rail = j.optString("rail", "KageraPay"),
                        lines = listOf(
                            JournalLine(j.optString("fromId"), creditTzs = amt),
                            JournalLine(j.optString("toId"), debitTzs = amt)
                        )
                    )
                }
                DoubleEntryLedger(accounts, entries)
            } catch (_: Exception) {
                DoubleEntryLedger()
            }
        }
    }
}

data class LedgerInvariantResult(
    val isBalanced: Boolean,
    val totalDebitsTzs: Long,
    val totalCreditsTzs: Long,
    val totalSystemSupplyTzs: Long,
    val entryCount: Int
)

data class MarketGood(
    val itemId: String,
    val name: String,
    val swName: String,
    val basePriceTzs: Long,
    val currentPriceTzs: Long,
    val stockUnits: Int,
    val unitWeightKg: Double
)

data class JobPosting(
    val id: String,
    val title: String,
    val employerBuildingName: String,
    val requiredSkill: String, // Skills-only hiring (5.3.1, Hard Rule A4)
    val wagePerShiftTzs: Long,
    val sector: String // Formal or Informal
)

data class LandParcel(
    val parcelId: String,
    val title: String,
    val ownerName: String,
    val ownerAccountId: String,
    val marketValueTzs: Long,
    val builtStructure: String? = null
)

data class EconomySoakReport(
    val daysSimulated: Int,
    val transactionsPosted: Int,
    val invariantResult: LedgerInvariantResult
)

object EconomyEngine {
    val defaultGoods = listOf(
        MarketGood("item_matoke", "Cooking Bananas (Matoke Bunch)", "Ndizi za Kupika", 4_500L, 4_500L, 65, 3.0),
        MarketGood("item_coffee", "Kagera Arabica Coffee (kg)", "Kahawa ya Kagera (kg)", 6_200L, 6_200L, 48, 1.0),
        MarketGood("item_maize", "Maize Flour (5kg)", "Unga wa Mahindi (5kg)", 7_500L, 7_500L, 40, 5.0),
        MarketGood("item_water", "Clean Water Flask", "Chupa ya Maji Safi", 1_000L, 1_000L, 120, 0.5),
        MarketGood("item_fuel", "Motorcycle Fuel (1L)", "Mafuta ya Pikipiki (1L)", 3_300L, 3_300L, 55, 0.8),
        MarketGood("item_tools", "Farm Hand Hoe (Jembe)", "Jembe la Shamba", 12_000L, 12_000L, 18, 2.2)
    )

    val jobPostings = listOf(
        JobPosting("job_coffee_sort", "Coffee Quality Grader", "Soko Kuu la Kayanga", "Commerce", 14_000L, "Formal"),
        JobPosting("job_boda_dispatch", "Market Produce Courier", "Kagera General Store", "Transport", 11_500L, "Informal"),
        JobPosting("job_clinic_assist", "Community Health Assistant", "Nyakahanga Community Clinic", "Health", 18_000L, "Formal"),
        JobPosting("job_harvest_day", "Banana Shamba Day Labour", "Nyakahanga Banana Shamba", "Agriculture", 9_500L, "Informal")
    )

    val defaultParcels = KayangaDataset.buildings
        .filter { it.priceTzs > 0L }
        .map { bld ->
            LandParcel(
                parcelId = bld.parcelId,
                title = bld.name,
                ownerName = if (bld.id == "bld_home_01") "Karagwe Cooperative" else "Kagera Land Registry",
                ownerAccountId = DoubleEntryLedger.MARKET_COOP_ID,
                marketValueTzs = bld.priceTzs,
                builtStructure = bld.category.name
            )
        }

    fun recalculatePrices(goods: List<MarketGood>, weather: WeatherCondition): List<MarketGood> {
        val transportMultiplier = if (weather == WeatherCondition.STORM) 1.15 else if (weather == WeatherCondition.RAIN) 1.06 else 1.0
        return goods.map { good ->
            val scarcityFactor = (50.0 / good.stockUnits.coerceAtLeast(8)).coerceIn(0.75, 1.55)
            val newPrice = ((good.basePriceTzs * scarcityFactor * transportMultiplier) / 100.0).toLong().coerceAtLeast(5L) * 100L
            good.copy(currentPriceTzs = newPrice)
        }
    }

    /**
     * 1,000-day economy soak test verifying zero ledger imbalance (5.10.2).
     */
    fun run1000DayEconomySoak(seed: Long): EconomySoakReport {
        val soakLedger = DoubleEntryLedger()
        val rng = SeededRng(seed)
        var posted = 0
        for (day in 1..1000) {
            // Wage disbursement from cooperative to trader/farmer
            soakLedger.postTransaction(
                idempotencyKey = "soak_wage_$day",
                worldMinute = day * 1440L,
                description = "Day $day cooperative harvest payout",
                fromAccountId = DoubleEntryLedger.MARKET_COOP_ID,
                toAccountId = "acc_res_02",
                amountTzs = 8_000L
            ).onSuccess { posted++ }

            // Market purchase back to cooperative
            soakLedger.postTransaction(
                idempotencyKey = "soak_buy_$day",
                worldMinute = day * 1440L + 60L,
                description = "Day $day staple goods purchase",
                fromAccountId = "acc_res_02",
                toAccountId = DoubleEntryLedger.MARKET_COOP_ID,
                amountTzs = 5_000L + rng.nextInt(0, 3) * 500L
            ).onSuccess { posted++ }

            // Municipal fee to treasury every 10 days
            if (day % 10 == 0) {
                soakLedger.postTransaction(
                    idempotencyKey = "soak_tax_$day",
                    worldMinute = day * 1440L + 120L,
                    description = "Market stall municipal fee",
                    fromAccountId = DoubleEntryLedger.MARKET_COOP_ID,
                    toAccountId = DoubleEntryLedger.TREASURY_ID,
                    amountTzs = 25_000L
                ).onSuccess { posted++ }
            }

            // Treasury public service stipend replenishment every 10 days
            if (day % 10 == 5) {
                soakLedger.postTransaction(
                    idempotencyKey = "soak_pub_$day",
                    worldMinute = day * 1440L + 180L,
                    description = "Public works & cooperative grant",
                    fromAccountId = DoubleEntryLedger.TREASURY_ID,
                    toAccountId = DoubleEntryLedger.MARKET_COOP_ID,
                    amountTzs = 25_000L
                ).onSuccess { posted++ }
            }
        }
        return EconomySoakReport(
            daysSimulated = 1000,
            transactionsPosted = posted,
            invariantResult = soakLedger.verifyInvariant()
        )
    }
}
