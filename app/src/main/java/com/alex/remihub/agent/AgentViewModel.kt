package com.alex.remihub.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private const val POLL_INTERVAL_MILLIS = 5_000L

data class AgentUiState(
    val cards: List<AgentCardSummary> = emptyList(),
    val selectedCard: AgentCardDetail? = null,
    val includeClosed: Boolean = false,
    val isLoadingCards: Boolean = false,
    val isLoadingCard: Boolean = false,
    val actionInProgress: String? = null,
    val errorMessage: String? = null
)

class AgentViewModel : ViewModel() {
    private val repository = AgentRepository()
    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()
    private var selectedCardId: String? = null

    init {
        refreshCards()
        viewModelScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MILLIS)
                if (_uiState.value.actionInProgress == null) {
                    refreshCardsInternal(silent = true)
                    selectedCardId?.let { cardId ->
                        loadCardInternal(cardId, silent = true)
                    }
                }
            }
        }
    }

    fun refreshCards() {
        viewModelScope.launch {
            refreshCardsInternal(silent = false)
        }
    }

    fun setIncludeClosed(includeClosed: Boolean) {
        if (_uiState.value.includeClosed == includeClosed) {
            return
        }
        _uiState.value = _uiState.value.copy(includeClosed = includeClosed)
        refreshCards()
    }

    fun selectCard(cardId: String) {
        selectedCardId = cardId
        viewModelScope.launch {
            loadCardInternal(cardId, silent = false)
        }
    }

    fun clearSelection() {
        selectedCardId = null
        _uiState.value = _uiState.value.copy(selectedCard = null, errorMessage = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun createCard(title: String, description: String) {
        val cleanTitle = title.trim()
        val cleanDescription = description.trim()
        if (cleanTitle.isBlank() || cleanDescription.isBlank()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "A title and description are required."
            )
            return
        }

        viewModelScope.launch {
            mutate(action = "create") {
                repository.createCard(
                    AgentCardCreateRequest(
                        title = cleanTitle,
                        description = cleanDescription,
                        clientMessageId = UUID.randomUUID().toString()
                    )
                )
            }
        }
    }

    fun sendFollowUp(content: String) {
        val card = _uiState.value.selectedCard ?: return
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Follow-up text is required.")
            return
        }
        if (AgentActions.ADD_FOLLOW_UP !in card.allowedActions) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "This card is not accepting follow-up messages right now."
            )
            return
        }

        viewModelScope.launch {
            mutate(action = AgentActions.ADD_FOLLOW_UP) {
                repository.addFollowUp(
                    cardId = card.id,
                    request = AgentMessageCreateRequest(
                        content = cleanContent,
                        clientMessageId = UUID.randomUUID().toString()
                    )
                )
            }
        }
    }

    fun performAction(action: String, notes: String?) {
        val card = _uiState.value.selectedCard ?: return
        if (action !in card.allowedActions) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "That action is no longer available. Refresh the card and try again."
            )
            return
        }

        viewModelScope.launch {
            mutate(action = action) {
                repository.performAction(card.id, action, notes)
            }
        }
    }

    private suspend fun mutate(
        action: String,
        operation: suspend () -> AgentCardDetail
    ) {
        _uiState.value = _uiState.value.copy(
            actionInProgress = action,
            errorMessage = null
        )
        try {
            val updatedCard = operation()
            selectedCardId = updatedCard.id
            _uiState.value = _uiState.value.copy(selectedCard = updatedCard)
            refreshCardsInternal(silent = true)
        } catch (throwable: Throwable) {
            _uiState.value = _uiState.value.copy(
                errorMessage = repository.userMessage(throwable)
            )
        } finally {
            _uiState.value = _uiState.value.copy(actionInProgress = null)
        }
    }

    private suspend fun refreshCardsInternal(silent: Boolean) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(
                isLoadingCards = true,
                errorMessage = null
            )
        }
        try {
            val cards = repository.listCards(_uiState.value.includeClosed)
            _uiState.value = _uiState.value.copy(cards = cards)
        } catch (throwable: Throwable) {
            if (!silent) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = repository.userMessage(throwable)
                )
            }
        } finally {
            if (!silent) {
                _uiState.value = _uiState.value.copy(isLoadingCards = false)
            }
        }
    }

    private suspend fun loadCardInternal(cardId: String, silent: Boolean) {
        if (!silent) {
            _uiState.value = _uiState.value.copy(
                isLoadingCard = true,
                errorMessage = null
            )
        }
        try {
            val card = repository.getCard(cardId)
            if (selectedCardId == cardId) {
                _uiState.value = _uiState.value.copy(selectedCard = card)
            }
        } catch (throwable: Throwable) {
            if (!silent) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = repository.userMessage(throwable)
                )
            }
        } finally {
            if (!silent) {
                _uiState.value = _uiState.value.copy(isLoadingCard = false)
            }
        }
    }
}
