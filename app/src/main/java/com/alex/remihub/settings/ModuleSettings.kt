package com.alex.remihub.settings

data class ModuleConfig(
    val route: String,
    val title: String,
    val imageRes: Int,
    val defaultOrder: Int,
    val visible: Boolean = true
)

data class ModuleSettings(
    val route: String,
    val visible: Boolean,
    val sortOrder: Int
)