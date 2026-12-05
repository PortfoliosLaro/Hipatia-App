package com.uncamporojo.hipatia.domain.update

import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import org.json.JSONArray
import org.json.JSONObject

/**
 * Asset descargable perteneciente a una release de GitHub.
 */
data class AppReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

/**
 * Metadatos de una release aplicable detectada en GitHub Releases.
 */
data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val apkAsset: AppReleaseAsset?
)

/**
 * Reglas puras de dominio para normalizar y comparar versiones SemVer,
 * seleccionar el APK óptimo según las ABIs del dispositivo y parsear
 * la respuesta de GitHub Releases sin dependencias de Android.
 */
object AppUpdateRules {

    /**
     * Normaliza una cadena de versión eliminando espacios, prefijo `v`/`V`
     * y el sufijo de flavor `-des` al final.
     */
    fun normalizeVersion(raw: String): String {
        var clean = raw.trim()
        if (clean.startsWith("v", ignoreCase = true)) {
            clean = clean.substring(1).trim()
        }
        if (clean.endsWith("-des", ignoreCase = true)) {
            clean = clean.dropLast(4).trim()
        }
        return clean
    }

    /**
     * Compara dos versiones siguiendo SemVer con soporte para pre-releases
     * (una versión estable siempre es superior a su equivalente pre-release).
     *
     * @return `< 0` si [left] < [right], `0` si son equivalentes, `> 0` si [left] > [right].
     */
    fun compareVersions(left: String, right: String): Int {
        val leftNorm = normalizeVersion(left)
        val rightNorm = normalizeVersion(right)
        if (leftNorm.equals(rightNorm, ignoreCase = true)) return 0

        val (leftCore, leftPre) = splitCoreAndPrerelease(leftNorm)
        val (rightCore, rightPre) = splitCoreAndPrerelease(rightNorm)

        val coreCount = maxOf(leftCore.size, rightCore.size)
        for (i in 0 until coreCount) {
            val l = leftCore.getOrElse(i) { 0 }
            val r = rightCore.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }

        if (leftPre == null && rightPre == null) return 0
        if (leftPre == null) return 1
        if (rightPre == null) return -1

        val preCount = maxOf(leftPre.size, rightPre.size)
        for (i in 0 until preCount) {
            val lSeg = leftPre.getOrNull(i) ?: return -1
            val rSeg = rightPre.getOrNull(i) ?: return 1

            val lNum = lSeg.toIntOrNull()
            val rNum = rSeg.toIntOrNull()
            val cmp = when {
                lNum != null && rNum != null -> lNum.compareTo(rNum)
                lNum != null -> -1
                rNum != null -> 1
                else -> lSeg.lowercase().compareTo(rSeg.lowercase())
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    /**
     * Selecciona el APK más adecuado entre [assets] respetando el orden de [supportedAbis],
     * con fallback a `universal` o a un único `.apk` disponible.
     */
    fun selectBestApkAsset(
        assets: List<AppReleaseAsset>,
        supportedAbis: List<String>
    ): AppReleaseAsset? {
        val apkAssets = assets.filter {
            it.name.trim().endsWith(".apk", ignoreCase = true) &&
                LibrarySanitizer.isSafeHttpsUrl(it.downloadUrl)
        }
        if (apkAssets.isEmpty()) return null

        for (rawAbi in supportedAbis) {
            val abi = rawAbi.trim().lowercase()
            if (abi.isEmpty()) continue
            val match = apkAssets.firstOrNull { asset ->
                val lowerName = asset.name.trim().lowercase()
                lowerName.endsWith("-$abi.apk") || lowerName.endsWith("_$abi.apk")
            }
            if (match != null) return match
        }

        val universal = apkAssets.firstOrNull { asset ->
            val lowerName = asset.name.trim().lowercase()
            lowerName.endsWith("-universal.apk") ||
                lowerName.endsWith("_universal.apk") ||
                lowerName == "universal.apk"
        }
        if (universal != null) return universal

        return apkAssets.singleOrNull()
    }

    /**
     * Parsea el JSON de GitHub Releases (`/releases`) y devuelve la release aplicable
     * más reciente por encima de [currentVersionName], ignorando borradores (`draft`)
     * y respetando [skippedTag].
     */
    fun parseLatestApplicableRelease(
        json: String,
        currentVersionName: String,
        skippedTag: String?,
        supportedAbis: List<String>
    ): AppReleaseInfo? {
        if (json.isBlank() || currentVersionName.isBlank()) return null

        val array = runCatching { JSONArray(json) }.getOrNull() ?: return null
        val candidates = mutableListOf<AppReleaseInfo>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = parseReleaseObject(obj, supportedAbis) ?: continue
            if (compareVersions(parsed.versionName, currentVersionName) > 0) {
                candidates += parsed
            }
        }

        val latest = candidates.maxWithOrNull { a, b ->
            compareVersions(a.versionName, b.versionName)
        } ?: return null

        if (!skippedTag.isNullOrBlank() &&
            latest.tagName.equals(skippedTag.trim(), ignoreCase = true)
        ) {
            return null
        }
        return latest
    }

    private fun parseReleaseObject(
        obj: JSONObject,
        supportedAbis: List<String>
    ): AppReleaseInfo? {
        if (obj.optBoolean("draft", false)) return null

        val tagName = optTrimmedString(obj, "tag_name")
        if (tagName.isEmpty()) return null

        val htmlUrl = optTrimmedString(obj, "html_url")
        if (!LibrarySanitizer.isSafeHttpsUrl(htmlUrl)) return null

        val rawName = optTrimmedString(obj, "name")
        val versionCandidate = normalizeVersion(tagName).ifEmpty { normalizeVersion(rawName) }
        if (versionCandidate.isEmpty()) return null

        val assetsArray = obj.optJSONArray("assets")
        val assets = buildList {
            if (assetsArray != null) {
                for (j in 0 until assetsArray.length()) {
                    val assetObj = assetsArray.optJSONObject(j) ?: continue
                    val name = optTrimmedString(assetObj, "name")
                    val downloadUrl = optTrimmedString(assetObj, "browser_download_url")
                    val size = assetObj.optLong("size", 0L).coerceAtLeast(0L)
                    if (name.isNotEmpty() && LibrarySanitizer.isSafeHttpsUrl(downloadUrl)) {
                        add(AppReleaseAsset(name = name, downloadUrl = downloadUrl, sizeBytes = size))
                    }
                }
            }
        }

        val rawNotes = optTrimmedString(obj, "body")
        return AppReleaseInfo(
            tagName = tagName,
            versionName = versionCandidate,
            releaseNotes = rawNotes,
            htmlUrl = htmlUrl,
            isPrerelease = obj.optBoolean("prerelease", false),
            apkAsset = selectBestApkAsset(assets, supportedAbis)
        )
    }

    private fun optTrimmedString(obj: JSONObject, key: String): String =
        if (obj.isNull(key)) "" else obj.optString(key, "").trim()

    private fun splitCoreAndPrerelease(normalized: String): Pair<List<Int>, List<String>?> {
        val dashIdx = normalized.indexOf('-')
        val corePart = if (dashIdx >= 0) normalized.substring(0, dashIdx) else normalized
        val prePart = if (dashIdx >= 0) normalized.substring(dashIdx + 1).trim() else ""

        val coreNumbers = corePart.split('.').map { segment ->
            segment.trim().toIntOrNull() ?: 0
        }
        val preSegments = prePart
            .takeIf { it.isNotEmpty() }
            ?.split('.', '-')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }

        return coreNumbers to preSegments
    }
}
