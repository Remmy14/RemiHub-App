package com.alex.remihub.autographs

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import android.net.Uri
import coil.compose.AsyncImage
import androidx.core.content.FileProvider
import java.io.File

import android.content.Context
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

import com.alex.remihub.R
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun AddAutographScreen() {
    var driverName by remember { mutableStateOf("") }
    var helmetView by remember { mutableStateOf("front") }
    var selectedX by remember { mutableStateOf<Double?>(null) }
    var selectedY by remember { mutableStateOf<Double?>(null) }
    var existingAutographs by remember { mutableStateOf<List<AutographEntry>>(emptyList()) }
    var selectedAutograph by remember { mutableStateOf<AutographEntry?>(null) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var showPhotoChoiceDialog by remember { mutableStateOf(false) }
    var pendingCameraImageUri by remember { mutableStateOf<Uri?>(null) }
    var autographPendingDelete by remember { mutableStateOf<AutographEntry?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Camera Launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            selectedImageUri = pendingCameraImageUri
        }
    }

    // Launch the Image Picker
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedImageUri = uri
    }

    // Load the autographs into memory
    LaunchedEffect(Unit) {
        existingAutographs = try {
            RetrofitClient.autographService.getAutographs()
        } catch (e: Exception) {
            Log.e("RemiHub", "Failed to load autographs", e)
            emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Add Autograph",
            style = MaterialTheme.typography.headlineMedium
        )

        OutlinedTextField(
            value = driverName,
            onValueChange = { driverName = it },
            label = { Text("Driver Name") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words
            )
        )

        Text(
            text = "Helmet View",
            style = MaterialTheme.typography.titleMedium
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("front", "right", "back", "left").forEach { view ->
                Button(
                    onClick = {
                        helmetView = view
                        selectedX = null
                        selectedY = null
                    },
                    colors = if (helmetView == view) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.outlinedButtonColors()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Text(
                        text = view.replaceFirstChar { it.uppercase() },
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
        Text(
            text = "Tap the helmet location",
            style = MaterialTheme.typography.titleMedium
        )

        HelmetTapSelector(
            currentView = helmetView.toHelmetView(),
            existingAutographs = existingAutographs.filter {
                it.helmet_view.equals(helmetView, ignoreCase = true)
            },
            selectedX = selectedX,
            selectedY = selectedY,
            onPointSelected = { x, y ->
                selectedX = x
                selectedY = y
            },
            onAutographSelected = { autograph ->
                selectedAutograph = autograph
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
        )

        // Selected Autograph Popup (shows photo etc.)
        selectedAutograph?.let { autograph ->
            AlertDialog(
                onDismissRequest = { selectedAutograph = null },
                title = {
                    Text(autograph.driver_name)
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val imageUrl = RetrofitClient.BASE_URL.trimEnd('/') + autograph.image_path

                        AsyncImage(
                            model = imageUrl,
                            contentDescription = "Autograph photo",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentScale = ContentScale.Crop
                        )

                        Text("View: ${autograph.helmet_view.replaceFirstChar { it.uppercase() }}")
                        Text("Location: x=${"%.2f".format(autograph.x_percent)}, y=${"%.2f".format(autograph.y_percent)}")
                    }
                },
                dismissButton = {
                    Button(
                        onClick = {
                            autographPendingDelete = autograph
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Delete")
                    }
                },
                confirmButton = {
                    Button(onClick = { selectedAutograph = null }) {
                        Text("Close")
                    }
                }
            )

            // Delete Confirmation
            autographPendingDelete?.let { autograph ->
                AlertDialog(
                    onDismissRequest = { autographPendingDelete = null },
                    title = { Text("Delete Autograph?") },
                    text = {
                        Text("Are you sure you want to delete ${autograph.driver_name}? This will remove the database entry and photo.")
                    },
                    dismissButton = {
                        Button(onClick = { autographPendingDelete = null }) {
                            Text("No")
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                scope.launch {
                                    try {
                                        RetrofitClient.autographService.deleteAutograph(autograph.id)

                                        existingAutographs = RetrofitClient.autographService.getAutographs()
                                        selectedAutograph = null
                                        autographPendingDelete = null

                                        Toast.makeText(context, "Autograph deleted", Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        Log.e("RemiHub", "Failed to delete autograph", e)
                                        Toast.makeText(context, "Failed to delete autograph", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Yes, Delete")
                        }
                    }
                )
            }
        }

        Text(
            text = if (selectedX != null && selectedY != null) {
                "Selected: x=${"%.2f".format(selectedX)}, y=${"%.2f".format(selectedY)}"
            } else {
                "No location selected yet"
            },
            style = MaterialTheme.typography.bodyMedium
        )

        // Select Photo Button
        Button(
            // onClick = { imagePickerLauncher.launch("image/*") },
            onClick = { showPhotoChoiceDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (selectedImageUri == null) {
                    "Select Autograph Photo"
                } else {
                    "Photo Selected"
                }
            )
        }

        // Submit Autograph Button
        Button(
            onClick = {
                val x = selectedX
                val y = selectedY

                if (driverName.isBlank() || x == null || y == null) {
                    Toast.makeText(
                        context,
                        "Enter a driver name and tap a helmet location.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@Button
                }

                scope.launch {
                    try {
                        isSubmitting = true

                        val uploadedPath = if (selectedImageUri != null) {
                            val filePart = uriToMultipartBodyPart(context, selectedImageUri!!)
                            val uploadResponse = RetrofitClient.autographService.uploadAutographImage(filePart)
                            uploadResponse.image_path
                        } else {
                            ""
                        }

                        val entry = AutographCreate(
                            driver_name = driverName,
                            image_path = uploadedPath,
                            helmet_view = helmetView,
                            x_percent = selectedX!!,
                            y_percent = selectedY!!,
                            region = "",
                            // notes = notes
                        )

                        val saved = RetrofitClient.autographService.addAutograph(entry)

                        existingAutographs = RetrofitClient.autographService.getAutographs()

                        driverName = ""
                        selectedImageUri = null
                        selectedX = null
                        selectedY = null

                        Toast.makeText(context, "Autograph saved", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Log.e("RemiHub", "Failed to save autograph", e)
                        Toast.makeText(context, "Failed to save autograph", Toast.LENGTH_SHORT).show()
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = driverName.isNotBlank() && selectedX != null && selectedY != null
        ) {
            Text("Save Autograph")
        }

        // Photo Selection Choice Dialog
        if (showPhotoChoiceDialog) {
            AlertDialog(
                onDismissRequest = { showPhotoChoiceDialog = false },
                title = { Text("Autograph Photo") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                showPhotoChoiceDialog = false
                                imagePickerLauncher.launch("image/*")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Choose Existing Photo")
                        }

                        Button(
                            onClick = {
                                showPhotoChoiceDialog = false
                                val uri = createTempImageUri(context)
                                pendingCameraImageUri = uri
                                cameraLauncher.launch(uri)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Take New Photo")
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }
}

@Composable
fun HelmetTapSelector(
    currentView: HelmetView,
    existingAutographs: List<AutographEntry>,
    selectedX: Double?,
    selectedY: Double?,
    onPointSelected: (Double, Double) -> Unit,
    onAutographSelected: (AutographEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(existingAutographs, currentView) {
                detectTapGestures { offset ->
                    val xPercent = (offset.x / size.width).coerceIn(0f, 1f).toDouble()
                    val yPercent = (offset.y / size.height).coerceIn(0f, 1f).toDouble()

                    val selectThresholdPx = 14.dp.toPx()

                    val nearestAutograph = existingAutographs.minByOrNull { autograph ->
                        val autographX = autograph.x_percent * size.width
                        val autographY = autograph.y_percent * size.height

                        val dx = autographX - offset.x
                        val dy = autographY - offset.y

                        dx * dx + dy * dy
                    }

                    if (nearestAutograph != null) {
                        val autographX = nearestAutograph.x_percent * size.width
                        val autographY = nearestAutograph.y_percent * size.height

                        val dx = autographX - offset.x
                        val dy = autographY - offset.y
                        val distance = sqrt(dx * dx + dy * dy)

                        if (distance <= selectThresholdPx) {
                            onAutographSelected(nearestAutograph)
                            return@detectTapGestures
                        }
                    }

                    onPointSelected(xPercent, yPercent)
                }
            }
    ) {
        Image(
            painter = painterResource(id = currentView.drawableRes()),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )

        // Display existing autographs
        existingAutographs.forEach { autograph ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((autograph.x_percent * constraints.maxWidth) - 6.dp.toPx()).roundToInt(),
                            y = ((autograph.y_percent * constraints.maxHeight) - 6.dp.toPx()).roundToInt()
                        )
                    }
                    .size(12.dp)
                    .background(
                        color = Color.Blue,
                        shape = CircleShape
                    )
            )
        }

        if (selectedX != null && selectedY != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((selectedX * constraints.maxWidth) - 8.dp.toPx()).roundToInt(),
                            y = ((selectedY * constraints.maxHeight) - 8.dp.toPx()).roundToInt()
                        )
                    }
                    .size(16.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    )
            )
        }
    }
}

enum class HelmetView {
    FRONT,
    RIGHT,
    BACK,
    LEFT
}

fun HelmetView.drawableRes(): Int {
    return when (this) {
        HelmetView.FRONT -> R.drawable.helmet_front
        HelmetView.RIGHT -> R.drawable.helmet_right
        HelmetView.BACK -> R.drawable.helmet_back
        HelmetView.LEFT -> R.drawable.helmet_left
    }
}

fun String.toHelmetView(): HelmetView {
    return when (this.lowercase()) {
        "front" -> HelmetView.FRONT
        "right" -> HelmetView.RIGHT
        "back" -> HelmetView.BACK
        "left" -> HelmetView.LEFT
        else -> HelmetView.FRONT
    }
}

fun uriToMultipartBodyPart(
    context: Context,
    uri: Uri
): MultipartBody.Part {
    val contentResolver = context.contentResolver
    val mimeType = contentResolver.getType(uri) ?: "image/jpeg"

    val extension = MimeTypeMap
        .getSingleton()
        .getExtensionFromMimeType(mimeType) ?: "jpg"

    val bytes = contentResolver.openInputStream(uri)?.use { inputStream ->
        inputStream.readBytes()
    } ?: throw IllegalArgumentException("Could not read selected image.")

    val requestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())

    return MultipartBody.Part.createFormData(
        name = "file",
        filename = "autograph_${System.currentTimeMillis()}.$extension",
        body = requestBody
    )
}

fun createTempImageUri(context: Context): Uri {
    val tempFile = File.createTempFile(
        "autograph_photo_",
        ".jpg",
        context.cacheDir
    )

    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        tempFile
    )
}
