package com.alex.remihub.humidor

import java.math.BigDecimal

internal data class RatingCategory(val key: String, val label: String, val weight: Int,
    val guidance: String)

internal val ratingCategories = listOf(
    RatingCategory("appearance", "Appearance", 10, "Wrapper color, sheen, veins, uniformity and visual appeal"),
    RatingCategory("construction", "Construction", 10, "Firmness, soft spots, seams, cap and integrity"),
    RatingCategory("draw", "Draw", 15, "Resistance, airflow and smoke production"),
    RatingCategory("burn", "Burn", 15, "Evenness, ash retention, touch-ups and relights"),
    RatingCategory("flavor", "Flavor", 30, "Taste, richness, complexity, smoothness and finish"),
    RatingCategory("overall_experience", "Overall Experience", 20, "Enjoyment and satisfaction")
)

// Half-step units keep every displayed contribution exact, including quarter points.
internal fun contributionCents(halfSteps: Int, weight: Int): Int = halfSteps * weight * 5
internal fun scoreCents(halfSteps: List<Int?>): Int = halfSteps.mapIndexed { index, value ->
    value?.let { contributionCents(it, ratingCategories[index].weight) } ?: 0
}.sum()
internal fun validRatings(halfSteps: List<Int?>): Boolean =
    halfSteps.size == ratingCategories.size && halfSteps.all { it != null && it in 0..20 }

internal fun centsText(cents: Int): String = when (val fraction = cents % 100) {
    0 -> "${cents / 100}"
    50 -> "${cents / 100}.5"
    else -> "${cents / 100}.${fraction.toString().padStart(2, '0')}"
}
internal fun scoreText(score: Double): String = BigDecimal.valueOf(score)
    .stripTrailingZeros().toPlainString()

internal fun smokeRating(smoke: Smoke, key: String): Double? = when (key) {
    "appearance" -> smoke.appearance
    "construction" -> smoke.construction
    "draw" -> smoke.draw
    "burn" -> smoke.burn
    "flavor" -> smoke.flavor
    "overall_experience" -> smoke.overall_experience
    else -> null
}
internal fun hasBreakdown(smoke: Smoke): Boolean = ratingCategories.all { smokeRating(smoke, it.key) != null }
