package com.uncamporojo.hipatia.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class DiamWallSolverTest {

    @Test
    fun solveSyncExtractsSeedAndProducesValidSha1Nonce() {
        val seed = "41422B6700112233445566778899AABBCCDDEEFF"
        val html = """
            <html>
            <head><title>Checking your browser...</title></head>
            <body>
            <script>
            var a0_0x2a54=['$seed','c_token=','array'];
            </script>
            </body>
            </html>
        """.trimIndent()

        assertTrue(DiamWallSolver.looksLikeChallenge(503, html))
        assertTrue(DiamWallSolver.looksLikeChallenge(200, html))
        assertFalse(DiamWallSolver.looksLikeChallenge(200, "<html><body>Normal page</body></html>"))
        assertFalse(DiamWallSolver.looksLikeBlock(503, html))

        val result = DiamWallSolver.solveSync(html)
        assertNotNull(result)
        val (cToken, cTime) = result!!
        assertTrue(cToken.startsWith(seed))
        assertTrue(cTime.toDoubleOrNull() != null)

        val n1 = seed[0].digitToInt(16)
        assertEquals(4, n1)
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(cToken.toByteArray(StandardCharsets.UTF_8))
        assertEquals(0xB0.toByte(), digest[n1])
        assertEquals(0x0B.toByte(), digest[n1 + 1])
    }

    @Test
    fun solveSyncReturnsNullWithoutValidSeedAndSolveAndStorePersistsCookies() {
        assertNull(DiamWallSolver.solveSync("<html><title>Checking your browser...</title></html>"))
        assertNull(DiamWallSolver.solveSync("var a0_0x2a54=['NOTHEX','c_token='];"))
        assertFalse(DiamWallSolver.looksLikeChallenge(200, "<title>Checking your browser...</title>"))

        val seed = "41422B6700112233445566778899AABBCCDDEEFF"
        val html = "<script>var a0=['$seed','c_token='];</script>"
        HipatiaHttpClient.clearCookies()
        try {
            assertNull(DiamWallSolver.solveAndStoreCookies("not-a-url", html))
            assertNull(DiamWallSolver.solveAndStoreCookies("https://z-lib.gl/s/dune", "<html>no seed</html>"))

            val header = DiamWallSolver.solveAndStoreCookies("https://z-lib.gl/s/dune", html)
            assertNotNull(header)
            assertTrue(header!!.startsWith("c_token=$seed"))
            assertTrue(header.contains("; c_time="))

            val storedCookies = HipatiaHttpClient.getCookiesForUrl("https://z-lib.gl/s/dune")
            assertTrue(storedCookies.any { it.name == "c_token" && it.value.startsWith(seed) })
            assertTrue(storedCookies.any { it.name == "c_time" })
        } finally {
            HipatiaHttpClient.clearCookies()
        }
    }

    @Test
    fun looksLikeBlockDetects517AccessDeniedAndUnusualTraffic() {
        assertTrue(DiamWallSolver.looksLikeBlock(517, ""))
        assertTrue(DiamWallSolver.looksLikeBlock(200, "<title>Access Denied | DiamWall</title>"))
        assertTrue(
            DiamWallSolver.looksLikeBlock(
                403,
                "<p>We detected unusual traffic from your computer network.</p>"
            )
        )
        assertFalse(DiamWallSolver.looksLikeBlock(200, "<html><body>OK</body></html>"))
    }

    @Test
    fun backgroundChallengeSolver_isUsableHtmlRequiresMinimum1000Chars() {
        assertFalse(BackgroundChallengeSolver.isUsableHtml(null))
        assertFalse(BackgroundChallengeSolver.isUsableHtml(""))
        assertFalse(BackgroundChallengeSolver.isUsableHtml("x".repeat(999)))
        assertTrue(BackgroundChallengeSolver.isUsableHtml("x".repeat(1000)))
        assertTrue(BackgroundChallengeSolver.isUsableHtml("<html>${"a".repeat(1500)}</html>"))
    }
}
