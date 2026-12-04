package com.uncamporojo.hipatia

import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.data.catalog.ZLibraryEapiClient
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDetailEnrichmentTest {

    @Test
    fun parseGoogleBooksSearchJson_extractsSynopsisPagesGenreAndHttpsCover() {
        val json = """
            {
              "items": [
                {
                  "volumeInfo": {
                    "title": "El nombre de la rosa (Edición especial)",
                    "authors": ["Umberto Eco"],
                    "description": "<p>En el año 1327, fray Guillermo de Baskerville y su joven novicio Adso de Melk investigan una serie de misteriosas muertes en una abadía benedictina del norte de Italia.</p>",
                    "categories": ["Fiction", "Mystery"],
                    "pageCount": 624,
                    "language": "es",
                    "imageLinks": {
                      "thumbnail": "http://books.google.com/books/content?id=123&printsec=frontcover"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val entries = ShadowCatalogRepository.parseGoogleBooksSearchJson(json)
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("El nombre de la rosa", entry.title)
        assertEquals("Umberto Eco", entry.author)
        assertEquals(624, entry.pages)
        assertTrue(entry.synopsis!!.contains("Guillermo de Baskerville"))
        assertTrue(entry.coverUrl!!.startsWith("https://"))
    }

    @Test
    fun parseOpenLibraryWorkDescription_handlesStringAndObjectFormats() {
        val stringDescJson = """
            {
              "description": "Una novela clásica sobre la memoria, el tiempo y el laberinto de la existencia humana en el siglo XX."
            }
        """.trimIndent()
        val objectDescJson = """
            {
              "description": {
                "type": "/type/text",
                "value": "Relato épico sobre la búsqueda de justicia y redención en las tierras del norte."
              }
            }
        """.trimIndent()

        assertEquals(
            "Una novela clásica sobre la memoria, el tiempo y el laberinto de la existencia humana en el siglo XX.",
            ShadowCatalogRepository.parseOpenLibraryWorkDescription(stringDescJson)
        )
        assertEquals(
            "Relato épico sobre la búsqueda de justicia y redención en las tierras del norte.",
            ShadowCatalogRepository.parseOpenLibraryWorkDescription(objectDescJson)
        )
    }

    @Test
    fun mergeEditorialMetadata_fillsMissingSynopsisAndMetadataWithoutOverwritingRealOnes() {
        val rawBook = LibrarySanitizer.normalizeShadowBook(
            id = "aa_1",
            rawTitle = "El nombre de la rosa",
            rawAuthor = "Umberto Eco",
            rawGenre = null,
            rawSynopsis = "Edición disponible en Anna's Archive (EPUB · 1.2 MB).",
            rawPages = null,
            rawFormats = listOf("EPUB"),
            sourceLabel = "Anna's Archive"
        )
        assertTrue(LibrarySanitizer.isPlaceholderSynopsis(rawBook.synopsis, rawBook.title))
        assertFalse(rawBook.hasCompleteMetadata)

        val candidates = listOf(
            ShadowCatalogRepository.EditorialMetadataEntry(
                title = "El nombre de la rosa",
                normalizedTitle = ShadowCatalogRepository.normalizeForMatch("El nombre de la rosa"),
                author = "Otro Autor Distinto",
                normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("Otro Autor Distinto"),
                synopsis = "Sinopsis de otro libro homónimo que no debería usarse por incompatibilidad de autor.",
                genre = "Otro",
                coverUrl = null,
                pages = 100,
                sourceLabel = "Google Books"
            ),
            ShadowCatalogRepository.EditorialMetadataEntry(
                title = "El nombre de la rosa",
                normalizedTitle = ShadowCatalogRepository.normalizeForMatch("El nombre de la rosa"),
                author = "Umberto Eco",
                normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("Umberto Eco"),
                synopsis = "Fray Guillermo de Baskerville llega a una abadía benedictina en 1327 para esclarecer una cadena de crímenes.",
                genre = "Misterio",
                coverUrl = "https://example.org/rosa.jpg",
                pages = 624,
                languageLabel = "Español",
                sourceLabel = "Apple Books"
            )
        )

        val enriched = ShadowCatalogRepository.mergeEditorialMetadata(rawBook, candidates)
        assertEquals(
            "Fray Guillermo de Baskerville llega a una abadía benedictina en 1327 para esclarecer una cadena de crímenes.",
            enriched.synopsis
        )
        assertEquals(624, enriched.pages)
        assertEquals("Misterio", enriched.genre)
        assertEquals("https://example.org/rosa.jpg", enriched.coverUrl)
        assertTrue(enriched.hasCompleteMetadata)

        val bookWithRealSynopsis = enriched.copy(
            synopsis = "Sinopsis ya verificada manualmente por el club para esta edición anotada."
        )
        val untouched = ShadowCatalogRepository.mergeEditorialMetadata(bookWithRealSynopsis, candidates)
        assertEquals(
            "Sinopsis ya verificada manualmente por el club para esta edición anotada.",
            untouched.synopsis
        )
    }

    @Test
    fun zLibraryParseBookDetailJson_extractsDescriptionPagesAndCover() {
        val json = """
            {
              "success": 1,
              "book": {
                "id": 98765,
                "hash": "abc123",
                "title": "Ficciones",
                "author": "Jorge Luis Borges",
                "description": "<p>Colección fundamental de relatos fantásticos y filosóficos sobre bibliotecas infinitas, espejos y laberintos.</p>",
                "pages": 218,
                "category": "Ficción",
                "language": "spanish",
                "cover": "https://cdn.example.org/ficciones.jpg"
              }
            }
        """.trimIndent()

        val detail = ZLibraryEapiClient.parseBookDetailJson(json)
        assertNotNull(detail)
        assertEquals("Ficciones", detail!!.title)
        assertEquals("Jorge Luis Borges", detail.author)
        assertEquals(218, detail.pages)
        assertEquals("Ficción", detail.genre)
        assertEquals("Español", detail.languageLabel)
        assertEquals("https://cdn.example.org/ficciones.jpg", detail.coverUrl)
        assertTrue(detail.synopsis!!.contains("bibliotecas infinitas"))
    }

    @Test
    fun mergeEditorialMetadata_rotatesAwayFromCorruptSynopsisToCleanProvider() {
        val mojibakeSynopsis = "En el aÃ±o 1327, fray Guillermo investiga una serie de crÃ­menes en la abadÃ­a â€œsecretaâ€."
        assertTrue(LibrarySanitizer.isCorruptOrIllegibleText(mojibakeSynopsis))
        assertTrue(LibrarySanitizer.isPlaceholderSynopsis(mojibakeSynopsis, "El nombre de la rosa"))

        val cleanSpanish = "¡Una obra maestra! «¿Quién mató al monje?» —preguntó Adso con inquietud en la biblioteca."
        assertFalse(LibrarySanitizer.isCorruptOrIllegibleText(cleanSpanish))

        val corruptBook = BookUiModel(
            id = "zlib_corrupt",
            title = "El nombre de la rosa",
            author = "Umberto Eco",
            genre = "Literatura General",
            synopsis = mojibakeSynopsis,
            pages = 0,
            availableFormats = listOf("EPUB"),
            sourceLabel = "Z-Library"
        )

        val candidatesWithCorruptFirst = listOf(
            ShadowCatalogRepository.EditorialMetadataEntry(
                title = "El nombre de la rosa",
                normalizedTitle = ShadowCatalogRepository.normalizeForMatch("El nombre de la rosa"),
                author = "Umberto Eco",
                normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("Umberto Eco"),
                synopsis = "Sinopsis corrupta con reemplazos \uFFFD\uFFFD ilegibles para el lector de Hipatia.",
                genre = "Misterio",
                coverUrl = null,
                pages = 600,
                languageLabel = "Español",
                sourceLabel = ZLibraryEapiClient.SOURCE_LABEL
            ),
            ShadowCatalogRepository.EditorialMetadataEntry(
                title = "El nombre de la rosa",
                normalizedTitle = ShadowCatalogRepository.normalizeForMatch("El nombre de la rosa"),
                author = "Umberto Eco",
                normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("Umberto Eco"),
                synopsis = cleanSpanish,
                genre = "Misterio",
                coverUrl = "https://example.org/clean.jpg",
                pages = 624,
                languageLabel = "Español",
                sourceLabel = "Google Books"
            )
        )

        val rotated = ShadowCatalogRepository.mergeEditorialMetadata(corruptBook, candidatesWithCorruptFirst)
        assertEquals(cleanSpanish, rotated.synopsis)
        assertEquals(624, rotated.pages)

        val noCleanFallback = ShadowCatalogRepository.mergeEditorialMetadata(
            corruptBook,
            listOf(candidatesWithCorruptFirst.first())
        )
        assertTrue(noCleanFallback.synopsis.startsWith("Sinopsis no disponible"))
    }

    @Test
    fun stripHtmlAndNormalize_decodesHexDecimalAndNamedEntitiesCleanly() {
        val raw = "<p>La maldición de June Farrow de&#xa0;Adrienne Young,&#xa0;una novela&#x2014;brillante &amp;#xa0;y &ldquo;misteriosa&rdquo;.</p>"
        val cleaned = LibrarySanitizer.stripHtmlAndNormalize(raw, "")
        assertEquals(
            "La maldición de June Farrow de Adrienne Young, una novela—brillante y “misteriosa”.",
            cleaned
        )
    }

    @Test
    fun mergeEditorialMetadata_prefersTargetLanguageSynopsisOverForeignAppleResult() {
        val spanishBook = BookUiModel(
            id = "zlib_1984",
            title = "1984",
            author = "George Orwell",
            genre = "Literatura General",
            synopsis = "Edición disponible en catálogo.",
            pages = 0,
            availableFormats = listOf("EPUB"),
            languageLabel = "Español"
        )
        val frenchApple = """{"results":[{"trackName":"1984","artistName":"George Orwell","description":"Dans une société totalitaire contrôlée par Big Brother, Winston Smith travaille pour le ministère de la Vérité.","genres":["Ficción"]}]}"""
        val appleEntries = ShadowCatalogRepository.parseAppleBooksSearchJson(frenchApple, defaultLanguage = "Español")
        assertEquals("Francés", appleEntries.first().languageLabel)

        val spanishGoogle = ShadowCatalogRepository.EditorialMetadataEntry(
            title = "1984",
            normalizedTitle = ShadowCatalogRepository.normalizeForMatch("1984"),
            author = "George Orwell",
            normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("George Orwell"),
            synopsis = "En un futuro dominado por el Gran Hermano, Winston Smith lucha por conservar su libertad y su memoria.",
            genre = "Distopía",
            coverUrl = null,
            pages = 328,
            languageLabel = "Español",
            sourceLabel = "Google Books"
        )

        val merged = ShadowCatalogRepository.mergeEditorialMetadata(spanishBook, appleEntries + spanishGoogle)
        assertEquals(spanishGoogle.synopsis, merged.synopsis)

        val italianZLib = ShadowCatalogRepository.EditorialMetadataEntry(
            title = "1984",
            normalizedTitle = ShadowCatalogRepository.normalizeForMatch("1984"),
            author = "George Orwell",
            normalizedAuthor = ShadowCatalogRepository.normalizeForMatch("George Orwell"),
            synopsis = "1984, Londra è buia e devastata. In seguito a una Rivoluzione politica e militare il mondo è diviso.",
            genre = "Clásicos",
            coverUrl = null,
            pages = 328,
            languageLabel = ShadowCatalogRepository.detectSynopsisLanguage(
                "1984, Londra è buia e devastata. In seguito a una Rivoluzione politica e militare il mondo è diviso.",
                "Español"
            ),
            sourceLabel = ZLibraryEapiClient.SOURCE_LABEL
        )
        assertEquals("Italiano", italianZLib.languageLabel)
        val mergedOverItalian = ShadowCatalogRepository.mergeEditorialMetadata(spanishBook, listOf(italianZLib, spanishGoogle))
        assertEquals(spanishGoogle.synopsis, mergedOverItalian.synopsis)
    }
}
