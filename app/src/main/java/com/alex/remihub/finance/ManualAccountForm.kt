package com.alex.remihub.finance

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal val manualAssetCategories = listOf(
    "cash", "brokerage", "retirement", "hsa", "education", "home", "vehicle", "other"
)

data class ManualAccountDraft(
    val name: String = "",
    val classification: String = "asset",
    val assetCategory: String = "retirement",
    val currentBalance: String = "",
    val asOfDate: String = LocalDate.now().toString(),
    val includeInNetWorth: Boolean = true,
    val notes: String = "",
    val active: Boolean = true
) {
    fun errors(today: LocalDate = LocalDate.now()): Map<String, String> = buildMap {
        if (name.isEmpty() || name != name.trim() || name.length > 200) {
            put("name", "Enter a name of 1–200 characters without outer spaces.")
        }
        if (classification !in listOf("asset", "liability") ||
            (classification == "liability" && assetCategory != "liability") ||
            (classification == "asset" && assetCategory !in manualAssetCategories)
        ) {
            put("assetCategory", "Choose a category that matches the account type.")
        }
        if (!Regex("^[0-9]+(?:\\.[0-9]{1,2})?$").matches(currentBalance) ||
            currentBalance.toBigDecimalOrNull()?.let { it < BigDecimal.ZERO } != false
        ) {
            put("currentBalance", "Enter a nonnegative amount with at most two decimal places.")
        }
        val date = try {
            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(asOfDate)) null
            else LocalDate.parse(asOfDate)
        } catch (_: DateTimeParseException) {
            null
        }
        if (date == null || date > today) {
            put("asOfDate", "Use a valid YYYY-MM-DD date no later than today.")
        }
        if (notes.length > 2000) put("notes", "Notes must be at most 2,000 characters.")
    }

    fun createRequest() = ManualAccountCreateRequest(
        name = name,
        classification = classification,
        assetCategory = assetCategory,
        currentBalance = currentBalance,
        asOfDate = asOfDate,
        includeInNetWorth = includeInNetWorth,
        notes = notes.ifEmpty { null }
    )

    fun patch(original: ManualAccount): JsonObject = JsonObject().apply {
        if (name != original.name) addProperty("name", name)
        if (classification != original.classification || assetCategory != original.assetCategory) {
            addProperty("classification", classification)
            addProperty("asset_category", assetCategory)
        }
        if (currentBalance.toBigDecimalOrNull() != original.currentBalance.toBigDecimalOrNull()) {
            addProperty("current_balance", currentBalance)
        }
        if (asOfDate != original.asOfDate) addProperty("as_of_date", asOfDate)
        if (includeInNetWorth != original.includeInNetWorth) {
            addProperty("include_in_net_worth", includeInNetWorth)
        }
        if (notes.ifEmpty { null } != original.notes) {
            if (notes.isEmpty()) add("notes", JsonNull.INSTANCE) else addProperty("notes", notes)
        }
        if (active != original.active) addProperty("active", active)
    }

    companion object {
        fun from(account: ManualAccount) = ManualAccountDraft(
            name = account.name,
            classification = account.classification,
            assetCategory = account.assetCategory,
            currentBalance = account.currentBalance,
            asOfDate = account.asOfDate,
            includeInNetWorth = account.includeInNetWorth,
            notes = account.notes.orEmpty(),
            active = account.active
        )
    }
}
