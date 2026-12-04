package com.uncamporojo.hipatia.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.domain.update.AppReleaseAsset
import com.uncamporojo.hipatia.domain.update.AppReleaseInfo
import com.uncamporojo.hipatia.domain.update.AppUpdateRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Gestor de comprobación, descarga e instalación de actualizaciones de Hipatia
 * publicadas en GitHub Releases (`PortfoliosLaro/Hipatia-App`).
 */
object GitHubAppUpdateManager {

    private const val RELEASES_API_URL =
        "https://api.github.com/repos/PortfoliosLaro/Hipatia-App/releases?per_page=10"
    private const val UPDATES_DIR_NAME = "updates"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    /**
     * Consulta las releases públicas de GitHub y devuelve la más reciente aplicable
     * si supera [currentVersionName] y no coincide con [skippedTag].
     * Ante errores de red, límites de GitHub o JSON inválido devuelve `null` en silencio.
     */
    suspend fun checkForUpdate(
        currentVersionName: String,
        skippedTag: String?
    ): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val result = runCatching {
            HipatiaHttpClient.executeGet(
                url = RELEASES_API_URL,
                connectTimeoutMs = 6000,
                readTimeoutMs = 8000,
                maxChars = 250_000,
                extraHeaders = mapOf(
                    "Accept" to "application/vnd.github+json",
                    "X-GitHub-Api-Version" to "2022-11-28"
                ),
                followRedirects = true,
                enableDoh = false
            )
        }.getOrNull() ?: return@withContext null

        if (result.statusCode != 200 || result.body.isNullOrBlank()) {
            return@withContext null
        }

        AppUpdateRules.parseLatestApplicableRelease(
            json = result.body,
            currentVersionName = currentVersionName,
            skippedTag = skippedTag,
            supportedAbis = Build.SUPPORTED_ABIS.toList()
        )
    }

    /**
     * Descarga el [asset] en `cacheDir/updates/` de forma atómica (`.tmp` -> archivo final),
     * limpiando descargas previas y eliminando el temporal si se cancela o falla.
     */
    suspend fun downloadApk(
        context: Context,
        asset: AppReleaseAsset,
        onProgress: (Float?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!LibrarySanitizer.isSafeHttpsUrl(asset.downloadUrl)) {
            return@withContext Result.failure(IOException("Enlace de descarga no válido."))
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        clearStaleUpdates(updatesDir)

        val safeName = sanitizeApkFileName(asset.name)
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.tmp")

        try {
            HipatiaHttpClient.executeBinaryStream(
                url = asset.downloadUrl,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 30_000
            ).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("No se pudo descargar el paquete de actualización.")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(IOException("Respuesta vacía del servidor."))
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: asset.sizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReportedPct = -1
                        onProgress(if (totalBytes > 0L) 0f else null)

                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            if (totalBytes > 0L) {
                                val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val pct = (fraction * 100f).toInt()
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    onProgress(fraction)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(targetFile)
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (_: Exception) {
            tempFile.delete()
            Result.failure(IOException("No se pudo completar la descarga de la actualización."))
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun createInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createOpenBrowserIntent(url: String): Intent? {
        if (!LibrarySanitizer.isSafeHttpsUrl(url)) return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun clearStaleUpdates(updatesDir: File) {
        updatesDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    private fun sanitizeApkFileName(rawName: String): String {
        val base = rawName.trim().substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .ifBlank { "hipatia-update.apk" }
        return if (base.endsWith(".apk", ignoreCase = true)) base else "$base.apk"
    }
}
