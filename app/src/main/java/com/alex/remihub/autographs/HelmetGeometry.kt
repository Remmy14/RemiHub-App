package com.alex.remihub.autographs

import kotlin.math.min

/** The fitted bitmap rectangle inside a Compose image container, in pixels. */
internal data class FittedImage(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun point(x: Double, y: Double) = Pair(left + width * x.toFloat(), top + height * y.toFloat())
    fun normalized(x: Float, y: Float): Pair<Double, Double>? {
        if (x < left || x > left + width || y < top || y > top + height) return null
        return Pair(((x - left) / width).toDouble(), ((y - top) / height).toDouble())
    }
}

internal fun fittedImage(containerWidth: Float, containerHeight: Float, imageWidth: Float, imageHeight: Float): FittedImage? {
    if (containerWidth <= 0 || containerHeight <= 0 || imageWidth <= 0 || imageHeight <= 0) return null
    val scale = min(containerWidth / imageWidth, containerHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    return FittedImage((containerWidth - width) / 2, (containerHeight - height) / 2, width, height)
}

internal fun normalizedDriverName(value: String): String = value.trim().split(Regex("\\s+")).joinToString(" ")
internal fun validSigningDate(value: String): Boolean = value.isBlank() || try {
    java.time.LocalDate.parse(value.trim())
    true
} catch (_: Exception) { false }

internal fun photoPath(value: String?): String? = value?.takeIf { it.isNotBlank() && it.startsWith("/autographs/image/") }

/** A picker result belongs to the destination captured when the picker was launched. */
internal data class HelmetPhotoTarget(val helmetId: String, val view: String, val previousImagePath: String?)

/** A signature photograph may only return to the draft that opened its picker. */
internal data class AutographPhotoTarget(val helmetId: String, val view: String, val draftRevision: Long) {
    fun matches(helmetId: String?, view: String, draftRevision: Long): Boolean =
        this.helmetId == helmetId && this.view == view && this.draftRevision == draftRevision
}

internal data class AutographPhotoTransfer(val pending: AutographPhotoTarget? = null) {
    val busy: Boolean get() = pending != null

    fun start(target: AutographPhotoTarget): AutographPhotoTransfer? =
        if (busy) null else copy(pending = target)

    fun consume(helmetId: String?, view: String, draftRevision: Long): Pair<AutographPhotoTransfer, Boolean> =
        copy(pending = null) to (pending?.matches(helmetId, view, draftRevision) == true)

    fun cancel(): AutographPhotoTransfer = copy(pending = null)
}

internal data class HelmetPhotoTransfer(
    val pending: HelmetPhotoTarget? = null,
    val active: HelmetPhotoTarget? = null
) {
    val busy: Boolean get() = pending != null || active != null

    fun start(target: HelmetPhotoTarget): HelmetPhotoTransfer? =
        if (busy) null else copy(pending = target)

    fun acceptPickerResult(): Pair<HelmetPhotoTransfer, HelmetPhotoTarget>? =
        pending?.let { copy(pending = null, active = it) to it }

    fun cancelPicker(): HelmetPhotoTransfer = copy(pending = null)

    fun finish(target: HelmetPhotoTarget): HelmetPhotoTransfer =
        if (active == target) copy(active = null) else this
}

internal data class PlacementImage(val helmetId: String, val view: String, val imagePath: String?) {
    fun matches(helmetId: String, view: String, imagePath: String?): Boolean =
        this.helmetId == helmetId && this.view == view && this.imagePath == imagePath

    fun invalidatedBy(target: HelmetPhotoTarget): Boolean =
        helmetId == target.helmetId && view == target.view
}
