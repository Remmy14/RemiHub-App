package com.alex.remihub.kidsinvesting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

private enum class KidsInvestingTab {
    Overview,
    History,
    AddPurchase,
    Settings
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun KidsInvestingScreen() {
    var selectedTab by remember { mutableStateOf(KidsInvestingTab.Overview) }
    var overview by remember { mutableStateOf<KidsInvestingOverview?>(null) }
    var children by remember { mutableStateOf<List<KidInvestmentChild>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<KidInvestmentAccount>>(emptyList()) }
    var selectedChildDetail by remember { mutableStateOf<KidInvestmentChildDetail?>(null) }
    var selectedChildId by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf<List<KidInvestmentHistoryPoint>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    suspend fun loadData() {
        try {
            overview = RetrofitClient.kidsInvestingService.getOverview().data
            children = RetrofitClient.kidsInvestingService.getChildren().data
            accounts = RetrofitClient.kidsInvestingService.getAccounts().data
            history = RetrofitClient.kidsInvestingService.getHistory().data
            errorMessage = null
        } catch (e: Exception) {
            errorMessage = "Failed to load kids investing data: ${e.localizedMessage}"
        }
    }

    suspend fun loadChildDetail(childId: String) {
        try {
            selectedChildDetail = RetrofitClient.kidsInvestingService.getChildDetail(childId).data
            selectedChildId = childId
            errorMessage = null
        } catch (e: Exception) {
            errorMessage = "Failed to load child detail: ${e.localizedMessage}"
        }
    }

    LaunchedEffect(Unit) {
        isRefreshing = true
        loadData()
        isRefreshing = false
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            coroutineScope.launch {
                isRefreshing = true
                loadData()
                selectedChildId?.let { loadChildDetail(it) }
                isRefreshing = false
            }
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = "Kids Investing",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Track Trump Account purchases, performance, and long-term growth.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            KidsInvestingTabRow(
                selectedTab = selectedTab,
                onTabSelected = {
                    selectedTab = it
                    successMessage = null
                    errorMessage = null
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            errorMessage?.let {
                MessageCard(text = it, isError = true)
                Spacer(modifier = Modifier.height(12.dp))
            }

            successMessage?.let {
                MessageCard(text = it, isError = false)
                Spacer(modifier = Modifier.height(12.dp))
            }

            when (selectedTab) {
                KidsInvestingTab.Overview -> {
                    if (selectedChildDetail == null) {
                        OverviewScreen(
                            overview = overview,
                            onChildClick = { childId ->
                                coroutineScope.launch {
                                    loadChildDetail(childId)
                                }
                            }
                        )
                    } else {
                        ChildDetailScreen(
                            detail = selectedChildDetail!!,
                            onBack = {
                                selectedChildDetail = null
                                selectedChildId = null
                            },
                            onUpdateLot = { lotId, request ->
                                coroutineScope.launch {
                                    try {
                                        RetrofitClient.kidsInvestingService.updateLot(lotId, request)
                                        successMessage = "Purchase updated successfully."
                                        errorMessage = null
                                        loadData()
                                        selectedChildId?.let { loadChildDetail(it) }
                                    } catch (e: Exception) {
                                        errorMessage = "Failed to update purchase: ${e.localizedMessage}"
                                        successMessage = null
                                    }
                                }
                            }
                        )
                    }
                }

                KidsInvestingTab.History -> {
                    HistoryScreen(history = history)
                }

                KidsInvestingTab.AddPurchase -> {
                    AddPurchaseScreen(
                        children = children,
                        accounts = accounts,
                        onSubmit = { request ->
                            coroutineScope.launch {
                                try {
                                    RetrofitClient.kidsInvestingService.createLot(request)
                                    successMessage = "Purchase added successfully."
                                    errorMessage = null
                                    loadData()
                                    selectedTab = KidsInvestingTab.Overview
                                } catch (e: Exception) {
                                    errorMessage = "Failed to add purchase: ${e.localizedMessage}"
                                    successMessage = null
                                }
                            }
                        }
                    )
                }

                KidsInvestingTab.Settings -> {
                    SettingsInfoScreen(children = children, accounts = accounts)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun KidsInvestingTabRow(
    selectedTab: KidsInvestingTab,
    onTabSelected: (KidsInvestingTab) -> Unit
) {
    val tabs = listOf(
        KidsInvestingTab.Overview to "Overview",
        KidsInvestingTab.History to "History",
        KidsInvestingTab.AddPurchase to "Add",
        KidsInvestingTab.Settings to "Settings"
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { (tab, label) ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
private fun OverviewScreen(
    overview: KidsInvestingOverview?,
    onChildClick: (String) -> Unit
) {
    if (overview == null) {
        Text("Loading overview...")
        return
    }

    SummaryCard(
        title = "Combined Total",
        currentValue = overview.currentValue,
        totalInvested = overview.totalInvested,
        gainLoss = overview.gainLoss,
        gainLossPercent = overview.gainLossPercent
    )

    Spacer(modifier = Modifier.height(16.dp))

    overview.children.forEach { child ->
        ChildOverviewCard(
            child = child,
            onClick = { onChildClick(child.childId) }
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ChildDetailScreen(
    detail: KidInvestmentChildDetail,
    onBack: () -> Unit,
    onUpdateLot: (String, UpdateKidInvestmentLotRequest) -> Unit
) {
    var editingLot by remember(detail.lots) { mutableStateOf<KidInvestmentLot?>(null) }

    Button(onClick = onBack) {
        Text("Back to Overview")
    }

    Spacer(modifier = Modifier.height(16.dp))

    SummaryCard(
        title = "${detail.child.name}'s Portfolio",
        currentValue = detail.currentValue,
        totalInvested = detail.totalInvested,
        gainLoss = detail.gainLoss,
        gainLossPercent = detail.gainLossPercent
    )

    Spacer(modifier = Modifier.height(20.dp))

    Text("Holdings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))

    if (detail.holdings.isEmpty()) {
        Text("No holdings yet.")
    } else {
        detail.holdings.forEach { holding ->
            HoldingCard(holding)
            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    Text("Purchase Lots", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))

    if (detail.lots.isEmpty()) {
        Text("No purchase lots yet.")
    } else {
        detail.lots.forEach { lot ->
            if (editingLot?.id == lot.id) {
                EditPurchaseCard(
                    lot = lot,
                    onCancel = { editingLot = null },
                    onSubmit = { request ->
                        editingLot = null
                        onUpdateLot(lot.id, request)
                    }
                )
            } else {
                LotCard(
                    lot = lot,
                    onEdit = { editingLot = lot }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun HistoryScreen(history: List<KidInvestmentHistoryPoint>) {
    Text("Historical Tracking", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))

    if (history.isEmpty()) {
        Text("No history yet. Daily snapshots will show here after the worker runs.")
        return
    }

    history.forEach { point ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(point.snapshotDate, fontWeight = FontWeight.Bold)
                Text("Value: ${money(point.currentValue)}")
                Text("Invested: ${money(point.totalInvested)}")
                Text("Gain/Loss: ${money(point.gainLoss)}")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun AddPurchaseScreen(
    children: List<KidInvestmentChild>,
    accounts: List<KidInvestmentAccount>,
    onSubmit: (CreateKidInvestmentLotRequest) -> Unit
) {
    var selectedChildId by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf("") }

    var ticker by remember { mutableStateOf("SPYM") }
    var totalInvestment by remember { mutableStateOf("250") }
    var purchaseDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var purchasePrice by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    LaunchedEffect(children, accounts) {
        if (selectedChildId.isBlank() && children.isNotEmpty()) {
            selectedChildId = children.first().id
        }

        val matchingAccount = accounts.firstOrNull { it.childId == selectedChildId }
        if (selectedAccountId.isBlank() || accounts.none { it.id == selectedAccountId && it.childId == selectedChildId }) {
            selectedAccountId = matchingAccount?.id ?: ""
        }
    }

    LaunchedEffect(selectedChildId) {
        selectedAccountId = accounts.firstOrNull { it.childId == selectedChildId }?.id ?: ""
    }

    Text("Add New Purchase", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(12.dp))

    if (children.isEmpty() || accounts.isEmpty()) {
        Text("Add children and accounts in the database first, then come back here.")
        return
    }

    Text("Child", style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(6.dp))

    children.forEach { child ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    selectedChildId = child.id
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selectedChildId == child.id,
                onClick = { selectedChildId = child.id }
            )
            Text(child.name)
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    PurchaseInputFields(
        ticker = ticker,
        onTickerChange = { ticker = it },
        totalInvestment = totalInvestment,
        onTotalInvestmentChange = { totalInvestment = it },
        purchasePrice = purchasePrice,
        onPurchasePriceChange = { purchasePrice = it },
        purchaseDate = purchaseDate,
        onPurchaseDateChange = { purchaseDate = it },
        notes = notes,
        onNotesChange = { notes = it }
    )

    Spacer(modifier = Modifier.height(16.dp))

    val parsedTotalInvestment = totalInvestment.toDoubleOrNull()
    val parsedPrice = purchasePrice.toDoubleOrNull()
    val canSubmit = selectedAccountId.isNotBlank() &&
            ticker.isNotBlank() &&
            parsedTotalInvestment != null &&
            parsedTotalInvestment > 0.0 &&
            parsedPrice != null &&
            parsedPrice > 0.0 &&
            purchaseDate.length == 10

    Button(
        onClick = {
            onSubmit(
                CreateKidInvestmentLotRequest(
                    accountId = selectedAccountId,
                    ticker = ticker.trim().uppercase(Locale.US),
                    purchaseDate = purchaseDate.trim(),
                    totalInvestment = parsedTotalInvestment ?: 0.0,
                    purchasePrice = parsedPrice ?: 0.0,
                    notes = notes.ifBlank { null }
                )
            )
        },
        enabled = canSubmit,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Add Purchase")
    }

    if (!canSubmit) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Enter a ticker, total investment, share price, and date.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun EditPurchaseCard(
    lot: KidInvestmentLot,
    onCancel: () -> Unit,
    onSubmit: (UpdateKidInvestmentLotRequest) -> Unit
) {
    var ticker by remember(lot.id) { mutableStateOf(lot.ticker) }
    var totalInvestment by remember(lot.id) { mutableStateOf(formatNumber(lot.totalInvestment)) }
    var purchasePrice by remember(lot.id) { mutableStateOf(formatNumber(lot.purchasePrice)) }
    var purchaseDate by remember(lot.id) { mutableStateOf(lot.purchaseDate) }
    var notes by remember(lot.id) { mutableStateOf(lot.notes ?: "") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Edit Purchase", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))

            PurchaseInputFields(
                ticker = ticker,
                onTickerChange = { ticker = it },
                totalInvestment = totalInvestment,
                onTotalInvestmentChange = { totalInvestment = it },
                purchasePrice = purchasePrice,
                onPurchasePriceChange = { purchasePrice = it },
                purchaseDate = purchaseDate,
                onPurchaseDateChange = { purchaseDate = it },
                notes = notes,
                onNotesChange = { notes = it }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }

                val parsedTotalInvestment = totalInvestment.toDoubleOrNull()
                val parsedPrice = purchasePrice.toDoubleOrNull()
                val canSubmit = ticker.isNotBlank() &&
                        parsedTotalInvestment != null &&
                        parsedTotalInvestment > 0.0 &&
                        parsedPrice != null &&
                        parsedPrice > 0.0 &&
                        purchaseDate.length == 10

                Button(
                    onClick = {
                        onSubmit(
                            UpdateKidInvestmentLotRequest(
                                ticker = ticker.trim().uppercase(Locale.US),
                                purchaseDate = purchaseDate.trim(),
                                totalInvestment = parsedTotalInvestment,
                                purchasePrice = parsedPrice,
                                notes = notes.ifBlank { null }
                            )
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun PurchaseInputFields(
    ticker: String,
    onTickerChange: (String) -> Unit,
    totalInvestment: String,
    onTotalInvestmentChange: (String) -> Unit,
    purchasePrice: String,
    onPurchasePriceChange: (String) -> Unit,
    purchaseDate: String,
    onPurchaseDateChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit
) {
    OutlinedTextField(
        value = ticker,
        onValueChange = { onTickerChange(it.uppercase(Locale.US)) },
        label = { Text("Ticker") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
        value = totalInvestment,
        onValueChange = onTotalInvestmentChange,
        label = { Text("Total Investment") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
        value = purchasePrice,
        onValueChange = onPurchasePriceChange,
        label = { Text("Share Price") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    val parsedTotalInvestment = totalInvestment.toDoubleOrNull()
    val parsedPurchasePrice = purchasePrice.toDoubleOrNull()

    if (
        parsedTotalInvestment != null &&
        parsedTotalInvestment > 0.0 &&
        parsedPurchasePrice != null &&
        parsedPurchasePrice > 0.0
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Calculated shares: ${String.format(Locale.US, "%.8f", parsedTotalInvestment / parsedPurchasePrice)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
        value = purchaseDate,
        onValueChange = onPurchaseDateChange,
        label = { Text("Purchase Date YYYY-MM-DD") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = { Text("Notes") },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SettingsInfoScreen(
    children: List<KidInvestmentChild>,
    accounts: List<KidInvestmentAccount>
) {
    Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))

    Text("For now, children and Trump accounts are initialized directly in Postgres.")

    Spacer(modifier = Modifier.height(16.dp))

    Text("Children", fontWeight = FontWeight.Bold)
    children.forEach {
        Text("• ${it.name}")
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text("Accounts", fontWeight = FontWeight.Bold)
    accounts.forEach {
        Text("• ${it.accountLabel} - ${it.custodian ?: "Unknown"}")
    }
}

@Composable
private fun SummaryCard(
    title: String,
    currentValue: Double,
    totalInvested: Double,
    gainLoss: Double,
    gainLossPercent: Double?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Current Value", style = MaterialTheme.typography.labelMedium)
            Text(money(currentValue), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Invested: ${money(totalInvested)}")
            Text("Gain/Loss: ${money(gainLoss)} ${percentText(gainLossPercent)}")
        }
    }
}

@Composable
private fun ChildOverviewCard(
    child: KidInvestmentOverviewChild,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(child.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Current Value: ${money(child.currentValue)}")
            Text("Invested: ${money(child.totalInvested)}")
            Text("Gain/Loss: ${money(child.gainLoss)} ${percentText(child.gainLossPercent)}")
        }
    }
}

@Composable
private fun HoldingCard(holding: KidInvestmentHolding) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(holding.ticker, fontWeight = FontWeight.Bold)
            Text("Shares: ${String.format(Locale.US, "%.8f", holding.totalShares)}")
            Text("Current Price: ${holding.currentPrice?.let { money(it) } ?: "No price yet"}")
            Text("Current Value: ${money(holding.currentValue)}")
            Text("Invested: ${money(holding.totalInvested)}")
            Text("Gain/Loss: ${money(holding.gainLoss)} ${percentText(holding.gainLossPercent)}")
        }
    }
}

@Composable
private fun LotCard(
    lot: KidInvestmentLot,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(lot.ticker, fontWeight = FontWeight.Bold)
            Text("Total Investment: ${money(lot.totalInvestment)}")
            Text("Share Price: ${money(lot.purchasePrice)}")
            Text("Calculated Shares: ${String.format(Locale.US, "%.8f", lot.shares)}")
            Text("Purchase Date: ${lot.purchaseDate}")
            Text("Current Price: ${lot.currentPrice?.let { money(it) } ?: "No price yet"}")
            Text("Current Value: ${money(lot.currentValue)}")
            Text("Gain/Loss: ${money(lot.gainLoss)} ${percentText(lot.gainLossPercent)}")

            lot.notes?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Notes: $it")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Edit Purchase")
            }
        }
    }
}

@Composable
private fun MessageCard(text: String, isError: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(14.dp),
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
        )
    }
}

private fun money(value: Double): String {
    return NumberFormat.getCurrencyInstance(Locale.US).format(value)
}

private fun percentText(value: Double?): String {
    return if (value == null) "" else "(${String.format(Locale.US, "%.2f", value)}%)"
}

private fun formatNumber(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}