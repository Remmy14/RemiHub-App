package com.alex.remihub.fieldwatch

import java.time.LocalDate

data class FieldWatchEntry(
    val id: Int,
    val field_name: String,
    val target_date: String,
    val last_known_status: String? = null
)