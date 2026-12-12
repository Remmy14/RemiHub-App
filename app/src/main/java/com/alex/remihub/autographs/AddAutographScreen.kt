package com.alex.remihub.autographs
import com.alex.remihub.ui.ModuleIntro

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.alex.remihub.R
import com.alex.remihub.common.RetrofitClient
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import kotlin.math.roundToInt

private val api get() = RetrofitClient.autographService
private val views = listOf("front", "right", "back", "left")

private fun errorMessage(e: Exception): String = when (e) {
    is IllegalArgumentException -> e.message ?: "Invalid photograph."
    is HttpException -> when (e.code()) {
        409 -> "That item already exists or cannot be changed after signatures were placed."
        400, 422 -> "The selected value or photograph was rejected. Check the fields and try again."
        401, 403 -> "Sign in again to access this collection."
        404 -> "The requested item is no longer available. Refresh and try again."
        else -> "Server error (${e.code()}). Try again."
    }
    else -> "Connection failed. Try again."
}

private fun photoUrl(path: String?) = photoPath(path)?.let { RetrofitClient.BASE_URL.trimEnd('/') + it }

@Composable
private fun PrivatePhoto(path: String?, description: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    val url = photoUrl(path)
    var failed by remember(url) { mutableStateOf(false) }
    if (url == null || failed) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Text(if (failed) "Photo unavailable" else "No photograph")
        }
    } else {
        AsyncImage(
            model = ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED).build(),
            imageLoader = loader, contentDescription = description,
            contentScale = ContentScale.Fit, modifier = modifier,
            onError = { failed = true }
        )
    }
}

@Composable
fun AddAutographScreen(initialHelmetId: String? = null, onHelmetSelected: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var helmets by remember { mutableStateOf<List<Helmet>?>(null) }
    var helmetListError by remember { mutableStateOf<String?>(null) }
    var selectedHelmetId by rememberSaveable { mutableStateOf(initialHelmetId) }
    val helmet = helmets?.firstOrNull { it.id == selectedHelmetId }
    var helmetMenu by remember { mutableStateOf(false) }
    var showCreateHelmet by remember { mutableStateOf(false) }
    var createYear by remember { mutableStateOf("") }
    var createName by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }
    var creatingHelmet by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<ScopedAutograph>?>(null) }
    var images by remember { mutableStateOf<List<HelmetImage>>(emptyList()) }
    var helmetStats by remember { mutableStateOf<HelmetStats?>(null) }
    var collectionStats by remember { mutableStateOf<CollectionStats?>(null) }
    var drivers by remember { mutableStateOf<List<Driver>?>(null) }
    var driverError by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf("front") }
    var selectedX by remember { mutableStateOf<Double?>(null) }
    var selectedY by remember { mutableStateOf<Double?>(null) }
    var placementImage by remember { mutableStateOf<PlacementImage?>(null) }
    var selectedEntry by remember { mutableStateOf<ScopedAutograph?>(null) }
    var highlightId by remember { mutableStateOf<Int?>(null) }
    var showSignatures by remember { mutableStateOf(false) }
    var driverQuery by rememberSaveable { mutableStateOf("") }
    var chosenDriverId by rememberSaveable { mutableStateOf<String?>(null) }
    var newDriver by remember { mutableStateOf(false) }
    var newDriverName by rememberSaveable { mutableStateOf("") }
    var signedDate by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var signaturePhoto by remember { mutableStateOf<Uri?>(null) }
    var draftRevision by remember { mutableStateOf(0L) }
    var autographPhotoTransfer by remember { mutableStateOf(AutographPhotoTransfer()) }
    var photoChoice by remember { mutableStateOf(false) }
    var uploadView by remember { mutableStateOf<String?>(null) }
    var helmetPhotoTransfer by remember { mutableStateOf(HelmetPhotoTransfer()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraForHelmet by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var deletePending by remember { mutableStateOf<ScopedAutograph?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf("helmet") }
    var historyDriverId by rememberSaveable { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf<List<DriverHistoryItem>?>(null) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var historyReturn by rememberSaveable { mutableStateOf(false) }
    var historyOrigin by rememberSaveable { mutableStateOf("directory") }
    var photoViewerPath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoReturnPage by rememberSaveable { mutableStateOf("helmet") }
    var renameOpen by remember { mutableStateOf(false) }
    var renameValue by remember { mutableStateOf("") }
    var mergeOpen by remember { mutableStateOf(false) }
    var mergeTargetId by remember { mutableStateOf<String?>(null) }
    var managingDriver by remember { mutableStateOf(false) }
    var pendingHelmetId by remember { mutableStateOf<String?>(null) }
    var pendingView by remember { mutableStateOf<String?>(null) }
    var pendingHighlightId by remember { mutableStateOf<Int?>(null) }
    var pendingHistoryNavigation by remember { mutableStateOf(false) }

    fun clearDraft() {
        draftRevision += 1
        selectedX = null; selectedY = null; placementImage = null
        chosenDriverId = null; driverQuery = ""
        newDriver = false; newDriverName = ""; signedDate = ""; notes = ""; signaturePhoto = null
        selectedEntry = null; highlightId = null; showSignatures = false; actionError = null
    }
    fun hasDraft(): Boolean = selectedX != null || selectedY != null || chosenDriverId != null ||
        newDriverName.isNotBlank() || signedDate.isNotBlank() || notes.isNotBlank() || signaturePhoto != null ||
        autographPhotoTransfer.pending?.draftRevision == draftRevision
    fun changeHelmet(id: String, nextView: String = "front") {
        selectedHelmetId = id; onHelmetSelected(id)
        view = nextView; entries = null; images = emptyList(); helmetStats = null
        loadError = null; notice = null; clearDraft()
    }
    fun requestHelmet(id: String, nextView: String = "front") {
        if (id == selectedHelmetId && nextView == view) return
        if (hasDraft()) {
            pendingHelmetId = id; pendingView = nextView
            pendingHighlightId = null; pendingHistoryNavigation = false
        }
        else changeHelmet(id, nextView)
    }
    fun refreshAll() { refresh += 1 }
    fun invalidatePlacement(target: HelmetPhotoTarget) {
        if (placementImage?.invalidatedBy(target) == true) {
            selectedX = null; selectedY = null; placementImage = null
            notice = "Location cleared before changing the photograph. Tap again to place this autograph."
        }
    }
    fun beginHelmetPhotoPicker(): Boolean {
        val id = selectedHelmetId ?: return false
        val targetView = uploadView ?: return false
        val previousPath = images.firstOrNull { it.helmet_view == targetView }?.image_path
        val target = HelmetPhotoTarget(id, targetView, previousPath)
        val next = helmetPhotoTransfer.start(target) ?: return false
        helmetPhotoTransfer = next
        actionError = null
        invalidatePlacement(target)
        return true
    }
    fun completeHelmetPicker(uri: Uri?) {
        if (uri == null) {
            helmetPhotoTransfer = helmetPhotoTransfer.cancelPicker()
            return
        }
        val accepted = helmetPhotoTransfer.acceptPickerResult() ?: return
        helmetPhotoTransfer = accepted.first
        val target = accepted.second
        scope.launch {
            try {
                val updated = api.uploadHelmetImage(
                    target.helmetId, target.view, uriToMultipartBodyPart(context, uri)
                )
                if (selectedHelmetId == target.helmetId) {
                    invalidatePlacement(target)
                    images = images.filterNot { it.helmet_view == target.view } + updated
                    entries = null
                    refreshAll()
                } else {
                    val year = helmets?.firstOrNull { it.id == target.helmetId }?.year?.toString() ?: "previous"
                    notice = "Photograph uploaded to the $year helmet."
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val year = helmets?.firstOrNull { it.id == target.helmetId }?.year?.toString() ?: "selected"
                actionError = "$year ${target.view} photograph: ${errorMessage(e)}"
            } finally {
                helmetPhotoTransfer = helmetPhotoTransfer.finish(target)
            }
        }
    }

    fun beginAutographPhotoPicker(): Boolean {
        val id = selectedHelmetId ?: return false
        autographPhotoTransfer = autographPhotoTransfer.start(AutographPhotoTarget(id, view, draftRevision)) ?: return false
        return true
    }
    fun completeAutographPhotoPicker(uri: Uri?) {
        val (next, accepted) = autographPhotoTransfer.consume(selectedHelmetId, view, draftRevision)
        autographPhotoTransfer = next
        if (accepted && uri != null) signaturePhoto = uri
    }
    val signaturePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        completeAutographPhotoPicker(uri)
    }
    val helmetPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        completeHelmetPicker(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (cameraForHelmet) completeHelmetPicker(uri.takeIf { success })
        else completeAutographPhotoPicker(uri.takeIf { success })
        cameraForHelmet = false
    }
    fun launchCamera(forHelmet: Boolean) {
        if (!forHelmet && !beginAutographPhotoPicker()) return
        val uri = try { createTempImageUri(context) }
        catch (e: Exception) {
            if (!forHelmet) autographPhotoTransfer = autographPhotoTransfer.cancel()
            actionError = errorMessage(e); return
        }
        if (forHelmet && !beginHelmetPhotoPicker()) return
        cameraForHelmet = forHelmet
        pendingCameraUri = uri
        uploadView = null
        try { camera.launch(uri) }
        catch (e: Exception) {
            if (forHelmet) helmetPhotoTransfer = helmetPhotoTransfer.cancelPicker()
            else autographPhotoTransfer = autographPhotoTransfer.cancel()
            pendingCameraUri = null; cameraForHelmet = false
            actionError = errorMessage(e)
        }
    }

    LaunchedEffect(refresh) {
        try {
            helmets = api.helmets().sortedWith(compareByDescending<Helmet> { it.year }.thenBy { it.id })
            helmetListError = null
            if (selectedHelmetId == null || helmets?.none { it.id == selectedHelmetId } == true) {
                selectedHelmetId = helmets?.firstOrNull()?.id
                selectedHelmetId?.let(onHelmetSelected)
            }
        } catch (e: Exception) { if (e is CancellationException) throw e; helmetListError = errorMessage(e) }
        try { collectionStats = api.collectionStats() } catch (e: Exception) { if (e is CancellationException) throw e; actionError = errorMessage(e) }
        try { drivers = api.drivers(); driverError = null } catch (e: Exception) { if (e is CancellationException) throw e; driverError = errorMessage(e) }
    }
    LaunchedEffect(selectedHelmetId, refresh) {
        val id = selectedHelmetId ?: return@LaunchedEffect
        entries = null; helmetStats = null; loadError = null
        try {
            val loadedEntries = api.autographs(id)
            val loadedImages = api.images(id)
            val stats = api.helmetStats(id)
            if (selectedHelmetId == id) {
                entries = loadedEntries; images = loadedImages; helmetStats = stats
                val currentImagePath = loadedImages.firstOrNull { it.helmet_view == view }?.image_path
                if (placementImage != null && placementImage?.matches(id, view, currentImagePath) != true) {
                    selectedX = null; selectedY = null; placementImage = null
                    notice = "The helmet photograph changed. Tap again to choose a location."
                }
                if (highlightId != null && loadedEntries.none { it.id == highlightId }) highlightId = null
            }
        } catch (e: Exception) { if (e is CancellationException) throw e; if (selectedHelmetId == id) loadError = errorMessage(e) }
    }
    LaunchedEffect(historyDriverId, page, refresh) {
        val id = historyDriverId ?: return@LaunchedEffect
        if (page != "history") return@LaunchedEffect
        history = null; historyError = null
        try {
            val rows = api.history(id)
            if (historyDriverId == id && page == "history") history = rows
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (historyDriverId == id && page == "history") historyError = errorMessage(e)
        }
    }
    BackHandler(enabled = page != "helmet" || historyReturn) {
        when (page) {
            "photo" -> page = photoReturnPage
            "history" -> { page = historyOrigin; if (historyOrigin == "directory") historyDriverId = null }
            "directory" -> page = "helmet"
            else -> { page = "history"; historyReturn = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ModuleIntro("The collection", "Indy 500 Autographs", "Helmets and driver signatures")
        when (page) {
            "photo" -> {
                TextButton(onClick = { page = photoReturnPage }) { Text("← Back") }
                PrivatePhoto(photoViewerPath, "Autograph photograph", Modifier.fillMaxWidth().height(460.dp))
            }
            "directory", "history" -> {
                if (page == "directory") {
                    TextButton(onClick = { page = "helmet" }) { Text("← Helmet") }
                    Text("Driver Directory", style = MaterialTheme.typography.titleLarge)
                    if (driverError != null) {
                        Text(driverError!!, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { refreshAll() }) { Text("Retry drivers") }
                    } else DriverDirectory(drivers, { id ->
                        history = null; historyDriverId = id; historyOrigin = "directory"; page = "history"
                    })
                } else {
                    TextButton(onClick = {
                        page = historyOrigin
                        if (historyOrigin == "directory") historyDriverId = null
                    }) { Text(if (historyOrigin == "helmet") "← Helmet" else "← Drivers") }
                    val driver = drivers?.firstOrNull { it.id == historyDriverId }
                    Text(driver?.display_name ?: "Driver History", style = MaterialTheme.typography.titleLarge)
                    if (historyError != null) {
                        Text(historyError!!, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { refreshAll() }) { Text("Retry") }
                    } else if (history == null) CircularProgressIndicator()
                    else {
                        val rows = history.orEmpty()
                        Text("${rows.size} Autographs | ${rows.map { it.helmet_id }.distinct().size} Helmets")
                        if (rows.isEmpty()) Text("No autographs recorded for this driver.")
                        rows.forEach { item ->
                            ElevatedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${item.helmet_year} — ${item.helmet_name} — ${item.helmet_view.replaceFirstChar { it.uppercase() }}")
                                    item.date_signed?.let { Text("Signed: $it") }
                                    item.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                                    if (photoPath(item.image_url ?: item.image_path) != null) {
                                        PrivatePhoto(item.image_url ?: item.image_path, "${item.driver_name} autograph", Modifier.fillMaxWidth().height(110.dp))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (photoPath(item.image_url ?: item.image_path) != null) TextButton(onClick = {
                                            photoViewerPath = item.image_url ?: item.image_path; photoReturnPage = "history"; page = "photo"
                                        }) { Text("View Photo") }
                                        TextButton(onClick = {
                                            if (hasDraft()) {
                                                pendingHelmetId = item.helmet_id; pendingView = item.helmet_view
                                                pendingHighlightId = item.id; pendingHistoryNavigation = true
                                            } else {
                                                historyReturn = true; page = "helmet"
                                                changeHelmet(item.helmet_id, item.helmet_view)
                                                highlightId = item.id
                                            }
                                        }) { Text("View on Helmet") }
                                    }
                                }
                            }
                        }
                    }
                    Row {
                        TextButton(onClick = { renameValue = driver?.display_name.orEmpty(); renameOpen = true }) { Text("Rename") }
                        TextButton(onClick = { mergeOpen = true }) { Text("Merge identities") }
                    }
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Helmet: ", style = MaterialTheme.typography.titleMedium)
                    Box {
                        Button(onClick = { helmetMenu = true }, enabled = !isSubmitting) {
                            Text(helmet?.let { "${it.year} ▼" } ?: "Select ▼")
                        }
                        DropdownMenu(expanded = helmetMenu, onDismissRequest = { helmetMenu = false }) {
                            helmets.orEmpty().forEach { option ->
                                DropdownMenuItem(text = { Text("${option.year} — ${option.display_name}") }, onClick = {
                                    helmetMenu = false; requestHelmet(option.id)
                                })
                            }
                            DropdownMenuItem(text = { Text("+ Add New Helmet") }, onClick = {
                                helmetMenu = false
                                if (hasDraft()) {
                                    pendingHelmetId = "__create__"
                                    pendingHighlightId = null; pendingHistoryNavigation = false
                                } else showCreateHelmet = true
                            })
                        }
                    }
                    TextButton(onClick = { page = "directory" }) { Text("Drivers") }
                }
                if (helmetListError != null) {
                    Text(helmetListError!!, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { refreshAll() }) { Text("Retry helmets") }
                } else if (helmets == null) CircularProgressIndicator()
                else if (helmets!!.isEmpty()) Text("No helmets yet. Add a helmet to begin.")
                if (collectionStats != null) Text("Collection: ${collectionStats!!.total_helmets} helmets · ${collectionStats!!.total_signatures} autographs · ${collectionStats!!.unique_signers} signers")
                notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                if (helmet != null) {
                    if (helmetStats != null) Text("${helmet.display_name}: ${helmetStats!!.total_signatures} autographs · ${helmetStats!!.unique_signers} signers")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        views.forEach { option ->
                            Button(onClick = {
                                if (option != view) {
                                    if (hasDraft()) {
                                        pendingHelmetId = helmet.id; pendingView = option
                                        pendingHighlightId = null; pendingHistoryNavigation = false
                                    }
                                    else {
                                        view = option; clearDraft()
                                    }
                                }
                            }, enabled = !isSubmitting, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) {
                                Text(option.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (loadError != null) {
                        Text(loadError!!, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { refreshAll() }) { Text("Retry collection") }
                    } else if (entries == null) CircularProgressIndicator()
                    else {
                        val image = images.firstOrNull { it.helmet_view == view }
                        HelmetTapSelector(
                            helmet = helmet, currentView = view, image = image,
                            existingAutographs = entries.orEmpty().filter { it.helmet_view == view },
                            selectedX = selectedX, selectedY = selectedY, highlightId = highlightId,
                            onPointSelected = { x, y ->
                                selectedX = x; selectedY = y
                                placementImage = PlacementImage(helmet.id, view, image?.image_path)
                                highlightId = null
                            },
                            onAutographSelected = { selectedEntry = it },
                            modifier = Modifier.fillMaxWidth().height(280.dp)
                        )
                        val visibleSignatures = entries.orEmpty().filter { it.helmet_view == view }
                        if (visibleSignatures.isNotEmpty()) {
                            TextButton(onClick = { showSignatures = !showSignatures }) {
                                Text(if (showSignatures) "Hide signatures on this view" else "Browse signatures on this view")
                            }
                            if (showSignatures) visibleSignatures.forEach { signature ->
                                TextButton(onClick = { selectedEntry = signature }, modifier = Modifier.fillMaxWidth()) {
                                    Text("${signature.driver_name} · autograph ${signature.id}")
                                }
                            }
                        }
                        if (!helmet.uses_legacy_images) {
                            val signed = entries.orEmpty().any { it.helmet_view == view }
                            if (image == null) Text("Add a $view helmet photograph before placing signatures.")
                            Button(onClick = { uploadView = view; photoChoice = true }, enabled = !signed && !helmetPhotoTransfer.busy && !isSubmitting) {
                                Text(if (image == null) "Add $view photograph" else "Replace $view photograph")
                            }
                            if (signed) Text("This view's photograph is locked because signatures are positioned on it.")
                        }
                        if (helmetPhotoTransfer.busy) Text("Selecting or uploading helmet photograph…")
                        if (entries!!.isEmpty()) Text("No autographs on this helmet yet.")
                        Text("Tap the helmet to mark an autograph location.")
                        if (selectedX != null) Text("Location selected")
                        DriverSelector(drivers, driverQuery, { driverQuery = it; chosenDriverId = null },
                            chosenDriverId, { id -> chosenDriverId = id; newDriver = false },
                            newDriver, { newDriver = it; chosenDriverId = null },
                            newDriverName, { newDriverName = it })
                        if (driverError != null) {
                            Text(driverError!!, color = MaterialTheme.colorScheme.error)
                            Button(onClick = { refreshAll() }) { Text("Retry drivers") }
                        }
                        OutlinedTextField(signedDate, { signedDate = it }, label = { Text("Date Signed (YYYY-MM-DD, optional)") }, modifier = Modifier.fillMaxWidth(), isError = !validSigningDate(signedDate))
                        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { uploadView = null; photoChoice = true }, enabled = !isSubmitting && !autographPhotoTransfer.busy) { Text(if (signaturePhoto == null) "Add autograph photo (optional)" else "Change autograph photo") }
                        if (signaturePhoto != null) {
                            PrivatePhotoUri(signaturePhoto!!)
                            TextButton(onClick = { signaturePhoto = null; draftRevision += 1 }) { Text("Remove photo") }
                        }
                        if (actionError != null) Text(actionError!!, color = MaterialTheme.colorScheme.error)
                        val name = normalizedDriverName(newDriverName)
                        Button(onClick = {
                            val id = selectedHelmetId ?: return@Button
                            val x = selectedX ?: return@Button; val y = selectedY ?: return@Button
                            if (isSubmitting || helmetPhotoTransfer.busy || autographPhotoTransfer.busy) return@Button
                            val currentPath = images.firstOrNull { it.helmet_view == view }?.image_path
                            if (placementImage?.matches(id, view, currentPath) != true) {
                                selectedX = null; selectedY = null; placementImage = null
                                actionError = "The helmet photograph changed. Tap it again before saving."
                                return@Button
                            }
                            val submitView = view
                            val submitPhoto = signaturePhoto
                            val submitDriverId = chosenDriverId
                            val submitNewDriver = newDriver
                            val submitName = name
                            val submitDate = signedDate.trim().ifBlank { null }
                            val submitNotes = notes.trim().ifBlank { null }
                            isSubmitting = true; actionError = null
                            scope.launch {
                                var createStarted = false
                                try {
                                    val path = submitPhoto?.let { api.uploadAutographImage(uriToMultipartBodyPart(context, it)).image_path }
                                    createStarted = true
                                    val saved = api.createAutograph(id, ScopedAutographCreate(
                                        driver_id = if (submitNewDriver) null else submitDriverId,
                                        driver_name = if (submitNewDriver) submitName else null,
                                        helmet_view = submitView, x_percent = x, y_percent = y,
                                        image_path = path, date_signed = submitDate,
                                        notes = submitNotes
                                    ))
                                    if (selectedHelmetId == id) { clearDraft(); highlightId = saved.id }
                                    refreshAll()
                                } catch (e: Exception) {
                                    actionError = if (createStarted) "Save result is uncertain. Check this helmet before trying again. ${errorMessage(e)}" else errorMessage(e)
                                    if (createStarted) refreshAll()
                                }
                                finally { isSubmitting = false }
                            }
                        }, enabled = !isSubmitting && !helmetPhotoTransfer.busy && !autographPhotoTransfer.busy && selectedX != null && selectedY != null &&
                            placementImage?.matches(helmet.id, view, image?.image_path) == true &&
                            (if (newDriver) name.isNotBlank() && name.length <= 200 else chosenDriverId != null) && validSigningDate(signedDate)) {
                            Text(if (isSubmitting) "Saving…" else "Save Autograph")
                        }
                    }
                }
            }
        }
    }
    if (pendingHelmetId != null) AlertDialog(
        onDismissRequest = {
            pendingHelmetId = null; pendingView = null; pendingHighlightId = null; pendingHistoryNavigation = false
        },
        title = { Text("Discard unfinished autograph?") },
        text = { Text("Changing helmets or views will discard the current entry.") },
        confirmButton = { TextButton(onClick = {
            val id = pendingHelmetId!!; val nextView = pendingView ?: "front"
            val destinationHighlight = pendingHighlightId
            val fromHistory = pendingHistoryNavigation
            pendingHelmetId = null; pendingView = null
            pendingHighlightId = null; pendingHistoryNavigation = false
            if (id == "__create__") { clearDraft(); showCreateHelmet = true }
            else if (id == selectedHelmetId) { view = nextView; clearDraft() }
            else changeHelmet(id, nextView)
            if (fromHistory) { historyReturn = true; page = "helmet"; highlightId = destinationHighlight }
        }) { Text("Discard and switch") } },
        dismissButton = { TextButton(onClick = {
            pendingHelmetId = null; pendingView = null; pendingHighlightId = null; pendingHistoryNavigation = false
        }) { Text("Keep editing") } }
    )
    if (showCreateHelmet) AlertDialog(
        onDismissRequest = { if (!creatingHelmet) showCreateHelmet = false },
        title = { Text("Add New Helmet") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(createYear, { createYear = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true)
            OutlinedTextField(createName, { createName = it }, label = { Text("Display name (optional)") }, singleLine = true)
            if (createError != null) Text(createError!!, color = MaterialTheme.colorScheme.error)
        } },
        confirmButton = { Button(onClick = {
            val year = createYear.toIntOrNull() ?: return@Button
            if (year !in 1911..9999) { createError = "Enter a year from 1911 to 9999."; return@Button }
            if (helmets.orEmpty().any { it.year == year }) { createError = "A helmet for this year already exists."; return@Button }
            val name = createName.trim().ifBlank { "$year Helmet" }
            if (name.length > 200) { createError = "Name must be 200 characters or less."; return@Button }
            creatingHelmet = true; createError = null
            scope.launch {
                try {
                    val created = api.createHelmet(HelmetCreate(year, name))
                    helmets = (helmets.orEmpty() + created).sortedByDescending { it.year }
                    showCreateHelmet = false; createYear = ""; createName = ""
                    changeHelmet(created.id)
                    refreshAll()
                    notice = "Helmet created. Add photographs for each view to begin."
                } catch (e: Exception) { createError = errorMessage(e) }
                finally { creatingHelmet = false }
            }
        }, enabled = !creatingHelmet && createYear.length == 4) { Text(if (creatingHelmet) "Creating…" else "Create") } },
        dismissButton = { TextButton(onClick = { showCreateHelmet = false }, enabled = !creatingHelmet) { Text("Cancel") } }
    )
    if (photoChoice) AlertDialog(
        onDismissRequest = { photoChoice = false }, title = { Text(if (uploadView == null) "Autograph photo" else "${uploadView!!.replaceFirstChar { it.uppercase() }} helmet photo") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                photoChoice = false
                if (uploadView == null && beginAutographPhotoPicker()) {
                    try { signaturePicker.launch("image/*") }
                    catch (e: Exception) {
                        autographPhotoTransfer = autographPhotoTransfer.cancel()
                        actionError = errorMessage(e)
                    }
                }
                else if (beginHelmetPhotoPicker()) {
                    uploadView = null
                    try { helmetPicker.launch("image/*") }
                    catch (e: Exception) {
                        helmetPhotoTransfer = helmetPhotoTransfer.cancelPicker()
                        actionError = errorMessage(e)
                    }
                }
            }) { Text("Choose from gallery") }
            Button(onClick = { photoChoice = false; launchCamera(uploadView != null) }) { Text("Take photograph") }
            Text("JPEG, PNG, or WebP; maximum 5 MB.")
        } }, confirmButton = { TextButton(onClick = { photoChoice = false }) { Text("Cancel") } }
    )
    selectedEntry?.let { entry ->
        AlertDialog(onDismissRequest = { selectedEntry = null },
            title = { Text(entry.driver_name) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${helmet?.year ?: "Helmet"} — ${entry.helmet_view.replaceFirstChar { it.uppercase() }}")
                if (photoPath(entry.image_path) != null) {
                    PrivatePhoto(entry.image_path, "Autograph photograph", Modifier.fillMaxWidth().height(160.dp))
                    TextButton(onClick = { photoViewerPath = entry.image_path; photoReturnPage = "helmet"; selectedEntry = null; page = "photo" }) { Text("View Photo") }
                }
                entry.date_signed?.let { Text("Signed: $it") }
                entry.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                TextButton(onClick = {
                    history = null; historyDriverId = entry.driver_id; historyOrigin = "helmet"
                    selectedEntry = null; page = "history"
                }) { Text("Driver History") }
            } },
            dismissButton = { TextButton(onClick = { deletePending = entry }) { Text("Delete Autograph") } },
            confirmButton = { TextButton(onClick = { selectedEntry = null }) { Text("Close") } })
    }
    deletePending?.let { entry ->
        AlertDialog(onDismissRequest = { if (!deleting) deletePending = null }, title = { Text("Delete Autograph?") },
            text = { Text("Delete this signature and its photo? Other autographs and the shared driver remain.") },
            confirmButton = { Button(onClick = {
                if (deleting) return@Button
                deleting = true
                scope.launch {
                    try { api.deleteAutograph(entry.id); deletePending = null; selectedEntry = null; refreshAll() }
                    catch (e: Exception) { actionError = errorMessage(e); deletePending = null }
                    finally { deleting = false }
                }
            }, enabled = !deleting) { Text(if (deleting) "Deleting…" else "Delete") } },
            dismissButton = { TextButton(onClick = { deletePending = null }, enabled = !deleting) { Text("Cancel") } })
    }
    if (renameOpen) AlertDialog(onDismissRequest = { renameOpen = false }, title = { Text("Correct driver name") },
        text = { Column {
            OutlinedTextField(renameValue, { renameValue = it }, label = { Text("Name") })
            actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { Button(onClick = {
            val id = historyDriverId ?: return@Button
            managingDriver = true
            scope.launch {
                try { api.renameDriver(id, DriverName(normalizedDriverName(renameValue))); renameOpen = false; refreshAll() }
                catch (e: Exception) { actionError = errorMessage(e) }
                finally { managingDriver = false }
            }
        }, enabled = !managingDriver && normalizedDriverName(renameValue).length in 1..200) { Text("Save") } },
        dismissButton = { TextButton(onClick = { renameOpen = false }) { Text("Cancel") } })
    if (mergeOpen) AlertDialog(onDismissRequest = { mergeOpen = false }, title = { Text("Merge driver identities?") },
        text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            Text("Every autograph from this driver will move to the selected driver. This cannot be undone here.")
            drivers.orEmpty().filter { it.id != historyDriverId }.forEach { candidate ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mergeTargetId == candidate.id, onClick = { mergeTargetId = candidate.id })
                    Text(candidate.display_name, Modifier.clickable { mergeTargetId = candidate.id })
                }
            }
            actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { Button(onClick = {
            val source = historyDriverId ?: return@Button
            val target = mergeTargetId ?: return@Button
            managingDriver = true
            scope.launch {
                try {
                    api.mergeDriver(target, DriverMerge(source))
                    historyDriverId = target; history = null; mergeOpen = false; mergeTargetId = null; refreshAll()
                } catch (e: Exception) { actionError = errorMessage(e) }
                finally { managingDriver = false }
            }
        }, enabled = mergeTargetId != null && !managingDriver) { Text("Merge") } },
        dismissButton = { TextButton(onClick = { mergeOpen = false }) { Text("Cancel") } })
}

@Composable
private fun DriverSelector(
    drivers: List<Driver>?, query: String, onQuery: (String) -> Unit,
    selectedId: String?, onSelect: (String) -> Unit,
    newDriver: Boolean, onNewDriver: (Boolean) -> Unit,
    newName: String, onNewName: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Text("Driver Name", style = MaterialTheme.typography.titleMedium)
    if (newDriver) {
        OutlinedTextField(newName, onNewName, label = { Text("New Driver Name") }, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { onNewDriver(false) }) { Text("Select existing driver") }
    } else {
        Box {
            OutlinedTextField(query, { onQuery(it); expanded = true }, label = { Text("Search or select driver") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                trailingIcon = { TextButton(onClick = { expanded = true }) { Text("▼") } })
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                drivers.orEmpty().filter { it.display_name.contains(query.trim(), ignoreCase = true) }
                    .sortedBy { it.display_name.lowercase() }.forEach { driver ->
                        DropdownMenuItem(text = { Text(driver.display_name) }, onClick = {
                            onQuery(driver.display_name); onSelect(driver.id); expanded = false
                        })
                    }
                DropdownMenuItem(text = { Text("+ New Driver") }, onClick = { onNewDriver(true); expanded = false })
            }
        }
        if (drivers == null) Text("Loading drivers…")
        else if (selectedId == null) Text("Select a driver from the list, or add a new one.")
        TextButton(onClick = { onNewDriver(true) }) { Text("+ New Driver") }
    }
}

@Composable
private fun DriverDirectory(drivers: List<Driver>?, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(query, { query = it }, label = { Text("Search drivers") }, modifier = Modifier.fillMaxWidth())
    if (drivers == null) CircularProgressIndicator()
    else if (drivers.isEmpty()) Text("No drivers yet.")
    drivers.orEmpty().filter { it.display_name.contains(query.trim(), ignoreCase = true) }
        .sortedBy { it.display_name.lowercase() }.forEach { driver ->
            TextButton(onClick = { onOpen(driver.id) }, modifier = Modifier.fillMaxWidth()) { Text(driver.display_name) }
        }
}

@Composable
private fun PrivatePhotoUri(uri: Uri) {
    AsyncImage(model = uri, contentDescription = "Selected autograph photo", modifier = Modifier.fillMaxWidth().height(100.dp), contentScale = ContentScale.Fit)
}

@Composable
fun HelmetTapSelector(
    helmet: Helmet, currentView: String, image: HelmetImage?,
    existingAutographs: List<ScopedAutograph>, selectedX: Double?, selectedY: Double?,
    highlightId: Int?, onPointSelected: (Double, Double) -> Unit,
    onAutographSelected: (ScopedAutograph) -> Unit, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    var bitmapSize by remember(image?.image_url) { mutableStateOf<Pair<Float, Float>?>(null) }
    var imageFailed by remember(image?.image_url) { mutableStateOf(false) }
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        // Original 2026 positions are normalized to the old containing box. Do not migrate them.
        val bounds = if (helmet.uses_legacy_images) FittedImage(0f, 0f, width, height)
            else bitmapSize?.let { fittedImage(width, height, it.first, it.second) }
        Box(Modifier.fillMaxSize().pointerInput(helmet.id, currentView, bounds, existingAutographs, imageFailed) {
            detectTapGestures { offset ->
                val activeBounds = bounds ?: return@detectTapGestures
                if (imageFailed) return@detectTapGestures
                val nearest = existingAutographs.minByOrNull { item ->
                    val (x, y) = activeBounds.point(item.x_percent, item.y_percent)
                    (offset.x - x) * (offset.x - x) + (offset.y - y) * (offset.y - y)
                }
                if (nearest != null) {
                    val (x, y) = activeBounds.point(nearest.x_percent, nearest.y_percent)
                    val threshold = 18.dp.toPx()
                    if ((offset.x - x) * (offset.x - x) + (offset.y - y) * (offset.y - y) <= threshold * threshold) {
                        onAutographSelected(nearest)
                        return@detectTapGestures
                    }
                }
                activeBounds.normalized(offset.x, offset.y)?.let { onPointSelected(it.first, it.second) }
            }
        })
        if (helmet.uses_legacy_images) {
            Image(painterResource(currentView.drawableRes()), contentDescription = "$currentView helmet", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else if (image != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(photoUrl(image.image_url)).diskCachePolicy(CachePolicy.DISABLED).build(),
                imageLoader = loader, contentDescription = "$currentView helmet", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                onSuccess = { success ->
                    val size = success.painter.intrinsicSize
                    bitmapSize = if (size.width > 0 && size.height > 0) Pair(size.width, size.height) else null
                    imageFailed = false
                }, onError = { imageFailed = true; bitmapSize = null }
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No $currentView helmet photograph yet") }
        }
        if (imageFailed) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Helmet photograph unavailable") }
        if (bounds != null && !imageFailed) {
            existingAutographs.forEach { entry ->
                val (x, y) = bounds.point(entry.x_percent, entry.y_percent)
                Box(Modifier.offset { IntOffset(x.roundToInt() - 9.dp.roundToPx(), y.roundToInt() - 9.dp.roundToPx()) }
                    .size(18.dp).background(if (entry.id == highlightId) Color.Yellow else Color.Blue, CircleShape))
            }
            if (selectedX != null && selectedY != null) {
                val (x, y) = bounds.point(selectedX, selectedY)
                Box(Modifier.offset { IntOffset(x.roundToInt() - 10.dp.roundToPx(), y.roundToInt() - 10.dp.roundToPx()) }
                    .size(20.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            }
        }
    }
}

private fun String.drawableRes(): Int = when (this) {
    "right" -> R.drawable.helmet_right
    "back" -> R.drawable.helmet_back
    "left" -> R.drawable.helmet_left
    else -> R.drawable.helmet_front
}

private fun uriToMultipartBodyPart(context: Context, uri: Uri): MultipartBody.Part {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "image/jpeg"
    require(mime == "image/jpeg" || mime == "image/png" || mime == "image/webp") { "Unsupported image type" }
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not read photograph")
    require(bytes.size in 1..5 * 1024 * 1024) { "Photograph must be 5 MB or less" }
    val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
    return MultipartBody.Part.createFormData("file", "autograph_${System.currentTimeMillis()}.$extension", bytes.toRequestBody(mime.toMediaTypeOrNull()))
}

private fun createTempImageUri(context: Context): Uri {
    val file = File.createTempFile("autograph_photo_", ".jpg", context.cacheDir)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
