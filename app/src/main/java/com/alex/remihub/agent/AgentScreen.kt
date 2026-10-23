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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

    if (selectedCard == null) {
        AgentCardListScreen(
            state = state,
            onRefresh = viewModel::refreshCards,
            onIncludeClosedChange = viewModel::setIncludeClosed,
            onSelectCard = viewModel::selectCard,
            onCreateCard = viewModel::createCard,
            onClearError = viewModel::clearError
        )
    } else {
        BackHandler(onBack = viewModel::clearSelection)
        AgentCardDetailScreen(
            state = state,
            card = selectedCard,
            onBack = viewModel::clearSelection,
            onRefresh = { viewModel.selectCard(selectedCard.id) },
            onSendFollowUp = viewModel::sendFollowUp,
            onPerformAction = viewModel::performAction,
            onClearError = viewModel::clearError
        )
    }
}

@Composable
private fun AgentCardListScreen(
    state: AgentUiState,
    onRefresh: () -> Unit,
    onIncludeClosedChange: (Boolean) -> Unit,
    onSelectCard: (String) -> Unit,
    onCreateCard: (String, String) -> Unit,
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

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.cards.isEmpty() && state.isLoadingCards -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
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
            onCreate = { title, description ->
                showCreateDialog = false
                onCreateCard(title, description)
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
    onSendFollowUp: (String) -> Unit,
    onPerformAction: (String, String?) -> Unit,
    onClearError: () -> Unit
) {
    var pendingAction by rememberSaveable { mutableStateOf<String?>(null) }
    var followUp by rememberSaveable(card.id) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val availableActions = card.allowedActions.filter { it != AgentActions.ADD_FOLLOW_UP }
    val canSendFollowUp = AgentActions.ADD_FOLLOW_UP in card.allowedActions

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
                        // The message is immediately before the action cards and bottom spacer.
                        val itemsAfterMessage = 1 +
                            (if (availableActions.isNotEmpty()) 1 else 0) +
                            (if (canSendFollowUp) 1 else 0)
                        val latestMessageIndex = listState.layoutInfo.totalItemsCount -
                            itemsAfterMessage - 1
                        if (latestMessageIndex >= 0) {
                            listState.animateScrollToItem(latestMessageIndex)
                        }
                    }
                }) {
                    Text("See latest message")
                }
            }
        }

        if (state.isLoadingCard || state.actionInProgress != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AgentCardHeader(card = card)
            }

            state.errorMessage?.let { message ->
                item { AgentErrorCard(message = message, onDismiss = onClearError) }
            }

            card.latestRun?.let { run ->
                item { AgentLatestRunCard(run = run) }
            }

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
                items(card.events.takeLast(20).asReversed(), key = { it.id }) { event ->
                    AgentEventRow(event = event)
                }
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

            if (availableActions.isNotEmpty()) {
                item {
                    AgentActionSection(
                        allowedActions = availableActions,
                        actionInProgress = state.actionInProgress,
                        onAction = { action -> pendingAction = action }
                    )
                }
            }

            if (canSendFollowUp) {
                item {
                    AgentFollowUpComposer(
                        value = followUp,
                        enabled = state.actionInProgress == null,
                        onValueChange = { followUp = it.take(20_000) },
                        onSend = {
                            val content = followUp
                            followUp = ""
                            onSendFollowUp(content)
                        }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    pendingAction?.let { action ->
        AgentActionDialog(
            action = action,
            onDismiss = { pendingAction = null },
            onConfirm = { notes ->
                pendingAction = null
                onPerformAction(action, notes)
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
    enabled: Boolean,
    onValueChange: (String) -> Unit,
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
            Button(
                onClick = onSend,
                enabled = enabled && value.isNotBlank(),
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
        }
    }
}

@Composable
private fun AgentRunCard(run: AgentRun) {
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
    onCreate: (String, String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Agent Card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, description) },
                enabled = title.isNotBlank() && description.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AgentActionDialog(
    action: String,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    var notes by rememberSaveable(action) { mutableStateOf("") }
    val destructive = AgentPresentation.isDestructiveAction(action)
    val actionLabel = AgentPresentation.actionLabel(action)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(actionLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (destructive) {
                        "This action changes the card lifecycle. Confirm that you want to continue."
                    } else {
                        "Review the card details before confirming this action."
                    }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(2_000) },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(notes.takeIf { it.isNotBlank() }) }) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Back") }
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
