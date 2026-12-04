package com.uncamporojo.hipatia.data.catalog.search

import info.debatty.java.stringsimilarity.Damerau
import info.debatty.java.stringsimilarity.JaroWinkler

/**
 * Similitud difusa entre palabras normalizadas, apoyada en `java-string-similarity`
 * (distancia Damerau-Levenshtein y Jaro-Winkler) para tolerar erratas y transposiciones.
 */
object FuzzyMatcher {

    private val damerau = Damerau()
    private val jaroWinkler = JaroWinkler()

    /** Ediciones permitidas según la longitud de la palabra más corta (evita falsos positivos en palabras cortas). */
    fun maxEdits(length: Int): Int = when {
        length <= 4 -> 0
        length <= 8 -> 1
        else -> 2
    }

    /**
     * Devuelve un valor entre 0 y 1: 1.0 exacta, 0.95 prefijo, ~0.88 errata dentro del umbral,
     * 0.8 por Jaro-Winkler en palabras largas y 0 si no hay parecido suficiente.
     */
    fun tokenSimilarity(query: String, candidate: String): Double {
        if (query.isEmpty() || candidate.isEmpty()) return 0.0
        if (query == candidate) return 1.0
        if (query.length >= 4 && candidate.startsWith(query)) return 0.95
        val shortest = minOf(query.length, candidate.length)
        val allowed = maxEdits(shortest)
        if (allowed > 0) {
            val edits = damerau.distance(query, candidate).toInt()
            if (edits in 1..allowed) return 0.88 - 0.06 * (edits - 1)
        }
        if (shortest >= 6 && jaroWinkler.similarity(query, candidate) >= 0.95) return 0.8
        return 0.0
    }

    /** Mejor similitud de [query] contra cualquier palabra de [candidates]. */
    fun bestSimilarity(query: String, candidates: Collection<String>): Double {
        var best = 0.0
        for (candidate in candidates) {
            val similarity = tokenSimilarity(query, candidate)
            if (similarity > best) best = similarity
            if (best >= 1.0) break
        }
        return best
    }

    /** Palabra de [candidates] más parecida a [query] (similitud mínima [minSimilarity]), si existe. */
    fun closest(query: String, candidates: Collection<String>, minSimilarity: Double = 0.8): String? {
        var bestToken: String? = null
        var bestScore = minSimilarity
        for (candidate in candidates) {
            val similarity = tokenSimilarity(query, candidate)
            if (similarity > bestScore || (similarity == bestScore && bestToken == null)) {
                bestScore = similarity
                bestToken = candidate
            }
        }
        return bestToken
    }
}
