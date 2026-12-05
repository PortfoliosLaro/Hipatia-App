package com.uncamporojo.hipatia.domain.auth

/**
 * Estado del acceso a la Beta privada de Hipatia para el usuario autenticado.
 */
enum class BetaAccessStatus {
    LOADING,
    NONE,
    PENDING,
    APPROVED,
    REJECTED,
    ERROR
}

/**
 * Reglas puras para interpretar el estado de acceso a la Beta privada
 * a partir del documento `beta_access/{uid}` de Firestore.
 */
object BetaAccessRules {

    fun resolveBetaAccessStatus(rawStatus: String?, hasDocument: Boolean): BetaAccessStatus {
        if (!hasDocument) return BetaAccessStatus.NONE
        return when (rawStatus?.trim()?.lowercase()) {
            "approved" -> BetaAccessStatus.APPROVED
            "rejected" -> BetaAccessStatus.REJECTED
            else -> BetaAccessStatus.PENDING
        }
    }
}
