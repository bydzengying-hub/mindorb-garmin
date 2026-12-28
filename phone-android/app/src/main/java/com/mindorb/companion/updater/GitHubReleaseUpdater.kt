package com.mindorb.companion.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mindorb.companion.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val releaseNotes: String,
    val apkName: String,
    val browserDownloadUrl: String,
    val assetApiUrl: String,
    val apkSizeBytes: Long
)

class GitHubReleaseUpdater(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(repo: String, token: String): Result<ReleaseUpdateInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanRepo = repo.trim().trim('/')
                require(cleanRepo.contains('/')) { "请填写正确的仓库格式：owner/repo" }

                val reqBuilder = Request.Builder()
                    .url("https://api.github.com/repos/$cleanRepo/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "MindOrb-Android/${BuildConfig.VERSION_NAME}")
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${token.trim()}")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val hint = when (resp.code) {
                            404 -> "未找到 Release（请先在 GitHub 发布一个带 .apk 的 Release，或私有库需填 Token）"
                            401, 403 -> "GitHub 鉴权失败或触发限流 (${resp.code})"
                            else -> "GitHub 请求失败 (${resp.code})"
                        }
                        throw IllegalStateException(hint)
                    }

                    val root = Json.parseToJsonElement(body).jsonObject
                    val tag = root["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val notes = root["body"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val assets = root["assets"]?.jsonArray
                        ?: throw IllegalStateException("该 Release 未附带任何安装包")

                    val apkAsset = assets.firstOrNull { el ->
                        val name = el.jsonObject["name"]?.jsonPrimitive?.content.orEmpty()
                        name.endsWith(".apk", ignoreCase = true)
                    }?.jsonObject ?: throw IllegalStateException("该 Release 中未找到 .apk 附件")

                    val apkName = apkAsset["name"]?.jsonPrimitive?.content ?: "mindorb-update.apk"
                    val browserUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                    val assetApiUrl = apkAsset["url"]?.jsonPrimitive?.content.orEmpty()
                    val sizeBytes = apkAsset["size"]?.jsonPrimitive?.longOrNull ?: 0L

                    val latestClean = tag.removePrefix("v").removePrefix("V")
                    val currentClean = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")

                    ReleaseUpdateInfo(
                        currentVersion = currentClean,
                        latestVersion = latestClean.ifBlank { tag },
                        hasUpdate = isNewerVersion(latestClean, currentClean),
                        releaseNotes = notes,
                        apkName = apkName,
                        browserDownloadUrl = browserUrl,
                        assetApiUrl = assetApiUrl,
                        apkSizeBytes = sizeBytes
                    )
                }
            }
        }

    suspend fun downloadApk(
        info: ReleaseUpdateInfo,
        token: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val safeName = info.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)

            val useApiAsset = token.isNotBlank() && info.assetApiUrl.isNotBlank()
            val url = if (useApiAsset) info.assetApiUrl else info.browserDownloadUrl
            require(url.isNotBlank()) { "下载地址为空" }

            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "MindOrb-Android/${BuildConfig.VERSION_NAME}")
            if (useApiAsset) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
                reqBuilder.header("Accept", "application/octet-stream")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("APK 下载失败 (${resp.code})")
                }
                val respBody = resp.body ?: throw IllegalStateException("空响应体")
                val totalBytes = respBody.contentLength().takeIf { it > 0 } ?: info.apkSizeBytes
                var downloaded = 0L

                respBody.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(1f)
            }
            targetFile
        }
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    companion object {
        fun isNewerVersion(latest: String, current: String): Boolean {
            val lParts = latest.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
            val cParts = current.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(lParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val l = lParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }
    }
}
