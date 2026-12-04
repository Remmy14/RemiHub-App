package com.alex.remihub.agent

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

internal const val AGENT_MAX_IMAGE_BYTES = 4 * 1024 * 1024
internal const val AGENT_MAX_TOTAL_BYTES = 12 * 1024 * 1024
internal fun agentAttachmentPath(id: String): String = "/agent/attachments/" +
    java.net.URLEncoder.encode(id, "UTF-8").replace("+", "%20")

data class AgentSelectedImage(val bytes: ByteArray, val mime: String, val name: String) {
    val extension: String get() = when (mime) { "image/jpeg" -> "jpg"; "image/png" -> "png"; else -> "webp" }
}

internal fun validateAgentImage(bytes: ByteArray, declaredMime: String): String {
    require(bytes.isNotEmpty() && bytes.size <= AGENT_MAX_IMAGE_BYTES) { "Each image must be at most 4 MiB." }
    fun u8(at: Int) = bytes[at].toInt() and 255
    fun be(at: Int) = (u8(at) shl 8) or u8(at + 1)
    fun le(at: Int) = u8(at) or (u8(at + 1) shl 8)
    fun word(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
    val type: String
    val width: Int
    val height: Int
    when {
        bytes.size >= 33 && u8(0) == 137 && word(1) == "PNG\r" && u8(5) == 10 &&
            u8(6) == 26 && u8(7) == 10 && word(12) == "IHDR" -> {
            require(u8(24) == 8) { "Only 8-bit PNG images are supported." }
            width = (be(16) shl 16) or be(18)
            height = (be(20) shl 16) or be(22)
            var at = 8
            while (at + 12 <= bytes.size) {
                val size = (be(at).toLong() shl 16) or be(at + 2).toLong()
                require(size <= bytes.size - at - 12) { "Incomplete PNG image." }
                require(word(at + 4) != "acTL") { "Animated PNG images are unsupported." }
                at += 12 + size.toInt()
            }
            type = "image/png"
        }
        bytes.size >= 20 && word(0) == "RIFF" && word(8) == "WEBP" -> {
            var at = 12
            var dimensions: Pair<Int, Int>? = null
            while (at + 8 <= bytes.size) {
                val chunk = word(at)
                val size = u8(at + 4).toLong() or (u8(at + 5).toLong() shl 8) or
                    (u8(at + 6).toLong() shl 16) or (u8(at + 7).toLong() shl 24)
                require(size <= bytes.size - at - 8) { "Incomplete WebP image." }
                val start = at + 8
                require(chunk != "ANIM" && chunk != "ANMF") { "Animated WebP images are unsupported." }
                if (chunk == "VP8X" && size >= 10) {
                    require((u8(start) and 2) == 0) { "Animated WebP images are unsupported." }
                    dimensions = (1 + u8(start + 4) + (u8(start + 5) shl 8) + (u8(start + 6) shl 16)) to
                        (1 + u8(start + 7) + (u8(start + 8) shl 8) + (u8(start + 9) shl 16))
                } else if (chunk == "VP8 " && size >= 10 && dimensions == null) {
                    dimensions = (le(start + 6) and 0x3fff) to (le(start + 8) and 0x3fff)
                } else if (chunk == "VP8L" && size >= 5 && dimensions == null) {
                    dimensions = (1 + ((u8(start + 2) and 0x3f) shl 8) + u8(start + 1)) to
                        (1 + ((u8(start + 4) and 0x0f) shl 10) + (u8(start + 3) shl 2) + (u8(start + 2) shr 6))
                }
                at = start + size.toInt() + (size.toInt() and 1)
            }
            val size = dimensions ?: throw IllegalArgumentException("Invalid WebP image.")
            width = size.first
            height = size.second
            type = "image/webp"
        }
        bytes.size >= 4 && u8(0) == 255 && u8(1) == 216 -> {
            var at = 2
            var dimensions: Pair<Int, Int>? = null
            while (at + 4 <= bytes.size) {
                if (u8(at) != 255) break
                val marker = u8(at + 1)
                if (marker == 217 || marker == 218) break
                if (marker == 255) { at++; continue }
                if (marker == 1 || marker in 208..215) { at += 2; continue }
                val size = be(at + 2)
                if (size < 2 || size > bytes.size - at - 2) break
                if (marker in setOf(192, 193, 194, 195, 197, 198, 199, 201, 202, 203, 205, 206, 207) && size >= 7) {
                    dimensions = be(at + 7) to be(at + 5)
                    break
                }
                at += 2 + size
            }
            val size = dimensions ?: throw IllegalArgumentException("Invalid JPEG image.")
            width = size.first
            height = size.second
            type = "image/jpeg"
        }
        else -> throw IllegalArgumentException("Choose a JPEG, 8-bit PNG, or static WebP image.")
    }
    require(type == declaredMime) { "Image content does not match its file type." }
    require(width in 1..4096 && height in 1..4096 && width.toLong() * height <= 16_000_000) {
        "Images must be at most 4096 px per side and 16 megapixels."
    }
    return type
}

internal fun validateAgentSelection(images: List<AgentSelectedImage>) {
    require(images.size <= 5) { "Attach at most five images." }
    require(images.sumOf { it.bytes.size.toLong() } <= AGENT_MAX_TOTAL_BYTES) { "Images must total at most 12 MiB." }
    images.forEach { validateAgentImage(it.bytes, it.mime) }
}

internal suspend fun readAgentImage(resolver: ContentResolver, uri: Uri): AgentSelectedImage = withContext(Dispatchers.IO) {
    val mime = resolver.getType(uri) ?: throw IOException("Image type is unavailable.")
    require(mime in setOf("image/jpeg", "image/png", "image/webp")) { "Choose a JPEG, 8-bit PNG, or static WebP image." }
    val bytes = resolver.openInputStream(uri)?.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= AGENT_MAX_IMAGE_BYTES) { "Each image must be at most 4 MiB." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: throw IOException("Cannot read selected image.")
    validateAgentImage(bytes, mime)
    AgentSelectedImage(bytes, mime, "Image")
}

@Composable
internal fun AgentImagePicker(images: List<AgentSelectedImage>, onChange: (List<AgentSelectedImage>) -> Unit,
                              enabled: Boolean = true, onCheckingChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            checking = true
            onCheckingChange(true)
            error = null
            try {
                val added = uris.map { readAgentImage(context.contentResolver, it) }
                val next = images + added
                validateAgentSelection(next)
                onChange(next)
            } catch (caught: Exception) {
                error = caught.message ?: "Unable to read image."
            } finally { checking = false; onCheckingChange(false) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("JPEG, 8-bit PNG, or static WebP. Up to 5 images; 4 MiB each, 12 MiB total, 4096 px per side, 16 megapixels.")
        Text(if (checking) "Checking images…" else "${images.size} of 5 images selected",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = enabled && !checking && images.size < 5) { Text("Select images") }
        if (checking) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
        images.forEachIndexed { index, image ->
            Row(modifier = Modifier.fillMaxWidth()) {
                val request = ImageRequest.Builder(context).data(image.bytes)
                    .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build()
                AsyncImage(model = request, contentDescription = "Selected image ${index + 1}",
                    modifier = Modifier.weight(1f).height(84.dp))
                TextButton(onClick = { onChange(images.filterIndexed { position, _ -> position != index }) },
                    enabled = enabled && !checking) { Text("Remove image ${index + 1}") }
            }
        }
    }
}

@Composable
internal fun AgentSavedImages(attachments: List<AgentAttachment>, imageLoader: ImageLoader? = null) {
    if (attachments.isEmpty()) return
    val context = LocalContext.current
    val loader = remember(imageLoader) {
        imageLoader ?: ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Text("Attached images (${attachments.size})")
        attachments.forEach { attachment ->
            var failed by remember(attachment.id) { mutableStateOf(false) }
            var loading by remember(attachment.id) { mutableStateOf(true) }
            val request = remember(attachment.id) {
                ImageRequest.Builder(context)
                    .data(RetrofitClient.BASE_URL.trimEnd('/') + agentAttachmentPath(attachment.id))
                    .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build()
            }
            if (loading && !failed) Text("Loading image…")
            if (failed) Text("Image unavailable", color = MaterialTheme.colorScheme.error)
            else AsyncImage(model = request, imageLoader = loader,
                contentDescription = "Attached image, ${attachment.width} by ${attachment.height} pixels",
                modifier = Modifier.fillMaxWidth().height(100.dp),
                onSuccess = { loading = false }, onError = { failed = true; loading = false })
        }
    }
}
