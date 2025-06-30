package com.alex.remihub.fieldwatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

class FieldWatchViewModel : ViewModel() {

    private val service = RetrofitClient.fieldWatchService

    private val _watches = MutableStateFlow<List<FieldWatchEntry>>(emptyList())
    val watches: StateFlow<List<FieldWatchEntry>> = _watches

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        loadWatches()
    }

    fun loadWatches() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                _watches.value = service.getUpcomingWatches()
            } catch (e: Exception) {
                _error.value = "Failed to load field watches"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun addWatch(fieldName: String, targetDate: LocalDate) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                service.addFieldWatch(
                    AddFieldWatchRequest(
                        field_name = fieldName,
                        target_date = targetDate.toString() // ISO format
                    )
                )
                loadWatches()
            } catch (e: Exception) {
                _error.value = "Failed to add field watch"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteWatch(id: Int) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                service.deleteFieldWatch(id)
                loadWatches()
            } catch (e: Exception) {
                _error.value = "Failed to delete field watch"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
