package com.uncamporojo.hipatia.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class HipatiaToastClassifierTest {

    @Test
    fun classifyToastMessage_returnsErrorWhenIsErrorIsTrue() {
        assertEquals(
            HipatiaToastType.ERROR,
            classifyToastMessage("No se pudo conectar", isError = true)
        )
        assertEquals(
            HipatiaToastType.ERROR,
            classifyToastMessage("Cambio guardado con advertencia", isError = true)
        )
        assertEquals(
            HipatiaToastType.ERROR,
            classifyToastMessage("", isError = true)
        )
    }

    @Test
    fun classifyToastMessage_returnsSuccessForPositiveConfirmationKeywords() {
        val successMessages = listOf(
            "Progreso guardado en tu cuenta",
            "Club creado correctamente",
            "Perfil actualizado",
            "Código copiado al portapapeles",
            "Te has unido al club de lectura",
            "Tu valoración se ha registrado",
            "Descarga eliminada",
            "Invitación enviada",
            "Pensamiento publicado",
            "Encuesta cerrada",
            "Ganador aplicado al club",
            "Lectura completada",
            "Propiedad transferida al nuevo administrador"
        )

        successMessages.forEach { message ->
            assertEquals(
                "Expected SUCCESS for message: $message",
                HipatiaToastType.SUCCESS,
                classifyToastMessage(message, isError = false)
            )
        }
    }

    @Test
    fun classifyToastMessage_matchesCaseInsensitively() {
        assertEquals(
            HipatiaToastType.SUCCESS,
            classifyToastMessage("GUARDADO CORRECTAMENTE", isError = false)
        )
        assertEquals(
            HipatiaToastType.SUCCESS,
            classifyToastMessage("Valoracion registrada", isError = false)
        )
    }

    @Test
    fun classifyToastMessage_returnsInfoForNeutralMessages() {
        val infoMessages = listOf(
            "Mostrando libros disponibles",
            "Sincronizando cambios pendientes",
            "Toca un libro para ver su ficha",
            "Sin novedades por ahora",
            ""
        )

        infoMessages.forEach { message ->
            assertEquals(
                "Expected INFO for message: $message",
                HipatiaToastType.INFO,
                classifyToastMessage(message, isError = false)
            )
        }
    }

    @Test
    fun hipatiaToastEvent_preservesMessageAndType() {
        val event = HipatiaToastEvent(
            message = "Club creado",
            type = HipatiaToastType.SUCCESS
        )

        assertEquals("Club creado", event.message)
        assertEquals(HipatiaToastType.SUCCESS, event.type)
    }
}
