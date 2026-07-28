package com.alex.remihub.auth

object AuthRequestPolicy {
    fun isPublicPath(encodedPath: String): Boolean {
        return encodedPath == "/race" || encodedPath.startsWith("/race/")
    }
}
