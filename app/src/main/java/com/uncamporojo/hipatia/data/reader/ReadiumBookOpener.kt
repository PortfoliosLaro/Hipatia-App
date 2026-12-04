package com.uncamporojo.hipatia.data.reader

import android.content.Context
import com.uncamporojo.hipatia.data.local.EpubBookParser
import com.uncamporojo.hipatia.ui.model.BookUiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.search.isSearchable
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.io.FileOutputStream

/**
 * Representa una publicación abierta con Readium Mobile 3.4.0 lista para ser renderizada
 * por `EpubNavigatorFragment` o `PdfiumDocumentFragment`.
 */
data class OpenedReadiumBook(
    val publication: Publication,
    val isPdf: Boolean,
    val sourceFile: File,
    val tableOfContents: List<Link>,
    val isFallbackEpub: Boolean = false
)

/**
 * Núcleo de apertura, búsqueda y lectura de recursos de libros EPUB y PDF mediante Readium 3.4.0.
 */
class ReadiumBookOpener(
    private val context: Context
) {
    private val appContext = context.applicationContext
    private val httpClient by lazy { DefaultHttpClient() }
    private val assetRetriever by lazy {
        AssetRetriever(appContext.contentResolver, httpClient)
    }
    private val publicationParser by lazy {
        DefaultPublicationParser(
            context = appContext,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = PdfiumDocumentFactory(appContext)
        )
    }
    private val publicationOpener by lazy {
        PublicationOpener(publicationParser = publicationParser)
    }

    /**
     * Abre un [BookUiModel] en formato EPUB o PDF.
     *
     * Prioriza el formato indicado en [preferredFormat] si el archivo local existe; en caso contrario
     * usa el otro formato disponible. Si no hay archivo local pero el libro tiene capítulos en memoria,
     * genera un EPUB temporal válido en `cacheDir/readium_fallback/<safeId>.epub`.
     */
    suspend fun openBook(
        book: BookUiModel,
        preferredFormat: String? = null
    ): Result<OpenedReadiumBook> = withContext(Dispatchers.IO) {
        val epubFile = book.localEpubPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.isFile }
        val pdfFile = book.localPdfPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.isFile }

        val targetFile: File?
        val isFallback: Boolean
        val preferPdf = preferredFormat.equals("PDF", ignoreCase = true)

        when {
            preferPdf && pdfFile != null -> {
                targetFile = pdfFile
                isFallback = false
            }
            epubFile != null -> {
                targetFile = epubFile
                isFallback = false
            }
            pdfFile != null -> {
                targetFile = pdfFile
                isFallback = false
            }
            book.chapters.isNotEmpty() -> {
                targetFile = createFallbackEpub(book)
                isFallback = true
            }
            else -> {
                return@withContext Result.failure(
                    IllegalStateException("El libro '${book.title}' no tiene archivo local ni capítulos disponibles.")
                )
            }
        }

        openFile(targetFile, isFallback)
    }

    /**
     * Abre directamente un archivo local `.epub` o `.pdf` mediante Readium.
     */
    suspend fun openFile(
        file: File,
        isFallbackEpub: Boolean = false
    ): Result<OpenedReadiumBook> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.isFile) {
                "El archivo no existe: ${file.absolutePath}"
            }

            val asset = assetRetriever.retrieve(file)
                .fold(
                    onSuccess = { it },
                    onFailure = { error ->
                        throw IllegalStateException("No se pudo recuperar el archivo con Readium: $error")
                    }
                )

            val publication = publicationOpener.open(asset, allowUserInteraction = false)
                .fold(
                    onSuccess = { it },
                    onFailure = { error ->
                        asset.close()
                        throw IllegalStateException("No se pudo abrir la publicación con Readium: $error")
                    }
                )

            val isPdf = publication.conformsTo(Publication.Profile.PDF) ||
                file.extension.equals("pdf", ignoreCase = true)

            OpenedReadiumBook(
                publication = publication,
                isPdf = isPdf,
                sourceFile = file,
                tableOfContents = publication.tableOfContents,
                isFallbackEpub = isFallbackEpub
            )
        }
    }

    /**
     * Busca [query] dentro de [publication] usando `SearchService` si está soportado.
     */
    suspend fun search(
        publication: Publication,
        query: String,
        maxResults: Int = 200
    ): List<Locator> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || !publication.isSearchable) {
            return@withContext emptyList()
        }

        val iterator = publication.search(trimmed) ?: return@withContext emptyList()
        val results = mutableListOf<Locator>()
        try {
            while (results.size < maxResults) {
                val page = iterator.next().getOrNull() ?: break
                if (page.locators.isEmpty()) continue
                for (locator in page.locators) {
                    results.add(locator)
                    if (results.size >= maxResults) break
                }
            }
        } finally {
            iterator.close()
        }
        results
    }

    /**
     * Lee los bytes de un recurso interno (p. ej. imagen de portada o ilustración) dado su [href].
     */
    suspend fun readResourceBytes(
        publication: Publication,
        href: String
    ): ByteArray? = withContext(Dispatchers.IO) {
        val trimmed = href.trim()
        if (trimmed.isEmpty()) return@withContext null

        val url = Url(trimmed)
            ?: Url.fromDecodedPath(trimmed.trimStart('/'))
            ?: return@withContext null

        val resource = publication.get(url)
            ?: publication.linkWithHref(url)?.let { publication.get(it) }
            ?: return@withContext null

        return@withContext try {
            resource.read().getOrNull()
        } finally {
            resource.close()
        }
    }

    private fun createFallbackEpub(book: BookUiModel): File {
        val fallbackDir = File(appContext.cacheDir, "readium_fallback").apply {
            if (!exists()) mkdirs()
        }
        val safeId = book.id
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)
            .ifBlank { "book_${book.title.hashCode()}" }

        val targetFile = File(fallbackDir, "$safeId.epub")
        val tempFile = File(fallbackDir, "$safeId.epub.tmp")
        FileOutputStream(tempFile).use { out ->
            EpubBookParser.writeValidEpubStream(book, out)
        }
        if (targetFile.exists()) {
            targetFile.delete()
        }
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return targetFile
    }
}
