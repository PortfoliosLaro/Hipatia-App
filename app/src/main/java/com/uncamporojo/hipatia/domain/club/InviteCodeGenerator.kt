package com.uncamporojo.hipatia.domain.club

import java.text.Normalizer
import java.util.Locale
import kotlin.random.Random

/**
 * Generador puro de códigos privados de invitación para clubes de lectura.
 *
 * Formato resultante: `<PREFIX>-<SUFFIX>`, con prefijo alfanumérico de 2 a 6 caracteres
 * derivado del nombre del club y sufijo aleatorio de 6 caracteres sin símbolos ambiguos
 * (`I`, `O`, `0`, `1`).
 */
object InviteCodeGenerator {

    private const val RANDOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val SUFFIX_LENGTH = 6
    private const val MIN_PREFIX_LENGTH = 2
    private const val MAX_PREFIX_LENGTH = 6
    private const val DEFAULT_PREFIX = "CLUB"
    private val DIACRITICS_REGEX = Regex("\\p{M}+")

    fun generate(clubName: String, random: Random = Random.Default): String {
        val prefix = buildPrefix(clubName)
        val suffix = buildString(SUFFIX_LENGTH) {
            repeat(SUFFIX_LENGTH) {
                append(RANDOM_ALPHABET[random.nextInt(RANDOM_ALPHABET.length)])
            }
        }
        return "$prefix-$suffix"
    }

    private fun buildPrefix(clubName: String): String {
        val cleaned = Normalizer.normalize(clubName, Normalizer.Form.NFD)
            .replace(DIACRITICS_REGEX, "")
            .uppercase(Locale.ROOT)
            .filter { it in 'A'..'Z' || it in '0'..'9' }

        if (cleaned.isEmpty()) return DEFAULT_PREFIX

        return cleaned
            .take(MAX_PREFIX_LENGTH)
            .padEnd(MIN_PREFIX_LENGTH, 'X')
    }
}
