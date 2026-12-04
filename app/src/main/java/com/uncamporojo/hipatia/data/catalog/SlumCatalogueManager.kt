package com.uncamporojo.hipatia.data.catalog

import com.uncamporojo.hipatia.data.local.HipatiaPreferencesManager
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Familia de biblioteca digital a la que pertenece un espejo monitorizado en `open-slum.org`.
 *
 * @property wireName Clave estable para serialización en preferencias y caché JSON.
 * @property pageFile Ruta de la página HTML en `https://open-slum.org/`.
 * @property displayName Nombre legible para interfaz de usuario.
 */
enum class MirrorService(
    val wireName: String,
    val pageFile: String,
    val displayName: String
) {
    LIBGEN("libgen", "libgen.html", "Library Genesis"),
    ZLIBRARY("zlibrary", "zlibrary.html", "Z-Library"),
    WELIB("welib", "other.html", "WeLib"),
    ANNAS_ARCHIVE("annasArchive", "annas.html", "Anna's Archive")
}

/**
 * Último estado operativo reportado por `open-slum.org` para un espejo.
 */
enum class SlumStatus {
    UP,
    PROTECTED,
    DEGRADED,
    DOWN,
    UNKNOWN
}

/**
 * Capa de protección anti-bot detectada en el espejo, ordenada de menor a mayor fricción sin navegador.
 *
 * @property rank Prioridad de ordenación automática (menor valor se intenta primero).
 * @property label Etiqueta descriptiva para la pantalla de ajustes de espejos.
 */
enum class Protection(
    val rank: Int,
    val label: String
) {
    NONE(0, "Sin protección"),
    DIAMWALL(1, "DiamWall"),
    DDOS_GUARD(2, "DDoS-Guard"),
    CLOUDFLARE(3, "Cloudflare"),
    UNKNOWN(4, "Desconocida");

    /**
     * Indica si un cliente HTTP estándar tiene opción de resolver el acceso sin WebView interactivo.
     */
    val solvableHeadless: Boolean
        get() = this == NONE || this == DIAMWALL
}

/**
 * Espejo individual reportado por `open-slum.org` (o semilla segura de arranque).
 *
 * @property service Familia de catálogo a la que pertenece el espejo.
 * @property url URL normalizada sin barra final (p. ej. `https://z-lib.gl`).
 * @property host Host sin esquema ni puerto, clave estable para preferencias de usuario.
 * @property status Estado de disponibilidad según SLUM.
 * @property protection Nivel/proveedor de protección anti-bot.
 * @property httpStatus Último código HTTP observado por SLUM (`null` si no hubo conexión).
 * @property latencyMs Latencia medida por SLUM en milisegundos, o `null` si no está disponible.
 * @property isFallback `true` cuando proviene de las semillas mínimas locales antes de obtener respuesta o caché de SLUM.
 */
data class SlumSite(
    val service: MirrorService,
    val url: String,
    val host: String,
    val status: SlumStatus,
    val protection: Protection,
    val httpStatus: Int? = null,
    val latencyMs: Int? = null,
    val isFallback: Boolean = false
) {
    /**
     * `true` si SLUM reporta el espejo caído; nunca debe usarse para buscar o descargar.
     */
    val isDown: Boolean
        get() = status == SlumStatus.DOWN

    /**
     * Indica si el espejo puede intentarse (no está marcado como [SlumStatus.DOWN]).
     */
    val isAttemptable: Boolean
        get() = !isDown

    /**
     * Nivel de prioridad por estado dentro del modo automático.
     */
    val statusTier: Int
        get() = when (status) {
            SlumStatus.UP -> 0
            SlumStatus.DEGRADED -> 1
            SlumStatus.PROTECTED -> 2
            SlumStatus.UNKNOWN -> 3
            SlumStatus.DOWN -> 9
        }
}

/**
 * Vista combinada de un espejo para ajustes: estado en SLUM junto con el interruptor del usuario.
 *
 * @property site Datos del espejo procedentes de SLUM o semilla inicial.
 * @property enabled Preferencia del usuario para este host (independiente de si SLUM lo reporta caído).
 */
data class InstanceView(
    val site: SlumSite,
    val enabled: Boolean
) {
    val isDown: Boolean get() = site.isDown
    val host: String get() = site.host
    val url: String get() = site.url
}

/**
 * Resultado de un refresco manual o programado desde `open-slum.org`.
 *
 * @property changes Lista legible de altas y bajas detectadas (p. ej. `+ z-lib.gl (ZLIBRARY)`).
 * @property hasMirrorList `true` si la app dispone de una lista real de espejos (de red o caché persistida).
 */
data class MirrorRefreshResult(
    val changes: List<String>,
    val hasMirrorList: Boolean
)

/**
 * Gestor unificado del catálogo de espejos (`open-slum.org`) y preferencias de instancias.
 *
 * Absorbe las responsabilidades de `CatalogMirrorConfig` junto con el catálogo dinámico de SLUM:
 * - Descarga en paralelo `annas.html`, `libgen.html`, `zlibrary.html` y `other.html` (filtrando WeLib).
 * - Mantiene caché en memoria (TTL 10 min) y respaldo JSON persistente en [HipatiaPreferencesManager].
 * - Proporciona semillas seguras mínimas ([LIBGEN_FALLBACK], [ZLIBRARY_EAPI_FALLBACK]) solo mientras
 *   SLUM no haya respondido y no exista caché previa.
 * - Gestiona modo automático/manual, activación por host, reordenación y cooldown local de 5 min
 *   tras 3 fallos consecutivos.
 */
object SlumCatalogueManager {

    const val SLUM_BASE_URL: String = "https://open-slum.org"
    const val CACHE_TTL_MS: Long = 10L * 60L * 1000L
    const val RETRY_AFTER_FAILED_FETCH_MS: Long = 30L * 1000L
    const val FAILURE_THRESHOLD: Int = 3
    const val COOLDOWN_DURATION_MS: Long = 5L * 60L * 1000L

    /** Semillas seguras mínimas para LibGen cuando aún no hay caché ni respuesta de SLUM. */
    val LIBGEN_FALLBACK: List<String> = listOf(
        "https://libgen.li",
        "https://libgen.vg",
        "https://libgen.bz",
        "https://libgen.gl",
        "https://libgen.la"
    )

    /** Semillas seguras mínimas para Z-Library eAPI priorizando espejos con `/eapi/` activo comprobado. */
    val ZLIBRARY_EAPI_FALLBACK: List<String> = listOf(
        "https://z-lib.by",
        "https://z-library.ec",
        "https://z-library.im",
        "https://z-lib.gd",
        "https://go-to-library.sk",
        "https://z-lib.fo",
        "https://library-access.sk",
        "https://z-library.sk",
        "https://z-lib.sk",
        "https://1lib.sk",
        "https://libb.la",
        "https://zlib.li",
        "https://z-lib.gl",
        "https://es.z-lib.gl"
    )

    /** Semillas seguras mínimas para Anna's Archive cuando aún no hay caché ni respuesta de SLUM. */
    val ANNAS_ARCHIVE_FALLBACK: List<String> = listOf(
        "https://annas-archive.gd",
        "https://annas-archive.gl",
        "https://annas-archive.pk",
        "https://annas-archive.li",
        "https://annas-archive.org"
    )

    /** Semillas seguras mínimas para WeLib cuando aún no hay caché ni respuesta de SLUM. */
    val WELIB_FALLBACK: List<String> = listOf(
        "https://welib.org"
    )

    private val OTHER_PAGE_SKIP_HOSTS: Set<String> = setOf(
        "libstc.nexus",
        "liber3.eth.limo",
        "library.memoryoftheworld.org"
    )

    private val STATUS_WORD_REGEX =
        Regex("""\b(up|protected|degraded|down|unknown)\b""", RegexOption.IGNORE_CASE)
    private val DIGITS_REGEX = Regex("""\d+""")

    private data class MirrorHealth(
        val consecutiveFailures: Int = 0,
        val cooldownUntilMs: Long = 0L
    )

    private val catalogueLock = Any()
    private val prefsLock = Any()
    private val healthByMirror = ConcurrentHashMap<String, MirrorHealth>()
    private val fetchExecutor = Executors.newFixedThreadPool(MirrorService.entries.size)

    @Volatile
    private var prefsManager: HipatiaPreferencesManager? = null

    @Volatile
    private var cache: Map<MirrorService, List<SlumSite>> = emptyMap()

    @Volatile
    private var fetchedAtMs: Long? = null

    @Volatile
    private var lastAttemptAtMs: Long? = null

    @Volatile
    private var lastFetchSucceeded: Boolean = true

    @Volatile
    private var inMemoryAutoMode: Boolean = true
    private val inMemoryManualOrder = ConcurrentHashMap<String, List<String>>()
    private val inMemoryDisabledHosts = ConcurrentHashMap<String, List<String>>()

    /**
     * Conecta [HipatiaPreferencesManager] para persistir la caché de SLUM y las preferencias de usuario,
     * restaurando automáticamente la caché previa si existe en disco.
     */
    fun init(prefsManager: HipatiaPreferencesManager) {
        this.prefsManager = prefsManager
        restoreFromPreferences(prefsManager)
    }

    /**
     * Carga de forma perezosa la caché de SLUM desde [prefsManager] si la caché en memoria está vacía.
     */
    fun ensureInitialized(prefsManager: HipatiaPreferencesManager? = null) {
        if (prefsManager != null && this.prefsManager == null) {
            this.prefsManager = prefsManager
        }
        val activePrefs = this.prefsManager ?: return
        if (cache.isEmpty()) {
            restoreFromPreferences(activePrefs)
        }
    }

    /**
     * Indica si la selección de espejos está en modo automático (por defecto `true`).
     */
    fun isAutoMode(): Boolean {
        val prefs = prefsManager
        return if (prefs != null) {
            prefs.isMirrorAutoMode()
        } else {
            inMemoryAutoMode
        }
    }

    /**
     * Cambia entre modo automático (`true`) y ordenación manual (`false`).
     */
    fun setAutoMode(auto: Boolean) {
        inMemoryAutoMode = auto
        prefsManager?.setMirrorAutoMode(auto)
    }

    /**
     * Activa o desactiva un host concreto para el [service] indicado.
     */
    fun setEnabled(service: MirrorService, host: String, enabled: Boolean) {
        val cleanHost = normalizeHost(host) ?: return
        synchronized(prefsLock) {
            val map = readHostMap(isOrder = false).toMutableMap()
            val list = map[service.wireName].orEmpty().toMutableList()
            if (enabled) {
                list.removeAll { it.equals(cleanHost, ignoreCase = true) }
            } else if (list.none { it.equals(cleanHost, ignoreCase = true) }) {
                list.add(cleanHost)
            }
            map[service.wireName] = list
            writeHostMap(isOrder = false, map = map)
        }
    }

    /**
     * Desplaza [host] en [delta] posiciones dentro del orden manual del [service]
     * (materializando el orden visible actual si aún no había orden manual guardado).
     */
    fun move(service: MirrorService, host: String, delta: Int) {
        val cleanHost = normalizeHost(host) ?: return
        if (delta == 0) return
        synchronized(prefsLock) {
            val currentViews = buildViewsFromLocalState(service)
            val hosts = currentViews.map { it.host }.toMutableList()
            val index = hosts.indexOfFirst { it.equals(cleanHost, ignoreCase = true) }
            if (index == -1) return
            val target = (index + delta).coerceIn(0, hosts.lastIndex)
            if (target == index) return
            val moved = hosts.removeAt(index)
            hosts.add(target, moved)

            val map = readHostMap(isOrder = true).toMutableMap()
            map[service.wireName] = hosts
            writeHostMap(isOrder = true, map = map)
        }
    }

    /**
     * Devuelve todos los espejos de [service] en su orden de visualización (automático o manual),
     * incluyendo caídos y desactivados junto con su estado [InstanceView.enabled].
     */
    fun instances(service: MirrorService, force: Boolean = false): List<InstanceView> {
        ensureInitialized()
        val sites = sitesForService(service, force = force)
        return buildViews(service, sites)
    }

    /**
     * Devuelve las URLs utilizables para [service] ordenadas según la preferencia del usuario:
     * excluye espejos `DOWN` en SLUM, deshabilitados por el usuario y, opcionalmente, los que
     * requieren navegador ([headlessOnly]). También evita espejos en cooldown local salvo que todos
     * los candidatos estén temporalmente en cooldown.
     */
    fun enabledUrls(
        service: MirrorService,
        force: Boolean = false,
        headlessOnly: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val views = instances(service, force = force)
        val candidates = views.filter { view ->
            view.enabled &&
                view.site.isAttemptable &&
                (!headlessOnly || view.site.protection.solvableHeadless)
        }
        if (candidates.isEmpty()) return emptyList()

        val notInCooldown = candidates.filter { !isHostInCooldown(it.host, nowMs) }
        val selected = if (notInCooldown.isNotEmpty()) notInCooldown else candidates
        return selected.map { it.url }
    }

    /**
     * Filtra una lista arbitraria de URLs descartando los hosts desactivados explícitamente
     * por el usuario para [service].
     */
    fun filterEnabledUrls(service: MirrorService, urls: List<String>): List<String> {
        ensureInitialized()
        val disabled = readHostMap(isOrder = false)[service.wireName]
            .orEmpty()
            .mapNotNull { normalizeHost(it) }
            .toSet()
        if (disabled.isEmpty()) return urls
        return urls.filter { url ->
            val host = extractHost(url)
            host == null || host !in disabled
        }
    }

    /**
     * Fuerza una actualización completa desde `open-slum.org` y devuelve los cambios detectados.
     */
    fun refresh(): MirrorRefreshResult {
        ensureInitialized()
        val before = synchronized(catalogueLock) { cache }
        val after = fetchAll(force = true)

        val changes = mutableListOf<String>()
        for (service in MirrorService.entries) {
            val oldHosts = before[service].orEmpty().map { it.host }.toSet()
            val newHosts = after[service].orEmpty().map { it.host }.toSet()
            for (added in (newHosts - oldHosts).sorted()) {
                changes.add("+ $added (${service.name})")
            }
            for (removed in (oldHosts - newHosts).sorted()) {
                changes.add("- $removed (${service.name})")
            }
        }
        return MirrorRefreshResult(
            changes = changes,
            hasMirrorList = lastFetchSucceeded
        )
    }

    /**
     * Obtiene en paralelo el catálogo completo de espejos de `open-slum.org`, respetando el TTL
     * de 10 minutos y conservando datos cacheados si alguna página falla temporalmente.
     */
    fun fetchAll(force: Boolean = false): Map<MirrorService, List<SlumSite>> {
        ensureInitialized()
        val nowMs = System.currentTimeMillis()
        synchronized(catalogueLock) {
            val cached = cache
            if (!force && isFreshLocked(nowMs) && cached.isNotEmpty()) {
                return cached
            }
            val nothingKnown = cached.values.all { it.isEmpty() }
            val lastAttempt = lastAttemptAtMs
            if (!force &&
                nothingKnown &&
                lastAttempt != null &&
                nowMs - lastAttempt < RETRY_AFTER_FAILED_FETCH_MS
            ) {
                return cached
            }
            lastAttemptAtMs = nowMs
        }

        val futures = MirrorService.entries.associateWith { service ->
            CompletableFuture.supplyAsync({ fetchOnePage(service) }, fetchExecutor)
        }

        val fetchedByService = MirrorService.entries.associateWith { service ->
            runCatching { futures.getValue(service).get() }.getOrDefault(emptyList())
        }

        val merged = synchronized(catalogueLock) {
            val previous = cache
            val next = LinkedHashMap<MirrorService, List<SlumSite>>()
            for (service in MirrorService.entries) {
                val freshSites = fetchedByService[service].orEmpty()
                if (freshSites.isNotEmpty() || !previous.containsKey(service)) {
                    next[service] = freshSites
                } else {
                    next[service] = previous[service].orEmpty()
                }
            }
            cache = next
            val gotAnything = next.values.any { it.isNotEmpty() }
            lastFetchSucceeded = gotAnything
            fetchedAtMs = if (gotAnything) System.currentTimeMillis() else null
            next
        }

        if (merged.values.any { it.isNotEmpty() }) {
            persistToPreferences(merged)
        }
        return merged
    }

    /**
     * Indica si [mirrorOrHost] se encuentra actualmente en cooldown local por fallos recientes.
     */
    fun isMirrorInCooldown(
        mirrorOrHost: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val host = normalizeHost(mirrorOrHost) ?: return false
        return isHostInCooldown(host, nowMs)
    }

    /**
     * Registra una respuesta satisfactoria en [mirrorOrHost], reiniciando fallos y levantando cualquier cooldown.
     */
    fun recordMirrorSuccess(mirrorOrHost: String) {
        val host = normalizeHost(mirrorOrHost) ?: return
        healthByMirror.remove(host)
    }

    /**
     * Registra un fallo consecutivo en [mirrorOrHost]. Al alcanzar [FAILURE_THRESHOLD] fallos
     * consecutivos, el espejo entra en cooldown local de [COOLDOWN_DURATION_MS] (5 minutos).
     */
    fun recordMirrorFailure(
        mirrorOrHost: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val host = normalizeHost(mirrorOrHost) ?: return
        healthByMirror.compute(host) { _, current ->
            val nextFailures = (current?.consecutiveFailures ?: 0) + 1
            val cooldownUntil = if (nextFailures >= FAILURE_THRESHOLD) {
                nowMs + COOLDOWN_DURATION_MS
            } else {
                current?.cooldownUntilMs ?: 0L
            }
            MirrorHealth(
                consecutiveFailures = nextFailures,
                cooldownUntilMs = cooldownUntil
            )
        }
    }

    /**
     * Parsea una página HTML individual de `open-slum.org` en una lista de [SlumSite].
     * Expuesto públicamente para pruebas unitarias sin conexión.
     */
    fun parseSlumPageHtml(html: String, service: MirrorService): List<SlumSite> {
        if (html.isBlank()) return emptyList()
        val document = Jsoup.parse(html)
        val sites = mutableListOf<SlumSite>()

        for (card in document.select("div.card[id]")) {
            val link = card.selectFirst("a.card-title") ?: continue
            val href = link.attr("href").trim()
            if (href.isEmpty()) continue

            val normalizedUrl = normalizeSlumUrl(href) ?: continue
            val host = extractHost(normalizedUrl) ?: continue

            if (service == MirrorService.WELIB) {
                if (!host.contains("welib") || host in OTHER_PAGE_SKIP_HOSTS) {
                    continue
                }
            }

            val status = parseStatus(card)
            val protection = parseProtection(card, status)

            sites.add(
                SlumSite(
                    service = service,
                    url = normalizedUrl,
                    host = host,
                    status = status,
                    protection = protection,
                    httpStatus = parseIntAfterLabel(card, "Status:"),
                    latencyMs = parseIntAfterLabel(card, "Latency:"),
                    isFallback = false
                )
            )
        }
        return sites
    }

    /**
     * Ordenación automática estándar de SLUM: espejos no caídos primero, ordenados por
     * [Protection.rank], [SlumSite.statusTier], latencia en ms y host alfabético.
     */
    fun sortAuto(sites: Iterable<SlumSite>): List<SlumSite> {
        return sites.sortedWith(
            compareBy<SlumSite>(
                { it.isDown },
                { it.protection.rank },
                { it.statusTier },
                { it.latencyMs ?: Int.MAX_VALUE },
                { it.host }
            )
        )
    }

    @Volatile
    private var isTestSeeded: Boolean = false

    /**
     * Restaura completamente el estado en memoria de espejos, salud y caché para pruebas unitarias.
     */
    fun resetForTests() {
        synchronized(catalogueLock) {
            cache = emptyMap()
            fetchedAtMs = null
            lastAttemptAtMs = null
            lastFetchSucceeded = true
            isTestSeeded = false
        }
        healthByMirror.clear()
        inMemoryAutoMode = true
        inMemoryManualOrder.clear()
        inMemoryDisabledHosts.clear()
        prefsManager = null
    }

    /**
     * Precarga caché en memoria durante pruebas unitarias sin necesidad de red.
     */
    internal fun seedCacheForTests(
        sitesByService: Map<MirrorService, List<SlumSite>>,
        fetchedAtMs: Long = System.currentTimeMillis()
    ) {
        synchronized(catalogueLock) {
            cache = sitesByService.toMap()
            this.fetchedAtMs = fetchedAtMs
            lastFetchSucceeded = sitesByService.values.any { it.isNotEmpty() }
            isTestSeeded = true
        }
    }

    private fun fetchOnePage(service: MirrorService): List<SlumSite> {
        val url = "$SLUM_BASE_URL/${service.pageFile}"
        val response = HipatiaHttpClient.executeGet(
            url = url,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 20_000,
            maxChars = 1_500_000
        )
        val body = response.body
        if (response.statusCode != 200 || body.isNullOrBlank()) {
            return emptyList()
        }
        return parseSlumPageHtml(body, service)
    }

    private fun sitesForService(service: MirrorService, force: Boolean): List<SlumSite> {
        val all = fetchAll(force = force)
        val realSites = all[service].orEmpty()
        if (realSites.isEmpty()) return fallbackSitesForService(service)
        if (isTestSeeded || service != MirrorService.ZLIBRARY) return realSites
        return mergeVerifiedFallbackSites(service, realSites)
    }

    private fun mergeVerifiedFallbackSites(service: MirrorService, realSites: List<SlumSite>): List<SlumSite> {
        val existingHosts = realSites.map { it.host.lowercase() }.toSet()
        val extras = fallbackSitesForService(service).filter { it.host.lowercase() !in existingHosts }
        return if (extras.isEmpty()) realSites else realSites + extras
    }

    private fun buildViewsFromLocalState(service: MirrorService): List<InstanceView> {
        val cachedSites = synchronized(catalogueLock) { cache[service].orEmpty() }
        val sites = cachedSites.ifEmpty { fallbackSitesForService(service) }
        return buildViews(service, sites)
    }

    private fun buildViews(service: MirrorService, sites: List<SlumSite>): List<InstanceView> {
        if (sites.isEmpty()) return emptyList()

        val ordered = if (sites.all { it.isFallback }) {
            sites
        } else {
            sortAuto(sites)
        }

        val finalOrder = if (isAutoMode()) {
            ordered
        } else {
            val pinnedHosts = readHostMap(isOrder = true)[service.wireName].orEmpty()
            val remainingByHost = LinkedHashMap<String, SlumSite>()
            for (site in ordered) {
                remainingByHost[site.host] = site
            }
            val result = mutableListOf<SlumSite>()
            for (pinnedHost in pinnedHosts) {
                val normalized = normalizeHost(pinnedHost) ?: continue
                val site = remainingByHost.remove(normalized)
                if (site != null) {
                    result.add(site)
                }
            }
            result.addAll(remainingByHost.values)
            result
        }

        val disabled = readHostMap(isOrder = false)[service.wireName]
            .orEmpty()
            .mapNotNull { normalizeHost(it) }
            .toSet()

        return finalOrder.map { site ->
            InstanceView(
                site = site,
                enabled = site.host !in disabled
            )
        }
    }

    private fun fallbackSitesForService(service: MirrorService): List<SlumSite> {
        val urls = when (service) {
            MirrorService.LIBGEN -> LIBGEN_FALLBACK
            MirrorService.ZLIBRARY -> ZLIBRARY_EAPI_FALLBACK
            MirrorService.WELIB -> WELIB_FALLBACK
            MirrorService.ANNAS_ARCHIVE -> ANNAS_ARCHIVE_FALLBACK
        }
        return urls.mapNotNull { rawUrl ->
            val normalizedUrl = normalizeSlumUrl(rawUrl) ?: return@mapNotNull null
            val host = extractHost(normalizedUrl) ?: return@mapNotNull null
            SlumSite(
                service = service,
                url = normalizedUrl,
                host = host,
                status = SlumStatus.UNKNOWN,
                protection = Protection.UNKNOWN,
                httpStatus = null,
                latencyMs = null,
                isFallback = true
            )
        }
    }

    private fun isFreshLocked(nowMs: Long): Boolean {
        val fetched = fetchedAtMs ?: return false
        return nowMs - fetched < CACHE_TTL_MS
    }

    private fun isHostInCooldown(host: String, nowMs: Long): Boolean {
        val normalized = normalizeHost(host) ?: return false
        val health = healthByMirror[normalized] ?: return false
        if (health.cooldownUntilMs <= 0L) return false
        if (nowMs >= health.cooldownUntilMs) {
            healthByMirror.remove(normalized, health)
            return false
        }
        return true
    }

    private fun parseStatus(card: Element): SlumStatus {
        val badgeClass = card.selectFirst(".status-badge")?.attr("class").orEmpty()
        val match = STATUS_WORD_REGEX.find(badgeClass)?.groupValues?.getOrNull(1)
        val fromBadge = statusFromWord(match)
        if (fromBadge != null) return fromBadge

        val timelineReadings = card.select("[data-status]").map { it.attr("data-status") }
        for (raw in timelineReadings.asReversed()) {
            val parsed = statusFromWord(raw)
            if (parsed != null) return parsed
        }
        return SlumStatus.UNKNOWN
    }

    private fun statusFromWord(word: String?): SlumStatus? {
        return when (word?.trim()?.lowercase()) {
            "up" -> SlumStatus.UP
            "protected" -> SlumStatus.PROTECTED
            "degraded" -> SlumStatus.DEGRADED
            "down" -> SlumStatus.DOWN
            "unknown" -> SlumStatus.UNKNOWN
            else -> null
        }
    }

    private fun parseProtection(card: Element, status: SlumStatus): Protection {
        val vendor = findVendorName(card)
        if (vendor != null) {
            val lower = vendor.lowercase()
            return when {
                lower.contains("diamwall") -> Protection.DIAMWALL
                lower.contains("ddos") -> Protection.DDOS_GUARD
                lower.contains("cloudflare") -> Protection.CLOUDFLARE
                else -> Protection.UNKNOWN
            }
        }
        return if (status == SlumStatus.UP) Protection.NONE else Protection.UNKNOWN
    }

    private fun findVendorName(card: Element): String? {
        for (strong in card.select("strong")) {
            if (strong.text().trim().lowercase().contains("protected site")) {
                val siblingText = strong.nextElementSibling()?.text()?.trim().orEmpty()
                if (siblingText.isNotEmpty()) return siblingText
            }
        }
        return null
    }

    private fun parseIntAfterLabel(card: Element, label: String): Int? {
        for (div in card.select("div")) {
            val text = div.text()
            val index = text.indexOf(label)
            if (index == -1) continue
            val tail = text.substring(index + label.length)
            val match = DIGITS_REGEX.find(tail)
            if (match != null) {
                return match.value.toIntOrNull()
            }
        }
        return null
    }

    private fun readHostMap(isOrder: Boolean): Map<String, List<String>> {
        val prefs = prefsManager
        if (prefs == null) {
            val source = if (isOrder) inMemoryManualOrder else inMemoryDisabledHosts
            return source.mapValues { it.value.toList() }
        }
        val raw = if (isOrder) {
            prefs.getMirrorManualOrderJson()
        } else {
            prefs.getMirrorDisabledHostsJson()
        }
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, List<String>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val arr = root.optJSONArray(key) ?: continue
                val items = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim()
                    if (value.isNotEmpty()) {
                        items.add(value)
                    }
                }
                result[key] = items
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun writeHostMap(isOrder: Boolean, map: Map<String, List<String>>) {
        val inMemTarget = if (isOrder) inMemoryManualOrder else inMemoryDisabledHosts
        inMemTarget.clear()
        inMemTarget.putAll(map)

        val prefs = prefsManager ?: return
        val root = JSONObject()
        for ((key, list) in map) {
            val arr = JSONArray()
            for (item in list) {
                arr.put(item)
            }
            root.put(key, arr)
        }
        val serialized = root.toString()
        if (isOrder) {
            prefs.setMirrorManualOrderJson(serialized)
        } else {
            prefs.setMirrorDisabledHostsJson(serialized)
        }
    }

    private fun persistToPreferences(all: Map<MirrorService, List<SlumSite>>) {
        val prefs = prefsManager ?: return
        runCatching {
            val root = JSONObject()
            for ((service, sites) in all) {
                val array = JSONArray()
                for (site in sites) {
                    if (site.isFallback) continue
                    val obj = JSONObject()
                        .put("url", site.url)
                        .put("host", site.host)
                        .put("status", site.status.name)
                        .put("protection", site.protection.name)
                    if (site.httpStatus != null) obj.put("httpStatus", site.httpStatus)
                    if (site.latencyMs != null) obj.put("latencyMs", site.latencyMs)
                    array.put(obj)
                }
                root.put(service.wireName, array)
            }
            prefs.setSlumCatalogueCacheJson(root.toString())
        }
    }

    private fun restoreFromPreferences(prefs: HipatiaPreferencesManager) {
        val raw = prefs.getSlumCatalogueCacheJson()
        if (raw.isBlank()) return
        runCatching {
            val root = JSONObject(raw)
            val restored = LinkedHashMap<MirrorService, List<SlumSite>>()
            for (service in MirrorService.entries) {
                val arr = root.optJSONArray(service.wireName) ?: continue
                val list = mutableListOf<SlumSite>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawUrl = obj.optString("url", "").trim()
                    if (rawUrl.isEmpty()) continue
                    val url = normalizeSlumUrl(rawUrl) ?: continue
                    val host = obj.optString("host", "").trim().lowercase()
                        .ifEmpty { extractHost(url) ?: continue }
                    val status = SlumStatus.entries.firstOrNull {
                        it.name.equals(obj.optString("status"), ignoreCase = true)
                    } ?: SlumStatus.UNKNOWN
                    val protection = Protection.entries.firstOrNull {
                        it.name.equals(obj.optString("protection"), ignoreCase = true)
                    } ?: Protection.UNKNOWN
                    val httpStatus = if (obj.has("httpStatus") && !obj.isNull("httpStatus")) {
                        obj.optInt("httpStatus")
                    } else {
                        null
                    }
                    val latencyMs = if (obj.has("latencyMs") && !obj.isNull("latencyMs")) {
                        obj.optInt("latencyMs")
                    } else {
                        null
                    }
                    list.add(
                        SlumSite(
                            service = service,
                            url = url,
                            host = host,
                            status = status,
                            protection = protection,
                            httpStatus = httpStatus,
                            latencyMs = latencyMs,
                            isFallback = false
                        )
                    )
                }
                restored[service] = list
            }
            if (restored.values.any { it.isNotEmpty() }) {
                synchronized(catalogueLock) {
                    if (cache.isEmpty()) {
                        cache = restored
                        // Dejar fetchedAtMs en null para que la primera consulta intente refrescar en vivo.
                    }
                }
            }
        }
    }

    private fun normalizeSlumUrl(href: String): String? {
        var url = href.trim()
        if (url.isEmpty()) return null
        url = when {
            url.startsWith("https://", ignoreCase = true) -> "https://${url.substring(8)}"
            url.startsWith("http://", ignoreCase = true) -> "https://${url.substring(7)}"
            url.contains("://") -> return null
            else -> "https://$url"
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length - 1)
        }
        return url.takeIf { it.toHttpUrlOrNull()?.scheme == "https" }
    }

    private fun normalizeHost(raw: String): String? {
        return extractHost(raw)
    }

    private fun extractHost(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val asUrl = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val parsed = asUrl.toHttpUrlOrNull()?.host?.lowercase()
        if (!parsed.isNullOrBlank()) return parsed
        return trimmed
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore(':')
            .trim()
            .lowercase()
            .ifBlank { null }
    }
}
