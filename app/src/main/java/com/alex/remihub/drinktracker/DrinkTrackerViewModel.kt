package com.alex.remihub.drinktracker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TrackerState(
    val start: LocalDate = LocalDate.now().minusDays(29), val end: LocalDate = LocalDate.now(),
    val drinks: List<Drink> = emptyList(), val consumptions: List<Consumption> = emptyList(),
    val reactions: List<Reaction> = emptyList(), val symptoms: List<Symptom> = emptyList(),
    val summary: TrackerSummary? = null, val loading: Boolean = false, val saving: Boolean = false,
    val error: String? = null
)

class DrinkTrackerViewModel(private val repo: DrinkTrackerRepository = DrinkTrackerRepository()) : ViewModel() {
    var state by mutableStateOf(TrackerState())
        private set

    init { refresh() }

    fun setRange(start: LocalDate, end: LocalDate) {
        if (end < start || end.isAfter(start.plusDays(3660))) {
            state = state.copy(error = "Choose a valid period of at most ten years")
            return
        }
        state = state.copy(start = start, end = end)
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        val start = state.start
        val end = state.end
        state = state.copy(loading = true, error = null)
        try {
            val drinks = repo.drinks()
            val consumptions = repo.consumptions(start, end)
            val reactions = repo.reactions(start, end)
            val symptoms = repo.symptoms()
            val summary = repo.summary(start, end)
            if (start == state.start && end == state.end) state = state.copy(
                drinks = drinks, consumptions = consumptions, reactions = reactions,
                symptoms = symptoms, summary = summary, loading = false
            )
        } catch (error: Exception) {
            if (start == state.start && end == state.end) state = state.copy(loading = false, error = repo.message(error))
        }
    }

    fun clearError() { state = state.copy(error = null) }

    fun run(action: suspend DrinkTrackerRepository.() -> Unit, onSuccess: () -> Unit = {}) = viewModelScope.launch {
        state = state.copy(saving = true, error = null)
        try {
            repo.action()
            onSuccess()
            state = state.copy(saving = false)
            refresh()
        } catch (error: Exception) {
            state = state.copy(saving = false, error = repo.message(error))
        }
    }

    fun saveDrink(id: String?, body: JsonObject, onSuccess: (Drink) -> Unit) = viewModelScope.launch {
        state = state.copy(saving = true, error = null)
        try {
            val drink = repo.saveDrink(id, body)
            state = state.copy(saving = false, drinks = (state.drinks.filterNot { it.id == drink.id } + drink).sortedBy { it.name.lowercase() })
            onSuccess(drink)
        } catch (error: Exception) { state = state.copy(saving = false, error = repo.message(error)) }
    }

    fun saveConsumption(id: String?, body: JsonObject, onSuccess: () -> Unit) = run({ saveConsumption(id, body) }, onSuccess)
    fun saveReaction(id: String?, body: JsonObject, onSuccess: (Reaction) -> Unit) = viewModelScope.launch {
        state = state.copy(saving = true, error = null)
        try {
            val reaction = repo.saveReaction(id, body)
            state = state.copy(saving = false)
            onSuccess(reaction)
            refresh()
        } catch (error: Exception) { state = state.copy(saving = false, error = repo.message(error)) }
    }

    fun addSymptom(name: String, onSuccess: (Symptom) -> Unit) = viewModelScope.launch {
        try {
            val symptom = repo.createSymptom(name)
            state = state.copy(symptoms = (state.symptoms + symptom).sortedBy { it.name.lowercase() }, error = null)
            onSuccess(symptom)
        } catch (error: Exception) { state = state.copy(error = repo.message(error)) }
    }

    fun findConsumptions(date: LocalDate, offset: Int, onSuccess: (TrackerPage<Consumption>) -> Unit) = viewModelScope.launch {
        try { onSuccess(repo.consumptionsOn(date, offset)); clearError() }
        catch (error: Exception) { state = state.copy(error = repo.message(error)) }
    }

    fun linkedConsumptions(ids: List<String>, onSuccess: (List<Consumption>) -> Unit) = viewModelScope.launch {
        try { onSuccess(ids.map { repo.consumption(it) }) }
        catch (error: Exception) { state = state.copy(error = repo.message(error)) }
    }

    fun photos(id: String, onSuccess: (List<ReactionPhoto>) -> Unit) = viewModelScope.launch {
        try { onSuccess(repo.photos(id)) }
        catch (error: Exception) { state = state.copy(error = repo.message(error)) }
    }

    fun repository() = repo
}
