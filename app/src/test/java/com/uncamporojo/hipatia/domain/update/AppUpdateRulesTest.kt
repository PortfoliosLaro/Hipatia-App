package com.uncamporojo.hipatia.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateRulesTest {

    @Test
    fun `normalizeVersion limpia prefijo v y sufijo de flavor des`() {
        assertEquals("0.1.1-beta", AppUpdateRules.normalizeVersion("0.1.1-beta-des"))
        assertEquals("0.1.2-beta", AppUpdateRules.normalizeVersion("v0.1.2-beta"))
        assertEquals("0.2.0", AppUpdateRules.normalizeVersion(" V0.2.0-DES "))
    }

    @Test
    fun `compareVersions ordena correctamente semver prereleases y flavor des`() {
        assertTrue(AppUpdateRules.compareVersions("0.1.2-beta", "0.1.1-beta") > 0)
        assertTrue(AppUpdateRules.compareVersions("0.1.2-beta", "0.1.1-beta-des") > 0)
        assertEquals(0, AppUpdateRules.compareVersions("0.1.1-beta", "0.1.1-beta-des"))
        assertTrue(AppUpdateRules.compareVersions("0.1.1", "0.1.1-beta") > 0)
        assertTrue(AppUpdateRules.compareVersions("0.1.1-beta", "0.1.1-alpha") > 0)
        assertTrue(AppUpdateRules.compareVersions("0.10.0", "0.2.0") > 0)
    }

    @Test
    fun `selectBestApkAsset prioriza abi exacta sin confundir x86 con x86_64`() {
        val assets = listOf(
            apk("hipatia-0.1.2-beta-universal.apk"),
            apk("hipatia-0.1.2-beta-x86_64.apk"),
            apk("hipatia-0.1.2-beta-armeabi-v7a.apk"),
            apk("hipatia-0.1.2-beta-arm64-v8a.apk")
        )

        val arm64 = AppUpdateRules.selectBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("hipatia-0.1.2-beta-arm64-v8a.apk", arm64?.name)

        // Si el dispositivo solo declara x86 (sin x86_64), no debe elegir x86_64 sino universal
        val x86Fallback = AppUpdateRules.selectBestApkAsset(assets, listOf("x86"))
        assertEquals("hipatia-0.1.2-beta-universal.apk", x86Fallback?.name)
    }

    @Test
    fun `selectBestApkAsset ignora urls no seguras y usa unico apk como ultimo fallback`() {
        val insecure = listOf(
            AppReleaseAsset("hipatia-0.1.2-arm64-v8a.apk", "http://example.com/app.apk", 100L)
        )
        assertNull(AppUpdateRules.selectBestApkAsset(insecure, listOf("arm64-v8a")))

        val single = listOf(apk("hipatia-release.apk"))
        assertEquals("hipatia-release.apk", AppUpdateRules.selectBestApkAsset(single, listOf("arm64-v8a"))?.name)
    }

    @Test
    fun `parseLatestApplicableRelease ignora drafts respeta skippedTag y elige la mayor`() {
        val json = """
            [
              {
                "tag_name": "0.1.3-beta",
                "name": "0.1.3-beta",
                "draft": true,
                "prerelease": true,
                "html_url": "https://github.com/PortfoliosLaro/Hipatia-App/releases/tag/0.1.3-beta",
                "body": "Borrador",
                "assets": []
              },
              {
                "tag_name": "0.1.2-beta",
                "name": "Hipatia 0.1.2-beta",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/PortfoliosLaro/Hipatia-App/releases/tag/0.1.2-beta",
                "body": "Notas de 0.1.2-beta",
                "assets": [
                  {
                    "name": "hipatia-0.1.2-beta-arm64-v8a.apk",
                    "browser_download_url": "https://github.com/PortfoliosLaro/Hipatia-App/releases/download/0.1.2-beta/hipatia-0.1.2-beta-arm64-v8a.apk",
                    "size": 12345678
                  }
                ]
              },
              {
                "tag_name": "0.1.1-beta",
                "name": "0.1.1-beta",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/PortfoliosLaro/Hipatia-App/releases/tag/0.1.1-beta",
                "body": "Actual",
                "assets": []
              }
            ]
        """.trimIndent()

        val found = AppUpdateRules.parseLatestApplicableRelease(
            json = json,
            currentVersionName = "0.1.1-beta-des",
            skippedTag = null,
            supportedAbis = listOf("arm64-v8a")
        )
        assertNotNull(found)
        assertEquals("0.1.2-beta", found?.tagName)
        assertEquals("Notas de 0.1.2-beta", found?.releaseNotes)
        assertEquals("hipatia-0.1.2-beta-arm64-v8a.apk", found?.apkAsset?.name)

        val skipped = AppUpdateRules.parseLatestApplicableRelease(
            json = json,
            currentVersionName = "0.1.1-beta",
            skippedTag = "0.1.2-beta",
            supportedAbis = listOf("arm64-v8a")
        )
        assertNull(skipped)

        val upToDate = AppUpdateRules.parseLatestApplicableRelease(
            json = json,
            currentVersionName = "0.1.2-beta",
            skippedTag = null,
            supportedAbis = listOf("arm64-v8a")
        )
        assertNull(upToDate)
    }

    @Test
    fun `parseLatestApplicableRelease trata null json en body y name como cadena vacia`() {
        val json = """
            [
              {
                "tag_name": "0.1.2-beta",
                "name": null,
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/PortfoliosLaro/Hipatia-App/releases/tag/0.1.2-beta",
                "body": null,
                "assets": []
              }
            ]
        """.trimIndent()

        val found = AppUpdateRules.parseLatestApplicableRelease(
            json = json,
            currentVersionName = "0.1.1-beta",
            skippedTag = null,
            supportedAbis = listOf("arm64-v8a")
        )
        assertNotNull(found)
        assertEquals("", found?.releaseNotes)
    }

    @Test
    fun `parseLatestApplicableRelease devuelve null si json es invalido`() {
        assertNull(
            AppUpdateRules.parseLatestApplicableRelease(
                json = "{invalido",
                currentVersionName = "0.1.1-beta",
                skippedTag = null,
                supportedAbis = listOf("arm64-v8a")
            )
        )
    }

    private fun apk(name: String): AppReleaseAsset = AppReleaseAsset(
        name = name,
        downloadUrl = "https://github.com/PortfoliosLaro/Hipatia-App/releases/download/0.1.2-beta/$name",
        sizeBytes = 10_000_000L
    )
}
