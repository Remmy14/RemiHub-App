package com.alex.remihub.autologin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AutoLoginViewModel : ViewModel() {

    private val service = RetrofitClient.autoLoginService

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _lastResponse = MutableStateFlow<AutoLoginResponse?>(null)
    val lastResponse: StateFlow<AutoLoginResponse?> = _lastResponse.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun submit(network: String, code: String, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _error.value = null

            try {
                val response = service.submitAutoLogin(
                    AutoLoginRequest(
                        network = network.lowercase().trim(),
                        code = code.uppercase().trim()
                    )
                )

                _lastResponse.value = response

                val message = if (response.success) {
                    "Authenticated in ${"%.1f".format(response.elapsed_sec)}s"
                } else {
                    response.message
                }

                onComplete(response.success, message)
            } catch (e: Exception) {
                val errorMessage = e.message ?: "Request failed"
                _error.value = errorMessage
                onComplete(false, errorMessage)
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun clearResult() {
        _lastResponse.value = null
        _error.value = null
    }
}