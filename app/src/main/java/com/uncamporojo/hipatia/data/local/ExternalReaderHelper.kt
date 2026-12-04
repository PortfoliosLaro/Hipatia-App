package com.uncamporojo.hipatia.data.local

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * Representa una aplicación externa instalada capaz de abrir libros en el dispositivo.
 *
 * @property packageName Identificador de paquete Android de la aplicación lectora.
 * @property label Nombre visible de la aplicación para mostrar al usuario.
 */
data class ExternalReaderApp(
    val packageName: String,
    val label: String
)

/**
 * Utilidad para descubrir lectores externos compatibles y abrir libros locales mediante [FileProvider].
 */
object ExternalReaderHelper {

    const val MIME_EPUB: String = "application/epub+zip"
    const val MIME_PDF: String = "application/pdf"
    const val READER_INTERNAL: String = "internal"
    const val READER_ASK: String = "ask"

    /**
     * Lista las aplicaciones instaladas capaces de abrir el [mimeType] indicado, excluyendo a Hipatia
     * y ordenadas alfabéticamente por su nombre visible.
     */
    fun getInstalledReaders(context: Context, mimeType: String): List<ExternalReaderApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://${context.packageName}.fileprovider/book"), mimeType)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }

        return resolveInfos
            .asSequence()
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                val label = info.applicationInfo.loadLabel(pm).toString().trim()
                    .ifEmpty { info.packageName }
                ExternalReaderApp(
                    packageName = info.packageName,
                    label = label
                )
            }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
            .toList()
    }

    /**
     * Abre [file] en un lector externo mediante [FileProvider] (`${applicationId}.fileprovider`).
     *
     * @param targetPackage `"ask"` para mostrar el selector del sistema o el `packageName` concreto.
     */
    fun openBookExternally(
        context: Context,
        file: File,
        mimeType: String,
        targetPackage: String = READER_ASK
    ): Result<Unit> {
        return runCatching {
            require(file.exists() && file.isFile) {
                "No se encontró el archivo del libro: ${file.absolutePath}"
            }

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val cleanTarget = targetPackage.trim().ifEmpty { READER_ASK }
            val useChooser = cleanTarget == READER_ASK || cleanTarget == READER_INTERNAL

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("Libro Hipatia", uri)
                if (!useChooser) {
                    setPackage(cleanTarget)
                }
            }

            if (!useChooser && intent.resolveActivity(context.packageManager) == null) {
                throw ActivityNotFoundException(
                    "La aplicación lectora seleccionada ($cleanTarget) no está disponible."
                )
            }

            val launchIntent = if (useChooser) {
                Intent.createChooser(intent, "Abrir libro con...")
            } else {
                intent
            }
            if (context !is Activity) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(launchIntent)
        }
    }
}
