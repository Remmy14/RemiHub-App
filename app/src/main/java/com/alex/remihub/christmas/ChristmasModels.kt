package com.alex.remihub.christmas

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import com.alex.remihub.settings.EnrolledUser

fun purchaserLabel(id: String?, currentUserId: String, members: List<EnrolledUser>): String = when {
    id.isNullOrBlank() -> "Unassigned"
    members.any { it.id == id } -> members.first { it.id == id }.let { it.displayName?.takeIf(String::isNotBlank) ?: it.email }
    id == currentUserId -> "Me"
    else -> "Saved purchaser (name unavailable)"
}

fun purchaserChoices(currentUserId: String, savedId: String?, members: List<EnrolledUser>): List<String> =
    (listOf("", currentUserId) + members.map { it.id } + listOfNotNull(savedId?.takeIf(String::isNotBlank))).distinct()

data class ChristmasEnvelope<T>(val success: Boolean, val data: T)
data class ChristmasYear(val year: Int)
data class ChristmasSummary(
    val budget: String = "0", @SerializedName("actual_spending") val actualSpending: String = "0",
    @SerializedName("projected_spending") val projectedSpending: String = "0",
    @SerializedName("remaining_actual") val remainingActual: String = "0",
    @SerializedName("remaining_projected") val remainingProjected: String = "0",
    @SerializedName("over_budget_actual") val overBudgetActual: Boolean = false,
    @SerializedName("over_budget_projected") val overBudgetProjected: Boolean = false,
    @SerializedName("gift_count") val giftCount: Int = 0,
    @SerializedName("unpriced_gift_count") val unpricedGiftCount: Int = 0,
    @SerializedName("missing_actual_count") val missingActualCount: Int = 0,
    @SerializedName("status_counts") val statusCounts: Map<String, Int> = emptyMap()
)
data class ChristmasSection(
    val id: String, val name: String, val budget: String,
    @SerializedName("recipient_id") val recipientId: String,
    @SerializedName("sort_order") val sortOrder: Int = 0,
    val summary: ChristmasSummary = ChristmasSummary()
)
data class ChristmasRecipient(
    val id: String, val name: String, @SerializedName("is_child") val isChild: Boolean,
    @SerializedName("is_complete") val isComplete: Boolean,
    @SerializedName("sort_order") val sortOrder: Int = 0,
    val summary: ChristmasSummary = ChristmasSummary(),
    val sections: List<ChristmasSection> = emptyList()
)
data class ChristmasGift(
    val id: String, val name: String, val status: String,
    @SerializedName("recipient_id") val recipientId: String,
    @SerializedName("section_id") val sectionId: String,
    @SerializedName("estimated_cost") val estimatedCost: String?,
    @SerializedName("actual_cost") val actualCost: String?,
    @SerializedName("product_link") val productLink: String?,
    val retailer: String?, val notes: String?,
    @SerializedName("hiding_location") val hidingLocation: String?,
    @SerializedName("purchased_by_user_id") val purchasedByUserId: String?,
    @SerializedName("recipient_name") val recipientName: String? = null,
    @SerializedName("giver_name") val giverName: String? = null
)
data class ChristmasNamedSummary(val name: String, val summary: ChristmasSummary)
data class ChristmasDashboard(
    val year: Int, val summary: ChristmasSummary,
    val recipients: List<ChristmasRecipient>,
    @SerializedName("giver_totals") val giverTotals: List<ChristmasNamedSummary>
)
data class ChristmasComparison(
    val year: Int, val children: List<ChristmasRecipient>,
    @SerializedName("giver_totals") val giverTotals: List<ChristmasNamedSummary>
)

val giftStatuses = listOf("Idea", "Purchased", "Delivered", "Wrapped")
fun statusLabel(status: String) = when (status) {
    "Idea" -> "To purchase"; "Purchased" -> "Awaiting delivery"
    "Delivered" -> "Awaiting wrapping"; "Wrapped" -> "Wrapped"; else -> status
}
fun money(value: String?): String = value?.toBigDecimalOrNull()?.let {
    NumberFormat.getCurrencyInstance(Locale.US).format(it)
} ?: "Price missing"
fun validMoney(value: String): Boolean = value.isBlank() || runCatching {
    val number = BigDecimal(value)
    number.signum() >= 0 && number.scale() <= 2 && number.precision() <= 12
}.getOrDefault(false)
fun safeProductUrl(value: String?): String? = value?.trim()?.takeIf {
    runCatching { val uri = java.net.URI(it); (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrBlank() }.getOrDefault(false)
}
fun sharedProductUrl(text: String?): String? = text?.let {
    Regex("https?://[^\\s<>]+", RegexOption.IGNORE_CASE).findAll(it).firstNotNullOfOrNull { match ->
        safeProductUrl(match.value.trimEnd('.', ',', ')', ']', '!', '?'))
    }
}
fun filterShopping(gifts: List<ChristmasGift>, search: String, recipientId: String, giver: String, status: String): List<ChristmasGift> {
    val query = search.trim().lowercase(Locale.ROOT)
    return gifts.filter { gift ->
        (recipientId.isEmpty() || gift.recipientId == recipientId) &&
            (giver.isEmpty() || gift.giverName == giver) &&
            (status.isEmpty() || gift.status == status) &&
            (query.isEmpty() || listOf(gift.name, gift.recipientName, gift.giverName, gift.retailer).any { it?.lowercase(Locale.ROOT)?.contains(query) == true })
    }
}
