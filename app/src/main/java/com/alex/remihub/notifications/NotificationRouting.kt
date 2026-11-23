package com.alex.remihub.notifications

object NotificationRouting {
    const val ExtraFitnessInitialTab = "com.alex.remihub.extra.FITNESS_INITIAL_TAB"
    const val ExtraFinanceHealth = "com.alex.remihub.extra.FINANCE_HEALTH"
    const val FitnessWeightTab = "weight"

    fun fitnessInitialTabForPayload(data: Map<String, String>): String? {
        val type = data["type"]
        val destination = data["destination"]
        return if (type == "fitness_weight_reminder" || destination == "fitness_weight") {
            FitnessWeightTab
        } else {
            null
        }
    }

    fun isFinanceHealthPayload(data: Map<String, String>): Boolean =
        data["type"] == "finance_health_reminder" && data["destination"] == "finance"
}
