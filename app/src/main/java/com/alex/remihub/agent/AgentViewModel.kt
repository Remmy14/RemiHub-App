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
    val requestedCardId: String? = null,
    val cardsStale: Boolean = false,
    val cardStale: Boolean = false,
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
        _uiState.value = _uiState.value.copy(requestedCardId = cardId)
        viewModelScope.launch {
            loadCardInternal(cardId, silent = false)
        }
    }

    fun clearSelection() {
        selectedCardId = null
        _uiState.value = _uiState.value.copy(selectedCard = null, requestedCardId = null, cardStale = false, errorMessage = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun createCard(title: String, description: String, images: List<AgentSelectedImage> = emptyList(),
                   onSuccess: () -> Unit = {}) {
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
                    ), images
                ).also { onSuccess() }
            }
        }
    }

    fun sendFollowUp(content: String, images: List<AgentSelectedImage> = emptyList(), onSuccess: () -> Unit = {}) {
        val card = _uiState.value.selectedCard ?: return
        if (!_uiState.value.canActOnCard()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Refresh the card before sending a follow-up.")
            return
        }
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
            mutate(action = AgentActions.ADD_FOLLOW_UP, cardId = card.id) {
                repository.addFollowUp(
                    cardId = card.id,
                    request = AgentMessageCreateRequest(
                        content = cleanContent,
                        clientMessageId = UUID.randomUUID().toString()
                    ), images
                ).also { onSuccess() }
            }
        }
    }

    fun performAction(action: String, notes: String?, findingIndexes: List<Int>? = null,
                      images: List<AgentSelectedImage> = emptyList(), onSuccess: () -> Unit = {}) {
        val card = _uiState.value.selectedCard ?: return
        if (!_uiState.value.canActOnCard()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Refresh the card before taking another action.")
            return
        }
        if (action !in card.allowedActions) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "That action is no longer available. Refresh the card and try again."
            )
            return
        }
        if (action == AgentActions.RETURN_TO_IMPLEMENTATION && notes.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Correction instructions are required.")
            return
        }
        if (images.isNotEmpty() && notes.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Instructions or notes are required with images.")
            return
        }

        viewModelScope.launch {
            mutate(action = action, cardId = card.id) {
                repository.performAction(card, action, notes, findingIndexes, images).also { onSuccess() }
            }
        }
    }

    private suspend fun mutate(
        action: String,
        cardId: String? = null,
        operation: suspend () -> AgentCardDetail
    ) {
        _uiState.value = _uiState.value.copy(
            actionInProgress = action,
            errorMessage = null
        )
        try {
            val updatedCard = operation()
            selectedCardId = updatedCard.id
            _uiState.value = _uiState.value.copy(selectedCard = updatedCard, cardStale = false)
            refreshCardsInternal(silent = true)
        } catch (throwable: Throwable) {
            val failedCardId = cardId?.takeIf { it == selectedCardId }
            _uiState.value = _uiState.value.copy(
                errorMessage = repository.userMessage(throwable),
                cardStale = failedCardId != null || _uiState.value.cardStale
            )
            // A rejected action may have raced a newer review candidate or deployment run.
            // Keep controls disabled until the server supplies fresh allowed actions and IDs.
            failedCardId?.let { loadCardInternal(it, silent = true) }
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
            _uiState.value = _uiState.value.copy(cards = cards, cardsStale = false)
        } catch (throwable: Throwable) {
            _uiState.value = _uiState.value.copy(cardsStale = true)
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
                _uiState.value = _uiState.value.copy(selectedCard = card, cardStale = false)
            }
        } catch (throwable: Throwable) {
            if (selectedCardId == cardId) {
                _uiState.value = _uiState.value.copy(cardStale = true)
            }
            if (!silent && selectedCardId == cardId) {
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
