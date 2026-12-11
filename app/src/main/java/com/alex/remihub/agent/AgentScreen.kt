package com.alex.remihub.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AgentScreen(
    viewModel: AgentViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val selectedCard = state.selectedCard
    val backlogViewModel: AgentBacklogViewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "agent-backlog")
    val backlogState by backlogViewModel.uiState.collectAsState()
    var section by rememberSaveable { mutableStateOf("cards") }
    var pendingSection by remember { mutableStateOf<String?>(null) }
    var usageCardId by rememberSaveable { mutableStateOf<String?>(null) }

    fun changeSection(next: String) {
        if (backlogState.busy) return
        if (section == "backlog" && next != "backlog" && backlogState.dirty) pendingSection = next
        else section = next
    }

    if (usageCardId != null) {
        BackHandler { usageCardId = null }
        Column {
            TextButton(onClick = { usageCardId = null }) { Text("‹ Cards") }
            CodexUsageScreen(cardId = usageCardId, viewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "agent-usage-${usageCardId ?: "all"}"))
        }
    } else if (selectedCard != null) {
        BackHandler(onBack = viewModel::clearSelection)
        AgentCardDetailScreen(
            state = state,
            card = selectedCard,
            onBack = viewModel::clearSelection,
            onRefresh = { viewModel.selectCard(selectedCard.id) },
            onSendFollowUp = viewModel::sendFollowUp,
            onPerformAction = viewModel::performAction,
            onClearError = viewModel::clearError,
            onUsage = { usageCardId = selectedCard.id }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("cards" to "Cards", "backlog" to "Backlog", "usage" to "Codex Usage", "statistics" to "Statistics").forEach { (id, label) ->
                    FilterChip(selected = section == id, onClick = { changeSection(id) }, label = { Text(label) })
                }
            }
            when (section) {
                "backlog" -> AgentBacklogScreen(
                    viewModel = backlogViewModel,
                    onOpenCard = { cardId ->
                        section = "cards"
                        viewModel.refreshCards()
                        viewModel.selectCard(cardId)
                    }
                )
                "usage" -> CodexUsageScreen(viewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "agent-usage-all"))
                "statistics" -> AgentStatisticsScreen()
                else -> AgentCardListScreen(
                    state = state,
                    onRefresh = viewModel::refreshCards,
                    onIncludeClosedChange = viewModel::setIncludeClosed,
                    onSelectCard = viewModel::selectCard,
                    onCreateCard = viewModel::createCard,
                    onClearError = viewModel::clearError
                )
            }
        }
    }

    pendingSection?.let { destination: String ->
        AlertDialog(
            onDismissRequest = { pendingSection = null },
            title = { Text("Discard changes?") },
            text = { Text("Discard unsaved backlog changes?") },
            confirmButton = { TextButton(onClick = {
                backlogViewModel.closeEditor()
                section = destination
                pendingSection = null
            }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { pendingSection = null }) { Text("Keep editing") } }
        )
    }
}

@Composable
private fun AgentCardListScreen(
    state: AgentUiState,
    onRefresh: () -> Unit,
    onIncludeClosedChange: (Boolean) -> Unit,
    onSelectCard: (String) -> Unit,
    onCreateCard: (String, String, List<AgentSelectedImage>, () -> Unit) -> Unit,
    onClearError: () -> Unit
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Agent",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Plan, review, and deploy RemiHub work",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }

            Button(onClick = { showCreateDialog = true }) {
                Text("New Card")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = state.includeClosed,
                    onCheckedChange = onIncludeClosedChange
                )
                Text(
                    text = "Include closed",
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            OutlinedButton(
                onClick = onRefresh,
                enabled = !state.isLoadingCards && state.actionInProgress == null
            ) {
                Text("Refresh")
            }
        }

        if (state.isLoadingCards) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.errorMessage?.let { message ->
            Spacer(modifier = Modifier.height(10.dp))
            AgentErrorCard(message = message, onDismiss = onClearError)
        }
        if (state.cardsStale) Text("Card list may be stale. Refresh to retry.", color = MaterialTheme.colorScheme.error)
        if (state.requestedCardId != null && state.isLoadingCard && state.selectedCard == null) {
            Text("Loading card details…")
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.cards.isEmpty() && state.isLoadingCards -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            state.cards.isEmpty() && state.errorMessage != null -> {
                AgentEmptySection("Agent cards are unavailable. Refresh to retry.")
            }

            state.cards.isEmpty() -> {
                EmptyAgentCards(onCreate = { showCreateDialog = true })
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.cards, key = { it.id }) { card ->
                        AgentCardSummaryRow(
                            card = card,
                            onClick = { onSelectCard(card.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateAgentCardDialog(
            onDismiss = { showCreateDialog = false },
            busy = state.actionInProgress != null,
            error = state.errorMessage,
            onCreate = { title, description, images ->
                onCreateCard(title, description, images) { showCreateDialog = false }
            }
        )
    }
}

@Composable
private fun EmptyAgentCards(onCreate: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No Agent cards",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Create a card to begin planning a RemiHub change.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onCreate) { Text("Create Card") }
            }
        }
    }
}

@Composable
private fun AgentCardSummaryRow(
    card: AgentCardSummary,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.size(8.dp))
                AgentStatusChip(status = card.status)
            }

            Text(
                text = card.description,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallInfoChip(AgentPresentation.scopeLabel(card.repositoryScope))
                SmallInfoChip("Revision ${card.revision}")
            }

            card.latestRun?.let { run ->
                Text(
                    text = "${AgentPresentation.phaseLabel(run.phase)} · " +
                        "${AgentPresentation.statusLabel(run.status)} · attempt ${run.attemptCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (run.phase == "review") {
                    val review = run.independentReview
                    Text("Review: ${review?.stringAt("decision") ?: review?.stringAt("verdict") ?: if (run.status == "failed") "Execution failed" else "Not reviewed"}",
                        style = MaterialTheme.typography.labelMedium)
                }
                run.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            card.blockedReason?.takeIf { it.isNotBlank() }?.let { reason ->
                Text(
                    text = "Blocked: $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Text(
                text = "Updated ${formatAgentTimestamp(card.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
            )
        }
    }
}

@Composable
private fun AgentCardDetailScreen(
    state: AgentUiState,
    card: AgentCardDetail,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSendFollowUp: (String, List<AgentSelectedImage>, () -> Unit) -> Unit,
    onPerformAction: (String, String?, List<Int>?, List<AgentSelectedImage>, () -> Unit) -> Unit,
    onClearError: () -> Unit,
    onUsage: () -> Unit
) {
    var pendingAction by remember(card.id) { mutableStateOf<AgentActionContext?>(null) }
    val currentAction = pendingAction
    LaunchedEffect(card.id, card.revision, card.latestRun?.id,
        AgentActionContext.from(card, AgentActions.CONTINUE_CORRECTIONS).candidateDigest) {
        if (pendingAction?.matches(card) == false) pendingAction = null
    }
    var followUp by rememberSaveable(card.id) { mutableStateOf("") }
    var followUpImages by remember(card.id) { mutableStateOf<List<AgentSelectedImage>>(emptyList()) }
    var checkingFollowUpImages by remember(card.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val cardReady = state.canActOnCard()
    val availableActions = if (cardReady) card.allowedActions.filter { it != AgentActions.ADD_FOLLOW_UP } else emptyList()
    val canSendFollowUp = cardReady && AgentActions.ADD_FOLLOW_UP in card.allowedActions

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) { Text("‹ Cards") }
            OutlinedButton(
                onClick = onRefresh,
                enabled = !state.isLoadingCard && state.actionInProgress == null
            ) {
                Text("Refresh")
            }
        }

        if (card.messages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = {
                    scrollScope.launch {
                        // Header, optional error, and conversation title precede the messages.
                        val latestMessageIndex = 1 +
                            (if (state.errorMessage != null) 1 else 0) +
                            card.messages.size
                        listState.animateScrollToItem(latestMessageIndex)
                    }
                }) {
                    Text("See latest message")
                }
            }
        }

        if (state.isLoadingCard || state.actionInProgress != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (state.cardStale) Text("Card details may be stale. Refresh before taking action.", color = MaterialTheme.colorScheme.error)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AgentCardHeader(card = card)
            }
            item { OutlinedButton(onClick = onUsage, modifier = Modifier.fillMaxWidth()) { Text("Card Codex Usage") } }

            state.errorMessage?.let { message ->
                item { AgentErrorCard(message = message, onDismiss = onClearError) }
            }

            item {
                AgentSectionTitle("Conversation", card.messages.size)
            }
            if (card.messages.isEmpty()) {
                item { AgentEmptySection("No messages have been recorded yet.") }
            } else {
                items(card.messages, key = { it.id }) { message ->
                    AgentMessageCard(message = message)
                }
            }

            if (canSendFollowUp) {
                item {
                    AgentFollowUpComposer(
                        value = followUp,
                        images = followUpImages,
                        enabled = state.actionInProgress == null,
                        onValueChange = { followUp = it.take(20_000) },
                        onImagesChange = { followUpImages = it },
                        onCheckingChange = { checkingFollowUpImages = it },
                        checkingImages = checkingFollowUpImages,
                        onSend = {
                            onSendFollowUp(followUp, followUpImages) {
                                followUp = ""
                                followUpImages = emptyList()
                            }
                        }
                    )
                }
            }

            if (availableActions.isNotEmpty()) {
                item {
                    AgentActionSection(
                        allowedActions = availableActions,
                        actionInProgress = state.actionInProgress,
                        onAction = { action -> pendingAction = AgentActionContext.from(card, action) }
                    )
                }
            }

            card.latestRun?.let { run ->
                item { AgentLatestRunCard(run = run) }
            }
            card.deploymentRecovery?.let { recovery -> item { AgentDeploymentRecoveryCard(recovery) } }

            item {
                AgentSectionTitle("Run History", card.runs.size)
            }
            if (card.runs.isEmpty()) {
                item { AgentEmptySection("No worker runs have been recorded yet.") }
            } else {
                items(card.runs.asReversed(), key = { it.id }) { run ->
                    AgentRunCard(run = run)
                }
            }

            if (card.approvals.isNotEmpty()) {
                item { AgentSectionTitle("Approvals", card.approvals.size) }
                items(card.approvals.asReversed(), key = { it.id }) { approval ->
                    AgentApprovalCard(approval = approval)
                }
            }

            if (card.events.isNotEmpty()) {
                item { AgentSectionTitle("Recent Events", card.events.size) }
                items(card.events.asReversed(), key = { it.id }) { event ->
                    AgentEventRow(event = event)
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    currentAction?.takeIf { it.matches(card) }?.let { context ->
        val action = context.action
        AgentActionDialog(
            action = action,
            card = card,
            onDismiss = { pendingAction = null },
            busy = state.actionInProgress != null,
            canSubmit = cardReady && action in card.allowedActions,
            refreshing = state.isLoadingCard,
            onRefresh = onRefresh,
            error = state.errorMessage,
            onConfirm = { notes, indexes, images ->
                onPerformAction(action, notes, indexes, images) { pendingAction = null }
            }
        )
    }
}

@Composable
private fun AgentCardHeader(card: AgentCardDetail) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.size(8.dp))
                AgentStatusChip(status = card.status)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallInfoChip(AgentPresentation.scopeLabel(card.repositoryScope))
                SmallInfoChip("Revision ${card.revision}")
            }

            card.blockedReason?.takeIf { it.isNotBlank() }?.let { reason ->
                Text(
                    text = "Blocked: $reason",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "Created ${formatAgentTimestamp(card.createdAt)} · " +
                    "Updated ${formatAgentTimestamp(card.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun AgentActionSection(
    allowedActions: List<String>,
    actionInProgress: String?,
    onAction: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Available Actions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            allowedActions
                .filter { it != AgentActions.ADD_FOLLOW_UP }
                .forEach { action ->
                    val destructive = AgentPresentation.isDestructiveAction(action)
                    if (destructive) {
                        OutlinedButton(
                            onClick = { onAction(action) },
                            enabled = actionInProgress == null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AgentPresentation.actionLabel(action))
                        }
                    } else {
                        Button(
                            onClick = { onAction(action) },
                            enabled = actionInProgress == null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AgentPresentation.actionLabel(action))
                        }
                    }
                }
        }
    }
}

@Composable
private fun AgentFollowUpComposer(
    value: String,
    images: List<AgentSelectedImage>,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onImagesChange: (List<AgentSelectedImage>) -> Unit,
    onCheckingChange: (Boolean) -> Unit,
    checkingImages: Boolean,
    onSend: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Send Follow-up",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                label = { Text("Message to Codex") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            AgentImagePicker(images, onImagesChange, enabled, onCheckingChange)
            Button(
                onClick = onSend,
                enabled = enabled && !checkingImages && value.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Send")
            }
        }
    }
}

@Composable
private fun AgentLatestRunCard(run: AgentLatestRun) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Latest Run",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${AgentPresentation.phaseLabel(run.phase)} · " +
                    "${AgentPresentation.statusLabel(run.status)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Revision ${run.cardRevision} · attempt ${run.attemptCount}",
                style = MaterialTheme.typography.bodySmall
            )
            run.blockedReason?.takeIf { it.isNotBlank() }?.let {
                Text("Blocked: $it", color = MaterialTheme.colorScheme.error)
            }
            run.errorMessage?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            if (run.phase == "review") {
                val review = run.independentReview
                Text("Review: ${review?.stringAt("decision") ?: review?.stringAt("verdict") ?: if (run.status == "failed") "Execution failed" else "Not reviewed"}")
            }
        }
    }
}

@Composable
private fun AgentMessageCard(message: AgentMessage) {
    val isUser = message.authorType.equals("user", ignoreCase = true)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUser) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = AgentPresentation.authorLabel(message.authorType),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatAgentTimestamp(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                )
            }
            Divider()
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium
            )
            AgentSavedImages(message.attachments.orEmpty())
        }
    }
}

@Composable
private fun AgentRunCard(run: AgentRun) {
    var detailsOpen by rememberSaveable(run.id) { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = AgentPresentation.phaseLabel(run.phase),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                AgentStatusChip(status = run.status)
            }
            Text(
                text = "Revision ${run.cardRevision} · attempt ${run.attemptCount}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Updated ${formatAgentTimestamp(run.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
            )
            run.blockedReason?.takeIf { it.isNotBlank() }?.let {
                Text("Blocked: $it", color = MaterialTheme.colorScheme.error)
            }
            run.errorMessage?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            metadataSummary(run.resultMetadata)?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (run.phase == "review") {
                val review = run.independentReview ?: run.resultMetadata.objectAt("independent_review")
                review?.let { evidence ->
                    Text("Decision: ${evidence.stringAt("decision") ?: evidence.stringAt("verdict") ?: "unavailable"}", fontWeight = FontWeight.Bold)
                    evidence.stringAt("summary")?.let { Text(it) }
                    Text("Review attempt: ${evidence.get("review_attempt") ?: "unavailable"} · Correction allowance: ${evidence.get("correction_allowance") ?: "unavailable"}")
                    Text("Candidate digest: ${evidence.stringAt("candidate_digest") ?: "unavailable"}")
                    evidence.get("findings")?.takeIf { it.isJsonArray }?.asJsonArray?.forEachIndexed { index, raw ->
                        if (raw.isJsonObject) {
                            val finding = raw.asJsonObject
                            Text("Finding ${index + 1}: ${finding.stringAt("file") ?: finding.stringAt("path") ?: ""}", fontWeight = FontWeight.Bold)
                            Text(finding.stringAt("issue") ?: finding.stringAt("description") ?: "Issue unavailable")
                            Text("Required: ${finding.stringAt("required_change") ?: finding.stringAt("correction") ?: "unavailable"}")
                        }
                    }
                    evidence.stringAt("failure_type")?.let { Text("Review failure: $it", color = MaterialTheme.colorScheme.error) }
                }
                run.resultMetadata.get("review_executions")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { failure ->
                    if (failure.isJsonObject) Text("Review execution ${failure.asJsonObject.get("attempt_count") ?: "?"}: ${failure.asJsonObject.get("error") ?: "failed"}", color = MaterialTheme.colorScheme.error)
                }
            }
            run.resultMetadata.objectAt("deployment_pipeline")?.let { pipeline ->
                Text("Deployment pipeline: $pipeline")
            }
            run.resultMetadata.objectAt("validation")?.let { validation -> Text("Validation: $validation") }
            if (run.resultMetadata.size() > 0) {
                TextButton(onClick = { detailsOpen = !detailsOpen }) { Text(if (detailsOpen) "Hide full execution details" else "Show full execution details") }
                if (detailsOpen) Text(run.resultMetadata.toString(), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AgentApprovalCard(approval: AgentApproval) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${AgentPresentation.statusLabel(approval.approvalType)}: " +
                    AgentPresentation.statusLabel(approval.decision),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Revision ${approval.cardRevision} · ${formatAgentTimestamp(approval.createdAt)}",
                style = MaterialTheme.typography.labelSmall
            )
            approval.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
        }
    }
}

@Composable
private fun AgentEventRow(event: AgentEvent) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = AgentPresentation.statusLabel(event.eventType),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${AgentPresentation.authorLabel(event.actorType)} · " +
                    formatAgentTimestamp(event.createdAt),
                style = MaterialTheme.typography.labelSmall
            )
            if (event.payload.size() > 0) Text("Details: ${event.payload}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AgentDeploymentRecoveryCard(recovery: AgentDeploymentRecovery) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Deployment recovery", style = MaterialTheme.typography.titleMedium)
            Text("GitHub sync: ${recovery.githubSyncStatus} · Retryable: ${recovery.retryable}")
            Text("Production deployed: ${recovery.productionDeployed} · Run: ${recovery.deploymentRunId}")
            recovery.candidateCommit?.let { Text("Candidate: $it") }
            recovery.blockerCode?.let { Text("Blocker: $it") }
            recovery.lastError?.let { Text("Recovery error: $it", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun AgentSectionTitle(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        SmallInfoChip(count.toString())
    }
}

@Composable
private fun AgentEmptySection(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AgentErrorCard(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = message, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@Composable
private fun AgentStatusChip(status: String) {
    val color = when {
        status == "failed" || status == "cancelled" -> MaterialTheme.colorScheme.errorContainer
        status == "blocked" -> MaterialTheme.colorScheme.tertiaryContainer
        status == "completed" || status == "closed" || status == "succeeded" ->
            MaterialTheme.colorScheme.secondaryContainer
        AgentPresentation.isActivelyRunning(status) || status == "running" || status == "queued" ->
            MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(color = color, shape = CircleShape) {
        Text(
            text = AgentPresentation.statusLabel(status),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SmallInfoChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CircleShape
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CreateAgentCardDialog(
    onDismiss: () -> Unit,
    busy: Boolean,
    error: String?,
    onCreate: (String, String, List<AgentSelectedImage>) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var images by remember { mutableStateOf<List<AgentSelectedImage>>(emptyList()) }
    var checkingImages by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Create Agent Card") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(160) },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(20_000) },
                    label = { Text("Describe the change") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                AgentImagePicker(images, { images = it }, !busy, { checkingImages = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, description, images) },
                enabled = title.isNotBlank() && description.isNotBlank() && !busy && !checkingImages
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        }
    )
}

@Composable
private fun AgentActionDialog(
    action: String,
    card: AgentCardDetail,
    onDismiss: () -> Unit,
    busy: Boolean,
    canSubmit: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    error: String?,
    onConfirm: (String?, List<Int>?, List<AgentSelectedImage>) -> Unit
) {
    var notes by rememberSaveable(action) { mutableStateOf("") }
    var images by remember(action, card.id) { mutableStateOf<List<AgentSelectedImage>>(emptyList()) }
    var checkingImages by remember(action, card.id) { mutableStateOf(false) }
    val selected = androidx.compose.runtime.remember(action, card.latestRun?.id) { mutableStateMapOf<Int, Boolean>() }
    val review = card.runs.firstOrNull { it.id == card.latestRun?.id }?.let { it.independentReview ?: it.resultMetadata.objectAt("independent_review") }
    val findings = review?.get("findings")?.takeIf { it.isJsonArray }?.asJsonArray
    val indexes = (0 until (findings?.size() ?: 0)).filter { selected[it] != false }
    val corrections = action == AgentActions.CONTINUE_CORRECTIONS
    val needsInstructions = action == AgentActions.RETURN_TO_IMPLEMENTATION
    val valid = (!needsInstructions || notes.isNotBlank()) && (images.isEmpty() || notes.isNotBlank()) &&
        (!corrections || indexes.isNotEmpty() &&
        (indexes.size == findings?.size() || notes.isNotBlank()))
    val destructive = AgentPresentation.isDestructiveAction(action)
    val actionLabel = AgentPresentation.actionLabel(action)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(actionLabel) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!canSubmit) {
                    Text(if (refreshing) "Refreshing card…" else "Refresh the card before retrying this action.",
                        color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onRefresh, enabled = !busy && !refreshing) { Text("Refresh card") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    text = if (needsInstructions) "Describe the fix required. A fresh deployment approval will be needed."
                    else if (action == AgentActions.RETRY_REVIEW) "Retry the frozen review candidate. Deployment still requires independent and human approval."
                    else if (corrections) "Select findings to correct. Explain any exclusions in notes."
                    else if (destructive) {
                        "This action changes the card lifecycle. Confirm that you want to continue."
                    } else {
                        "Review the card details before confirming this action."
                    }
                )
                if (corrections && findings != null) findings.forEachIndexed { index, raw ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = selected[index] != false, onCheckedChange = { selected[index] = it })
                        Text("${index + 1}. ${if (raw.isJsonObject) raw.asJsonObject.stringAt("issue") ?: raw.asJsonObject.stringAt("description") ?: "Finding" else "Finding"}")
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(if (needsInstructions) 20_000 else 2_000) },
                    label = { Text(if (needsInstructions) "Correction instructions" else "Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (action in setOf(AgentActions.RETRY, AgentActions.RETURN_TO_IMPLEMENTATION,
                        AgentActions.CONTINUE_CORRECTIONS)) AgentImagePicker(images, { images = it }, !busy,
                            { checkingImages = it })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(notes.takeIf { it.isNotBlank() }, if (corrections) indexes else null, images) },
                enabled = valid && canSubmit && !busy && !checkingImages) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Back") }
        }
    )
}

private fun formatAgentTimestamp(value: String): String {
    if (value.isBlank()) {
        return "unknown"
    }

    return runCatching {
        OffsetDateTime.parse(value)
            .format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))
    }.getOrElse { value }
}

private fun metadataSummary(metadata: JsonObject): String? {
    val fields = listOf(
        "candidate_commit" to "Candidate",
        "model" to "Model",
        "executor" to "Executor",
        "deployment_manifest" to "Manifest",
        "signed_apk_sha256" to "APK"
    )

    return fields.mapNotNull { (key, label) ->
        findPrimitive(metadata, key)?.let { value -> "$label: $value" }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun findPrimitive(element: JsonElement, key: String): String? {
    if (!element.isJsonObject) {
        return null
    }

    val objectValue = element.asJsonObject
    objectValue.get(key)?.takeIf { it.isJsonPrimitive }?.let { primitive ->
        return primitive.asString.take(40)
    }

    objectValue.entrySet().forEach { (_, child) ->
        if (child.isJsonObject) {
            findPrimitive(child, key)?.let { return it }
        }
    }
    return null
}
