package com.uncamporojo.hipatia.ui.mock

import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import com.uncamporojo.hipatia.ui.model.PollUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtPostUiModel
import com.uncamporojo.hipatia.ui.model.UserProfileUiModel

/**
 * Valores iniciales neutros y vacíos de sesión antes de recibir datos reales de Firestore
 * o del catálogo remoto de la biblioteca.
 */
object HipatiaMockData {

    val currentUser = UserProfileUiModel()

    val bookOfTheMonth = BookUiModel(
        id = "",
        title = "Sin lectura mensual asignada",
        author = "Pendiente de elección en el club",
        genre = "Club de Lectura",
        synopsis = "Explora el Catálogo de la Biblioteca y vota en la encuesta del club para elegir la lectura activa del mes.",
        pages = 0,
        currentChapterGoal = "Explora el catálogo para proponer nuevas obras",
        progressFraction = 0f,
        personalProgressFraction = 0f,
        availableFormats = listOf("EPUB", "PDF"),
        isDownloaded = false
    )

    val activePoll = PollUiModel(
        id = "",
        title = "Sin votación activa en este momento",
        deadlineLabel = "Cuando el club abra una encuesta mensual aparecerá aquí",
        options = emptyList(),
        selectedOptionId = null
    )

    val readBooks: List<BookUiModel> = emptyList()

    val downloadedBooks: List<BookUiModel> = emptyList()

    val catalogBooks: List<BookUiModel> = emptyList()

    val clubThoughts: List<ThoughtPostUiModel> = emptyList()

    val clubEvents: List<ClubEventUiModel> = emptyList()
}
