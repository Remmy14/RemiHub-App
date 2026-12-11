package com.alex.remihub.drinktracker

data class TrackerEnvelope<T>(val success: Boolean, val data: T)
data class TrackerPage<T>(val items: List<T>, val total: Int, val limit: Int, val offset: Int)
data class Drink(
    val id: String, val name: String, val brand: String?, val drink_type: String?, val abv: String?,
    val ingredients: List<String>, val mixers: List<String>, val notes: String?, val archived_at: String?
)
data class DrinkSnapshot(
    val name: String, val brand: String?, val drink_type: String?, val abv: String?,
    val ingredients: List<String>, val mixers: List<String>, val notes: String?
)
data class Consumption(
    val id: String, val drink_id: String, val consumed_at: String, val quantity: String,
    val quantity_unit: String, val notes: String?, val drink_snapshot: DrinkSnapshot,
    val reaction_state: String, val reaction_count: Int
)
data class Symptom(val id: String, val name: String)
data class Reaction(
    val id: String, val occurred_at: String, val severity: Int, val onset_at: String?,
    val duration_minutes: Int?, val body_areas: List<String>, val treatment: String?,
    val notes: String?, val symptom_ids: List<String>, val consumption_ids: List<String>
)
data class ReactionPhoto(
    val id: String, val reaction_id: String, val original_filename: String,
    val original_url: String, val thumbnail_url: String
)
data class TrackerSummary(
    val start_date: String, val end_date: String, val drink_count: Int, val drinking_days: Int,
    val reaction_count: Int, val drinks_with_reaction: Int, val explicit_no_reaction_count: Int,
    val not_recorded_count: Int, val average_recorded_severity: Double?, val maximum_recorded_severity: Int?
)

sealed interface JournalEntry {
    val id: String
    val time: String
    data class DrinkEntry(val value: Consumption) : JournalEntry {
        override val id = value.id
        override val time = value.consumed_at
    }
    data class ReactionEntry(val value: Reaction) : JournalEntry {
        override val id = value.id
        override val time = value.occurred_at
    }
}

fun journalEntries(consumptions: List<Consumption>, reactions: List<Reaction>): List<JournalEntry> =
    buildList<JournalEntry> {
        addAll(consumptions.map { JournalEntry.DrinkEntry(it) })
        addAll(reactions.map { JournalEntry.ReactionEntry(it) })
    }
        .sortedWith(compareByDescending<JournalEntry> { java.time.OffsetDateTime.parse(it.time).toInstant() }.thenByDescending { it.id })
