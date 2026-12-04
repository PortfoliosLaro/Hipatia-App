package com.uncamporojo.hipatia.domain.club

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class InviteCodeGeneratorTest {

    private val formatRegex = Regex("^[A-Z0-9]{2,6}-[A-Z2-9]{6}$")
    private val ambiguousChars = setOf('I', 'O', '0', '1')

    @Test
    fun generate_producesValidNonAmbiguousCodeForStandardClubName() {
        val code = InviteCodeGenerator.generate("Club de Lectura El Quijote")

        assertTrue(code.isNotBlank())
        assertTrue("Código inesperado: $code", formatRegex.matches(code))
        assertTrue(code.length in 8..16)

        val randomPart = code.substringAfter('-')
        assertEquals(6, randomPart.length)
        assertFalse(
            "La parte aleatoria no debe contener I, O, 0 o 1: $randomPart",
            randomPart.any { it in ambiguousChars }
        )
    }

    @Test
    fun generate_producesDistinctCodesOnSuccessiveCalls() {
        val codes = (1..20).map { InviteCodeGenerator.generate("Club Hipatia") }.toSet()
        assertTrue("Se esperaban múltiples códigos distintos, obtenidos: ${codes.size}", codes.size > 1)
        val first = InviteCodeGenerator.generate("Club Hipatia")
        val second = InviteCodeGenerator.generate("Club Hipatia")
        assertNotEquals(first, second)
    }

    @Test
    fun generate_normalizesShortAccentedAndSymbolicClubNames() {
        val samples = listOf(
            "",
            "   ",
            "A",
            "AB",
            "!!!📚***",
            "Ágora Ñandú Café",
            "Club & Co. 2026"
        )

        samples.forEach { name ->
            repeat(15) {
                val code = InviteCodeGenerator.generate(name)
                assertTrue("Formato inválido para '$name': $code", formatRegex.matches(code))
                val randomPart = code.substringAfter('-')
                assertFalse(
                    "Caracteres ambiguos en parte aleatoria para '$name': $code",
                    randomPart.any { it in ambiguousChars }
                )
            }
        }
    }

    @Test
    fun generate_respectsInjectedRandomForDeterministicSuffix() {
        val first = InviteCodeGenerator.generate("Árbol Lector", Random(42))
        val second = InviteCodeGenerator.generate("Árbol Lector", Random(42))

        assertEquals(first, second)
        assertTrue(formatRegex.matches(first))
    }
}
