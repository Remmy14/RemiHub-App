package com.alex.remihub.appupdate

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import okhttp3.Request
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.alex.remihub.common.RetrofitClient

object AppUpdateRepository {

    private const val TAG = "AppUpdateRepository"

    suspend fun checkForUpdate(context: Context): AppReleaseInfo? {
        return try {
            val response = RetrofitClient.appUpdateService.getLatestRelease("android")
            val installedVersionCode = getInstalledVersionCode(context)

            if (response.success && response.data.version_code > installedVersionCode) {
                Log.i(
                    TAG,
                    "Update available. Installed=$installedVersionCode, Latest=${response.data.version_code}"
                )
                response.data
            } else {
                Log.i(
                    TAG,
                    "No update available. Installed=$installedVersionCode, Latest=${response.data.version_code}"
                )
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check for app update", e)
            null
        }
    }

    suspend fun downloadAndInstallUpdate(context: Context, release: AppReleaseInfo): Result<Unit> {
        return try {
            val baseUrl = com.alex.remihub.BuildConfig.BASE_URL.trimEnd('/')
            val downloadPath = release.download_url.trimStart('/')
            val fullUrl = "$baseUrl/$downloadPath"

            val request = Request.Builder()
                .url(fullUrl)
                .get()
                .build()

            RetrofitClient.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Download failed with HTTP ${response.code}")
                    )
                }

                val body = response.body
                    ?: return Result.failure(IllegalStateException("Empty response body"))

                val apkFile = File(context.cacheDir, release.apk_filename)

                body.byteStream().use { input ->
                    apkFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                if (!apkFile.exists() || apkFile.length() == 0L) {
                    return Result.failure(IllegalStateException("Downloaded APK file is empty"))
                }

                withContext(Dispatchers.Main) {
                    installApk(context, apkFile)
                }

                Result.success(Unit)            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download/install update", e)
            Result.failure(e)
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        val apkUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(intent)
    }

    private fun getInstalledVersionCode(context: Context): Int {
        val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode
        }
    }
}
