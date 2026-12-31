package com.alex.remihub.settings
import com.alex.remihub.ui.ModuleIntro

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

import com.alex.remihub.appupdate.AppReleaseInfo
import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.appupdate.AppUpdateRepository
import com.alex.remihub.getInstalledVersionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import com.alex.remihub.Screen
import com.alex.remihub.agent.AgentAccessPolicy
import com.alex.remihub.agent.PacePreferenceSettings
import com.alex.remihub.agent.PacePreferenceSource

internal data class SettingsIdentity(val name: String, val email: String?)

internal fun settingsIdentity(user: AuthenticatedUser, qaDisplayLabel: String?): SettingsIdentity =
    if (qaDisplayLabel != null) SettingsIdentity(qaDisplayLabel, null)
    else SettingsIdentity(user.display_name?.takeIf { it.isNotBlank() } ?: user.email,
        user.email.takeIf { !user.display_name.isNullOrBlank() })

@Composable
fun SettingsScreen(
    authenticatedUser: AuthenticatedUser,
    onSignOut: () -> Unit,
    onTileOrderClick: () -> Unit,
    onPoolMonitorClick: () -> Unit,
    canUsePool: Boolean = true,
    onAboutClick: () -> Unit,
    onPortalClick: () -> Unit,
    onUserManagementClick: () -> Unit,
    pacePreferences: PacePreferenceSource? = null,
    qaDisplayLabel: String? = null
) {
    val identity = settingsIdentity(authenticatedUser, qaDisplayLabel)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        ModuleIntro("RemiHub", "Settings", "Account, modules and app preferences")

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Signed in",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = identity.name,
                    style = MaterialTheme.typography.bodyLarge
                )
                identity.email?.let { email ->
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onSignOut) {
                    Text("Sign Out")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (pacePreferences != null) {
            PacePreferenceSettings(pacePreferences)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Tile Order Sub Screen Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            ListItem(
                headlineContent = {
                    Text("Tile Order")
                },
                supportingContent = {
                    Text("Show, hide, and reorder home screen tiles")
                },
                trailingContent = {
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                modifier = Modifier.clickable {
                    onTileOrderClick()
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (canUsePool) Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            ListItem(
                headlineContent = { Text("Pool Monitor") },
                supportingContent = { Text("Summer and winter scraping mode") },
                trailingContent = {
                    Text("›", style = MaterialTheme.typography.headlineSmall)
                },
                modifier = Modifier.clickable(onClick = onPoolMonitorClick)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (AgentAccessPolicy.isAdmin(authenticatedUser.role)) {
            SettingsEntry("Portal", "Public landing page links", onPortalClick)
            Spacer(modifier = Modifier.height(12.dp))
            SettingsEntry("User Management", "Enrolled users and module access", onUserManagementClick)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // "About" sub screen card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            ListItem(
                headlineContent = {
                    Text("About")
                },
                supportingContent = {
                    Text("Version, app updates, and app information")
                },
                trailingContent = {
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                modifier = Modifier.clickable {
                    onAboutClick()
                }
            )
        }
    }
}

@Composable
private fun SettingsEntry(title: String, description: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = { Text(description) },
            trailingContent = { Text("›", style = MaterialTheme.typography.headlineSmall) },
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}

@Composable
fun TileOrderScreen(defaultModules: List<ModuleConfig>, availableModules: List<ModuleConfig>,
    qaStore: ModuleSettingsStore? = null) {
    val context = LocalContext.current
    val repository = qaStore ?: remember(context) { SettingsRepository(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val itemSpacing = 6.dp
    val density = LocalDensity.current
    val itemSpacingPx = with(density) { itemSpacing.toPx() }
    val settings by repository
        .getModuleSettings(defaultModules)
        .collectAsState(initial = emptyList())

    val availableRoutes = availableModules.map { it.route }.toSet()
    val orderedSettings = settings.filter { it.route in availableRoutes }.sortedBy { it.sortOrder }
    var workingSettings by remember { mutableStateOf(emptyList<ModuleSettings>()) }
    var draggedRoute by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(orderedSettings, draggedRoute) {
        if (draggedRoute == null) {
            workingSettings = orderedSettings
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "Tile Order",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Show, hide, or reorder RemiHub modules on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            enabled = settings.isNotEmpty(),
            onClick = {
                scope.launch {
                    repository.saveModuleSettings(resetAvailableModules(settings, availableModules))
                }
            }
        ) {
            Text("Reset Default Order")
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(itemSpacing)
        ) {
            items(workingSettings, key = { it.route }) { setting ->
                val module = availableModules.firstOrNull { it.route == setting.route }
                    ?: return@items

                val isSettingsTile = setting.route == Screen.Settings.route
                val isDragging = draggedRoute == setting.route

                val currentIndex = workingSettings.indexOfFirst { it.route == setting.route }
                val draggedIndex = workingSettings.indexOfFirst { it.route == draggedRoute }
                val itemFullHeightPx = itemHeightPx + itemSpacingPx

                val targetIndex = if (draggedIndex != -1 && itemFullHeightPx > 0f) {
                    (draggedIndex + (dragOffsetY / itemFullHeightPx).roundToInt())
                        .coerceIn(0, workingSettings.lastIndex)
                } else {
                    draggedIndex
                }

                val targetOffsetY = when {
                    draggedRoute == null -> 0f
                    isDragging -> dragOffsetY
                    draggedIndex == -1 -> 0f
                    targetIndex > draggedIndex && currentIndex in (draggedIndex + 1)..targetIndex -> -itemFullHeightPx
                    targetIndex < draggedIndex && currentIndex in targetIndex until draggedIndex -> itemFullHeightPx
                    else -> 0f
                }

                val animatedOffsetY by animateFloatAsState(
                    targetValue = targetOffsetY,
                    label = "tileOrderOffset"
                )

                TileOrderRow(
                    module = module,
                    setting = setting,
                    isSettingsTile = isSettingsTile,
                    isDragging = isDragging,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged {
                            itemHeightPx = it.height.toFloat()
                        }
                        .graphicsLayer {
                            translationY = animatedOffsetY
                            scaleX = if (isDragging) 1.02f else 1f
                            scaleY = if (isDragging) 1.02f else 1f
                        }
                        .zIndex(if (isDragging) 1f else 0f),
                    onVisibleChange = { visible ->
                        scope.launch {
                            repository.saveModuleSettings(
                                settings.map {
                                    when (it.route) {
                                        Screen.Settings.route -> it.copy(visible = true)
                                        setting.route -> it.copy(visible = visible)
                                        else -> it
                                    }
                                }
                            )
                        }
                    },
                    onDragStart = {
                        draggedRoute = setting.route
                        dragOffsetY = 0f
                    },
                    onDragEnd = {
                        val fromIndex = workingSettings.indexOfFirst { it.route == setting.route }

                        if (fromIndex != -1 && itemHeightPx > 0f) {
                            val movedSlots = (dragOffsetY / (itemHeightPx + itemSpacingPx)).roundToInt()
                            val toIndex = (fromIndex + movedSlots)
                                .coerceIn(0, workingSettings.lastIndex)

                            val reorderedSettings = workingSettings.toMutableList().also {
                                val dragged = it.removeAt(fromIndex)
                                it.add(toIndex, dragged)
                            }

                            scope.launch {
                                repository.saveModuleSettings(
                                    reorderAvailableModules(settings, reorderedSettings)
                                )
                            }
                        }

                        draggedRoute = null
                        dragOffsetY = 0f
                    },
                    onDrag = { deltaY ->
                        dragOffsetY += deltaY
                    }
                )
            }
        }
    }
}

@Composable
private fun TileOrderRow(
    module: ModuleConfig,
    setting: ModuleSettings,
    isSettingsTile: Boolean,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    onVisibleChange: (Boolean) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onDrag: (Float) -> Unit
) {
    val cardElevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        label = "tileCardElevation"
    )

    val cardColor by animateColorAsState(
        targetValue = if (isDragging) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        label = "tileCardColor"
    )

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "⋮⋮",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .pointerInput(setting.route) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.y)
                            }
                        )
                    }
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Switch(
                checked = if (isSettingsTile) true else setting.visible,
                enabled = !isSettingsTile,
                onCheckedChange = onVisibleChange
            )
        }
    }
}

@Composable
fun AboutScreen(
    initialAvailableUpdate: AppReleaseInfo?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var availableUpdate by remember { mutableStateOf(initialAvailableUpdate) }
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "About",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "RemiHub",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = getInstalledVersionLabel(context),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "App Update",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (availableUpdate == null) {
                    Text("No update currently available.")
                } else {
                    Text("Update available: version ${availableUpdate!!.version_name}")
                }

                statusMessage?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    enabled = !isChecking && !isDownloading,
                    onClick = {
                        scope.launch {
                            isChecking = true
                            statusMessage = "Checking for update..."

                            val update = withContext(Dispatchers.IO) {
                                AppUpdateRepository.checkForUpdate(context)
                            }

                            availableUpdate = update
                            statusMessage = if (update == null) {
                                "RemiHub is up to date."
                            } else {
                                "Version ${update.version_name} is available."
                            }

                            isChecking = false
                        }
                    }
                ) {
                    Text(if (isChecking) "Checking..." else "Check for Update")
                }

                if (availableUpdate != null) {
                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        enabled = !isChecking && !isDownloading,
                        onClick = {
                            scope.launch {
                                isDownloading = true
                                statusMessage = "Downloading update..."

                                val result = withContext(Dispatchers.IO) {
                                    AppUpdateRepository.downloadAndInstallUpdate(
                                        context,
                                        availableUpdate!!
                                    )
                                }

                                statusMessage = result.fold(
                                    onSuccess = { "Update downloaded. Continue installation." },
                                    onFailure = { "Update failed: ${it.message ?: "Unknown error"}" }
                                )

                                isDownloading = false
                            }
                        }
                    ) {
                        Text(if (isDownloading) "Downloading..." else "Download Update")
                    }
                }
            }
        }
    }
}
