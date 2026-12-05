package com.uncamporojo.hipatia.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class BetaAccessRulesTest {

    @Test
    fun `resolveBetaAccessStatus devuelve NONE cuando no existe documento`() {
        assertEquals(
            BetaAccessStatus.NONE,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = null, hasDocument = false)
        )
        assertEquals(
            BetaAccessStatus.NONE,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = "approved", hasDocument = false)
        )
    }

    @Test
    fun `resolveBetaAccessStatus normaliza approved rejected y pending`() {
        assertEquals(
            BetaAccessStatus.APPROVED,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = " APPROVED ", hasDocument = true)
        )
        assertEquals(
            BetaAccessStatus.REJECTED,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = "Rejected", hasDocument = true)
        )
        assertEquals(
            BetaAccessStatus.PENDING,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = "pending", hasDocument = true)
        )
        assertEquals(
            BetaAccessStatus.PENDING,
            BetaAccessRules.resolveBetaAccessStatus(rawStatus = null, hasDocument = true)
        )
    }
}
