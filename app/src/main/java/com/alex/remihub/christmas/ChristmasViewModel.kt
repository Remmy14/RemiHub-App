package com.alex.remihub.christmas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.alex.remihub.settings.EnrolledUser

data class ChristmasState(
    val years: List<ChristmasYear> = emptyList(), val year: Int? = null,
    val dashboard: ChristmasDashboard? = null, val comparison: ChristmasComparison? = null,
    val gifts: List<ChristmasGift> = emptyList(), val shopping: List<ChristmasGift> = emptyList(),
    val purchaserMembers: List<EnrolledUser> = emptyList(),
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null
)

private data class ChristmasSnapshot(
    val dashboard: ChristmasDashboard, val comparison: ChristmasComparison,
    val gifts: List<ChristmasGift>, val shopping: List<ChristmasGift>
)

internal fun mayApplyPurchaserMembers(
    requestedUserId: String, requestedGeneration: Int,
    currentUserId: String?, currentGeneration: Int, isAdmin: Boolean
): Boolean = isAdmin && requestedUserId == currentUserId && requestedGeneration == currentGeneration

class ChristmasViewModel(private val repo: ChristmasRepository = ChristmasRepository()) : ViewModel() {
    private val mutable = MutableStateFlow(ChristmasState())
    val state = mutable.asStateFlow()
    private var revision = 0
    private var accountId: String? = null
    private var adminAccess = false
    private var accessGeneration = 0

    fun start(userId: String, isAdmin: Boolean) {
        if (accountId == userId && adminAccess == isAdmin) return
        accountId = userId
        adminAccess = isAdmin
        accessGeneration++
        revision++
        mutable.value = ChristmasState()
        loadYears()
        if (isAdmin) loadPurchaserMembers(userId, accessGeneration)
    }

    private fun loadPurchaserMembers(userId: String, expectedGeneration: Int) = viewModelScope.launch {
        try {
            val members = repo.purchaserMembers()
            if (mayApplyPurchaserMembers(userId, expectedGeneration, accountId, accessGeneration, adminAccess)) {
                mutable.update { it.copy(purchaserMembers = members) }
            }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { /* Me and Unassigned remain available. */ }
    }

    fun clear() {
        accountId = null
        adminAccess = false
        accessGeneration++
        revision++
        mutable.value = ChristmasState()
    }

    fun loadYears() = viewModelScope.launch {
        val expected = revision
        mutable.update { it.copy(loading = true, error = null) }
        try {
            val years = repo.years()
            if (expected != revision) return@launch
            val selected = mutable.value.year?.takeIf { current -> years.any { it.year == current } }
                ?: years.firstOrNull { it.year == java.time.LocalDate.now().year }?.year
                ?: years.firstOrNull()?.year
            mutable.update { it.copy(years = years, year = selected, loading = false) }
            if (selected != null) refresh()
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { if (expected == revision) mutable.update { it.copy(loading = false, error = repo.message(error)) } }
    }

    fun selectYear(year: Int) {
        if (year == mutable.value.year) return
        revision++
        mutable.update { it.copy(year = year, dashboard = null, comparison = null, gifts = emptyList(), shopping = emptyList()) }
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        val year = mutable.value.year ?: return@launch
        val expected = ++revision
        mutable.update { it.copy(loading = true, error = null) }
        try {
            val data = coroutineScope {
                val dashboard = async { repo.dashboard(year) }
                val comparison = async { repo.comparison(year) }
                val gifts = async { repo.gifts(year) }
                val shopping = async { repo.shopping(year) }
                ChristmasSnapshot(dashboard.await(), comparison.await(), gifts.await(), shopping.await())
            }
            if (expected == revision) mutable.update { it.copy(
                dashboard = data.dashboard, comparison = data.comparison,
                gifts = data.gifts, shopping = data.shopping,
                loading = false, error = null
            ) }
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { if (expected == revision) mutable.update { it.copy(loading = false, error = repo.message(error)) } }
    }

    fun createYear(year: Int, copyFrom: Int?, onSaved: () -> Unit) = viewModelScope.launch {
        if (mutable.value.busy) return@launch
        val user = accountId
        mutable.update { it.copy(busy = true, error = null) }
        try {
            repo.createYear(year, copyFrom)
            if (user != accountId) return@launch
            revision++
            mutable.update { it.copy(year = year, busy = false, dashboard = null, comparison = null, gifts = emptyList(), shopping = emptyList()) }
            onSaved()
            loadYears()
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { if (user == accountId) mutable.update { it.copy(busy = false, error = repo.message(error)) } }
    }

    fun mutate(action: suspend (ChristmasRepository, Int) -> Unit, onSaved: () -> Unit = {}) = viewModelScope.launch {
        val year = mutable.value.year ?: return@launch
        if (mutable.value.busy) return@launch
        val user = accountId
        mutable.update { it.copy(busy = true, error = null) }
        try {
            action(repo, year)
            if (user != accountId) return@launch
            mutable.update { it.copy(busy = false) }
            onSaved()
            refresh()
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { if (user == accountId) mutable.update { it.copy(busy = false, error = repo.message(error)) } }
    }
}
