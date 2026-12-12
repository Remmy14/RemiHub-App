package com.alex.remihub.christmas

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.gson.JsonObject
import com.alex.remihub.settings.EnrolledUser
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.MetricStrip
import com.alex.remihub.ui.StatePanel

private data class Editor(val kind: String, val recipient: ChristmasRecipient? = null,
                          val section: ChristmasSection? = null, val gift: ChristmasGift? = null,
                          val recipientId: String? = null, val sectionId: String? = null,
                          val sharedLink: String? = null)

@Composable
fun ChristmasScreen(userId: String, isAdmin: Boolean, sharedLink: String?, shareVersion: Int,
                    onShareConsumed: () -> Unit, onBack: () -> Unit,
                    vm: ChristmasViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val visiblePurchaserMembers = if (isAdmin) state.purchaserMembers else emptyList()
    var tab by rememberSaveable { mutableStateOf(0) }
    var editor by remember { mutableStateOf<Editor?>(null) }
    var deleteAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var newYear by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var recipientFilter by rememberSaveable { mutableStateOf("") }
    var giverFilter by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(userId, isAdmin) { vm.start(userId, isAdmin) }
    DisposableEffect(lifecycleOwner, userId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && vm.state.value.year != null) vm.loadYears()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(shareVersion, sharedLink, state.dashboard?.year) {
        if (shareVersion > 0 && sharedLink != null && state.dashboard != null) {
            editor = Editor("gift", sharedLink = sharedLink)
            tab = 1
            onShareConsumed()
        }
    }

    Scaffold(topBar = {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Christmas Planner", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.loadYears() }, enabled = !state.busy) { Text("Refresh") }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ModuleIntro("The season", "Plan the giving", "Gifts and budgets",
                Modifier.padding(horizontal = 16.dp)) }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Choice("Year", state.years.map { it.year.toString() }, state.year?.toString() ?: "", enabled = state.years.isNotEmpty() && !state.busy) {
                        vm.selectYear(it.toInt()); recipientFilter = ""; giverFilter = ""; statusFilter = ""
                    }
                    OutlinedButton(onClick = { newYear = true }, enabled = !state.busy) { Text("New year") }
                }
            }
            if (state.error != null) item {
                StatePanel("Planner unavailable", state.error!!, Modifier.padding(horizontal = 16.dp),
                    isError = true, action = "Retry", onAction = { vm.loadYears() })
            }
            if (state.loading) item { StatePanel("Loading the season", "Gathering gifts and budgets…",
                Modifier.padding(horizontal = 16.dp)) }
            if (state.year == null && !state.loading) item {
                StatePanel("Start a season", "Create a Christmas year to begin planning.", Modifier.padding(horizontal = 16.dp),
                    action = "New year", onAction = { newYear = true })
            }
            if (state.year != null) {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Overview", "Recipients", "Shopping").forEachIndexed { index, name ->
                            FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(name) })
                        }
                    }
                }
                when (tab) {
                    0 -> {
                        state.dashboard?.let { dashboard ->
                            item { SummaryCard("${dashboard.year} budget and spending", dashboard.summary) }
                            item { StatusCard(dashboard.summary) }
                            item { Text("Recipients", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp)) }
                            items(dashboard.recipients, key = { "overview-${it.id}" }) { recipient ->
                                SummaryCard("${recipient.name} · ${if (recipient.isComplete) "Complete" else "In progress"}", recipient.summary,
                                    onClick = { tab = 1 })
                            }
                            item { Text("Children by giver", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp)) }
                            state.comparison?.children?.forEach { child ->
                                item { Text(child.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
                                items(child.sections, key = { "comparison-${it.id}" }) { section -> SummaryCard(section.name, section.summary) }
                            }
                            if (state.comparison?.children?.isNotEmpty() == true) {
                                item { Text("All children by giver", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
                                items(state.comparison!!.giverTotals, key = { "giver-${it.name}" }) { giver -> SummaryCard(giver.name, giver.summary) }
                            } else item { Text("Mark recipients as children to compare giver budgets.", Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                    1 -> {
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Recipients & gifts", style = MaterialTheme.typography.titleLarge)
                                Button(onClick = { editor = Editor("recipient") }) { Text("Add") }
                            }
                        }
                        state.dashboard?.recipients?.forEach { recipient ->
                            item {
                                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(recipient.name + if (recipient.isChild) " · Child" else "", style = MaterialTheme.typography.titleLarge)
                                        Text(if (recipient.isComplete) "Shopping complete" else "Shopping in progress")
                                        Text("${recipient.summary.giftCount} gifts · ${money(recipient.summary.projectedSpending)} projected")
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(onClick = { vm.mutate({ repo, year -> repo.updateRecipient(year, recipient.id, christmasBody("is_complete" to !recipient.isComplete)) }) }) { Text(if (recipient.isComplete) "Reopen" else "Complete") }
                                            TextButton(onClick = { editor = Editor("recipient", recipient = recipient) }) { Text("Edit") }
                                            TextButton(onClick = { deleteAction = { vm.mutate({ repo, year -> repo.deleteRecipient(year, recipient.id) }) } }) { Text("Delete") }
                                        }
                                        OutlinedButton(onClick = { editor = Editor("section", recipient = recipient) }) { Text("Add giver section") }
                                    }
                                }
                            }
                            items(recipient.sections, key = { "section-${it.id}" }) { section ->
                                Card(Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("${section.name} · ${money(section.budget)} budget", style = MaterialTheme.typography.titleMedium)
                                        Text("Spent ${money(section.summary.actualSpending)} · Projected ${money(section.summary.projectedSpending)}")
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(onClick = { editor = Editor("section", recipient = recipient, section = section) }) { Text("Edit") }
                                            TextButton(onClick = { deleteAction = { vm.mutate({ repo, year -> repo.deleteSection(year, recipient.id, section.id) }) } }) { Text("Delete") }
                                            TextButton(onClick = { editor = Editor("gift", recipientId = recipient.id, sectionId = section.id) }) { Text("+ Gift") }
                                        }
                                    }
                                }
                            }
                            items(state.gifts.filter { it.recipientId == recipient.id }, key = { "gift-${it.id}" }) { gift ->
                                GiftCard(gift, state.busy, userId, visiblePurchaserMembers, onEdit = { editor = Editor("gift", gift = gift) },
                                    onDelete = { deleteAction = { vm.mutate({ repo, year -> repo.deleteGift(year, gift.id) }) } },
                                    onStatus = { status -> vm.mutate({ repo, year -> repo.updateGift(year, gift.id, christmasBody("status" to status)) }) },
                                    modifier = Modifier.padding(start = 40.dp, end = 16.dp))
                            }
                        }
                    }
                    else -> {
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Shopping list", style = MaterialTheme.typography.titleLarge)
                                Button(onClick = { editor = Editor("gift") }) { Text("+ Gift") }
                            }
                        }
                        item { OutlinedTextField(search, { search = it }, label = { Text("Search gifts, recipients, givers, retailers") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Choice("Recipient", listOf("") + (state.dashboard?.recipients?.map { it.id } ?: emptyList()), recipientFilter,
                                    label = { id -> state.dashboard?.recipients?.firstOrNull { it.id == id }?.name ?: "All" }) { recipientFilter = it }
                                Choice("Giver", listOf("") + state.shopping.mapNotNull { it.giverName }.distinct(), giverFilter,
                                    label = { it.ifEmpty { "All" } }) { giverFilter = it }
                            }
                        }
                        item { Choice("Status", listOf("") + giftStatuses, statusFilter, label = { if (it.isEmpty()) "All" else statusLabel(it) }, onSelect = { statusFilter = it }) }
                        val filtered = filterShopping(state.shopping, search, recipientFilter, giverFilter, statusFilter)
                        item { Text("Showing ${filtered.size} of ${state.shopping.size} gifts", Modifier.padding(horizontal = 16.dp)) }
                        items(filtered, key = { "shopping-${it.id}" }) { gift ->
                            GiftCard(gift, state.busy, userId, visiblePurchaserMembers, onEdit = { editor = Editor("gift", gift = gift) },
                                onDelete = { deleteAction = { vm.mutate({ repo, year -> repo.deleteGift(year, gift.id) }) } },
                                onStatus = { status -> vm.mutate({ repo, year -> repo.updateGift(year, gift.id, christmasBody("status" to status)) }) },
                                modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(28.dp)) }
        }
    }
    if (newYear) YearDialog(state.years, state.busy, onDismiss = { newYear = false }) { year, source ->
        vm.createYear(year, source) { newYear = false; tab = 0 }
    }
    editor?.let { current -> EditorDialog(current, state, userId, visiblePurchaserMembers, onDismiss = { editor = null }, onSave = { action ->
        vm.mutate(action) { editor = null }
    }) }
    if (deleteAction != null) AlertDialog(onDismissRequest = { deleteAction = null }, title = { Text("Delete this item?") },
        text = { Text("This change cannot be undone. Items with gifts may need their gifts removed first.") },
        confirmButton = { TextButton(onClick = { deleteAction?.invoke(); deleteAction = null }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleteAction = null }) { Text("Cancel") } })
}

@Composable private fun Choice(title: String, options: List<String>, selected: String, enabled: Boolean = true,
                               label: (String) -> String = { it }, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(title, style = MaterialTheme.typography.labelSmall)
        OutlinedButton(onClick = { open = true }, enabled = enabled) { Text(label(selected)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(label(option)) }, onClick = { open = false; onSelect(option) }) }
        }
    }
}

@Composable private fun SummaryCard(title: String, summary: ChristmasSummary, onClick: (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            MetricStrip(listOf("Budget" to money(summary.budget), "Spent" to money(summary.actualSpending),
                "Remaining" to money(summary.remainingProjected)))
            Text("Projected ${money(summary.projectedSpending)}", style = MaterialTheme.typography.bodyMedium)
            if (summary.overBudgetProjected) Text("Over projected budget", color = MaterialTheme.colorScheme.error)
            Text("${summary.giftCount} gifts · ${summary.unpricedGiftCount} unpriced · ${summary.missingActualCount} without actual cost",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun StatusCard(summary: ChristmasSummary) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Shopping progress", style = MaterialTheme.typography.titleMedium)
            giftStatuses.forEach { Text("${statusLabel(it)}: ${summary.statusCounts[it] ?: 0}") }
        }
    }
}

@Composable private fun GiftCard(gift: ChristmasGift, busy: Boolean, userId: String,
                                members: List<EnrolledUser>, onEdit: () -> Unit,
                                onDelete: () -> Unit, onStatus: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(gift.name, style = MaterialTheme.typography.titleMedium)
            Text("${gift.recipientName ?: ""} · ${gift.giverName ?: ""}")
            Text("${statusLabel(gift.status)} · Est. ${money(gift.estimatedCost)} · Actual ${money(gift.actualCost)}")
            gift.retailer?.let { Text("Retailer: $it") }
            gift.hidingLocation?.let { Text("Hiding location: $it") }
            gift.notes?.let { Text("Notes: $it") }
            gift.purchasedByUserId?.let { Text("Purchased by: ${purchaserLabel(it, userId, members)}") }
            safeProductUrl(gift.productLink)?.let { url ->
                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }) { Text("Open product link") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val next = giftStatuses.getOrNull(giftStatuses.indexOf(gift.status) + 1)
                if (next != null) TextButton(enabled = !busy, onClick = { onStatus(next) }) { Text("→ ${statusLabel(next)}") }
                TextButton(enabled = !busy, onClick = onEdit) { Text("Edit") }
                TextButton(enabled = !busy, onClick = onDelete) { Text("Delete") }
            }
            Choice("Change status", giftStatuses, gift.status, enabled = !busy, label = ::statusLabel, onSelect = onStatus)
        }
    }
}

@Composable private fun YearDialog(years: List<ChristmasYear>, busy: Boolean,
                                   onDismiss: () -> Unit, onSave: (Int, Int?) -> Unit) {
    var year by remember { mutableStateOf(java.time.LocalDate.now().year.toString()) }
    var source by remember { mutableStateOf("") }
    val parsed = year.toIntOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Initialize Christmas year") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Copy recipients, giver sections, and budgets from another year. Gifts and completion are not copied.")
                OutlinedTextField(year, { year = it }, label = { Text("Year") }, singleLine = true)
                Choice("Copy from", listOf("") + years.map { it.year.toString() }, source,
                    label = { it.ifEmpty { "Start empty" } }) { source = it }
            }
        },
        confirmButton = { TextButton(enabled = !busy && parsed != null && parsed in 1900..9999 && years.none { it.year == parsed } && source != year,
            onClick = { onSave(parsed!!, source.toIntOrNull()) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun EditorDialog(editor: Editor, state: ChristmasState, userId: String,
                                     members: List<EnrolledUser>,
                                     onDismiss: () -> Unit,
                                     onSave: (suspend (ChristmasRepository, Int) -> Unit) -> Unit) {
    val recipients = state.dashboard?.recipients ?: emptyList()
    var name by remember(editor) { mutableStateOf(editor.gift?.name ?: editor.section?.name ?: editor.recipient?.name ?: "") }
    var child by remember(editor) { mutableStateOf(editor.recipient?.isChild ?: false) }
    var budget by remember(editor) { mutableStateOf(editor.section?.budget ?: "0.00") }
    var sortOrder by remember(editor) { mutableStateOf((editor.section?.sortOrder ?: editor.recipient?.sortOrder ?: 0).toString()) }
    var recipientId by remember(editor) { mutableStateOf(editor.gift?.recipientId ?: editor.recipientId ?: recipients.firstOrNull()?.id ?: "") }
    val selectedRecipient = recipients.firstOrNull { it.id == recipientId }
    var sectionId by remember(editor) { mutableStateOf(editor.gift?.sectionId ?: editor.sectionId ?: selectedRecipient?.sections?.firstOrNull()?.id ?: "") }
    var status by remember(editor) { mutableStateOf(editor.gift?.status ?: "Idea") }
    var estimated by remember(editor) { mutableStateOf(editor.gift?.estimatedCost ?: "") }
    var actual by remember(editor) { mutableStateOf(editor.gift?.actualCost ?: "") }
    var link by remember(editor) { mutableStateOf(editor.gift?.productLink ?: editor.sharedLink ?: "") }
    var retailer by remember(editor) { mutableStateOf(editor.gift?.retailer ?: "") }
    var notes by remember(editor) { mutableStateOf(editor.gift?.notes ?: "") }
    var hiding by remember(editor) { mutableStateOf(editor.gift?.hidingLocation ?: "") }
    var purchaser by remember(editor) { mutableStateOf(editor.gift?.purchasedByUserId ?: "") }
    val valid = when (editor.kind) {
        "recipient" -> name.trim().isNotEmpty() && name.length <= 200 && sortOrder.toIntOrNull() != null
        "section" -> name.trim().isNotEmpty() && name.length <= 120 && validMoney(budget) && budget.isNotBlank() && sortOrder.toIntOrNull() != null
        else -> name.trim().isNotEmpty() && name.length <= 300 && sectionId.isNotBlank() &&
            selectedRecipient?.sections?.any { it.id == sectionId } == true && validMoney(estimated) && validMoney(actual) &&
            link.length <= 2048 && (link.isBlank() || safeProductUrl(link) != null) &&
            retailer.length <= 200 && hiding.length <= 500 && notes.length <= 20000
    }
    AlertDialog(onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text(if (editor.gift != null || editor.section != null || editor.recipient != null) "Edit ${editor.kind}" else "Add ${editor.kind}") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (editor.kind == "gift") {
                    item {
                        Choice("Recipient", recipients.map { it.id }, recipientId,
                            label = { id -> recipients.firstOrNull { it.id == id }?.name ?: "Select recipient" }) {
                            recipientId = it; sectionId = recipients.firstOrNull { row -> row.id == it }?.sections?.firstOrNull()?.id ?: ""
                        }
                    }
                    item { Choice("Giver section", selectedRecipient?.sections?.map { it.id } ?: emptyList(), sectionId,
                        label = { id -> selectedRecipient?.sections?.firstOrNull { it.id == id }?.name ?: "Add a section first" }) { sectionId = it } }
                }
                item { OutlinedTextField(name, { name = it }, label = { Text(if (editor.kind == "gift") "Gift name" else "Name") }, modifier = Modifier.fillMaxWidth()) }
                when (editor.kind) {
                    "recipient" -> item { Row { Checkbox(child, { child = it }); Text("Child", Modifier.padding(top = 12.dp)) } }
                    "section" -> item { OutlinedTextField(budget, { budget = it }, label = { Text("Budget") }, modifier = Modifier.fillMaxWidth()) }
                    else -> {
                        item { Choice("Status", giftStatuses, status, label = ::statusLabel) { status = it } }
                        item { OutlinedTextField(estimated, { estimated = it }, label = { Text("Estimated cost (blank = unknown)") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(actual, { actual = it }, label = { Text("Actual cost (blank = unknown)") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(link, { link = it }, label = { Text("Product link") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(retailer, { retailer = it }, label = { Text("Retailer") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(hiding, { hiding = it }, label = { Text("Hiding location") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2) }
                        item { Choice("Purchased by", purchaserChoices(userId, editor.gift?.purchasedByUserId,
                            members), purchaser,
                            label = { purchaserLabel(it, userId, members) }) { purchaser = it } }
                    }
                }
                if (editor.kind != "gift") item { OutlinedTextField(sortOrder, { sortOrder = it }, label = { Text("Sort order") }, modifier = Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = { TextButton(enabled = valid && !state.busy, onClick = {
            when (editor.kind) {
                "recipient" -> {
                    val body = christmasBody("name" to name.trim(), "is_child" to child, "sort_order" to sortOrder.toInt())
                    onSave { repo, year -> if (editor.recipient == null) repo.createRecipient(year, body)
                        else repo.updateRecipient(year, editor.recipient.id, body) }
                }
                "section" -> {
                    val recipient = editor.recipient ?: return@TextButton
                    val body = christmasBody("name" to name.trim(), "budget" to budget, "sort_order" to sortOrder.toInt())
                    onSave { repo, year -> if (editor.section == null) repo.createSection(year, recipient.id, body)
                        else repo.updateSection(year, recipient.id, editor.section.id, body) }
                }
                else -> {
                    val body: JsonObject = christmasBody(
                        "recipient_id" to recipientId, "section_id" to sectionId,
                        "name" to name.trim(), "status" to status,
                        "estimated_cost" to estimated.takeIf { it.isNotBlank() }, "actual_cost" to actual.takeIf { it.isNotBlank() },
                        "product_link" to link.trim().takeIf { it.isNotBlank() }, "retailer" to retailer.trim().takeIf { it.isNotBlank() },
                        "notes" to notes.trim().takeIf { it.isNotBlank() }, "hiding_location" to hiding.trim().takeIf { it.isNotBlank() },
                        "purchased_by_user_id" to purchaser.trim().takeIf { it.isNotBlank() }
                    )
                    onSave { repo, year ->
                        if (editor.gift == null) {
                            body.remove("recipient_id")
                            repo.createGift(year, recipientId, body)
                        } else repo.updateGift(year, editor.gift.id, body)
                    }
                }
            }
        }) { Text("Save") } },
        dismissButton = { TextButton(enabled = !state.busy, onClick = onDismiss) { Text("Cancel") } })
}
