package com.alex.remihub.auth

/** Only a verified Firebase session may keep its private presentation while a check is pending. */
internal data class AuthAccessSnapshot(
    val firebaseUid: String? = null,
    val ready: Boolean = false,
    val unavailable: Boolean = false,
    val checking: Boolean = false
) {
    fun matches(currentUid: String?): Boolean = firebaseUid != null && firebaseUid == currentUid

    fun pendingRefresh(): AuthAccessSnapshot = copy(checking = true)

    fun verified(uid: String): AuthAccessSnapshot = AuthAccessSnapshot(uid, ready = true)

    fun failed(): AuthAccessSnapshot = copy(ready = false, unavailable = true, checking = false)
}
