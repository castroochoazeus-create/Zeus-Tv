package com.zeus.tv.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class ApkDownloader(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    suspend fun download(context: Context, updateInfo: UpdateInfo): File? =
        withContext(Dispatchers.IO) {
            val targetFile = File(context.cacheDir, APK_FILE_NAME)
            val partialFile = File(context.cacheDir, "$APK_FILE_NAME.part")
            try {
                if (partialFile.exists()) partialFile.delete()
                val request = Request.Builder()
                    .url(updateInfo.apkUrl)
                    .header("User-Agent", "ZeusTv-App")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body ?: return@withContext null
                    body.byteStream().use { input ->
                        partialFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }

                if (partialFile.length() <= 0L) {
                    partialFile.delete()
                    return@withContext null
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partialFile.renameTo(targetFile)) {
                    partialFile.delete()
                    return@withContext null
                }
                targetFile
            } catch (_: Exception) {
                partialFile.delete()
                null
            }
        }

    private companion object {
        const val APK_FILE_NAME = "zeus-tv-update.apk"
    }
}
