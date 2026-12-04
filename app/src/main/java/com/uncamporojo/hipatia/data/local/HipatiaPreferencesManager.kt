package com.uncamporojo.hipatia.data.local

import android.content.Context
import androidx.core.content.edit
import com.uncamporojo.hipatia.data.catalog.ZLibrarySession
import com.uncamporojo.hipatia.data.network.HipatiaKeystoreCrypto
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.theme.ThemeMode

/**
 * Preferencias locales persistidas en `SharedPreferences` para conservar tema,
 * formato de progresión de lectura, formato preferido de exportación, avisos,
 * tokens de sesión de Z-Library cifrados con Android Keystore (sin almacenar nunca la contraseña),
 * configuración de espejos de `open-slum.org` y lector externo.
 */
data class HipatiaAppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val progressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    val preferredExportFormat: String = "EPUB",
    val notifyNewPolls: Boolean = true,
    val notifyClubSessions: Boolean = true,
    val notifyThoughtReplies: Boolean = true,
    val zLibUserId: String = "",
    val zLibUserKey: String = "",
    val zLibEmail: String = "",
    val zLibDownloadsInfo: String = "",
    val mirrorAutoMode: Boolean = true,
    val readerPreferenceEpub: String = HipatiaPreferencesManager.READER_PREF_INTERNAL,
    val readerPreferencePdf: String = HipatiaPreferencesManager.READER_PREF_INTERNAL,
    val backgroundVerification: Boolean = true,
    val readerPaperTheme: String = "AUTO",
    val readerFontFamily: String = "ORIGINAL",
    val readerFontScale: Float = 1.0f,
    val readerLineHeight: Float = 1.4f,
    val readerPageMargins: Float = 1.0f,
    val readerPublisherStyles: Boolean = true,
    val readerScrollMode: Boolean = false,
    val readerTextAlign: String = "JUSTIFY",
    val readerBlueLightFilter: Boolean = true
)

/**
 * Gestor de preferencias locales de Hipatia sobre `SharedPreferences`.
 */
class HipatiaPreferencesManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadPreferences(): HipatiaAppPreferences {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull {
            it.name.equals(rawTheme, ignoreCase = true)
        } ?: ThemeMode.SYSTEM

        val rawProgress = prefs.getString(
            KEY_PROGRESS_DISPLAY_MODE,
            ProgressDisplayMode.PERCENTAGE.name
        )
        val progressDisplayMode = ProgressDisplayMode.fromWireName(rawProgress)

        val rawFormat = prefs.getString(KEY_PREFERRED_EXPORT_FORMAT, "EPUB")
            ?.trim()
            ?.uppercase()
            ?.takeIf { it == "EPUB" || it == "PDF" }
            ?: "EPUB"

        val (zLibUserId, zLibUserKey) = readAndMigrateZLibCredentials()

        return HipatiaAppPreferences(
            themeMode = themeMode,
            progressDisplayMode = progressDisplayMode,
            preferredExportFormat = rawFormat,
            notifyNewPolls = prefs.getBoolean(KEY_NOTIFY_POLLS, true),
            notifyClubSessions = prefs.getBoolean(KEY_NOTIFY_SESSIONS, true),
            notifyThoughtReplies = prefs.getBoolean(KEY_NOTIFY_THOUGHTS, true),
            zLibUserId = zLibUserId,
            zLibUserKey = zLibUserKey,
            zLibEmail = prefs.getString(KEY_ZLIB_EMAIL, "").orEmpty().trim(),
            zLibDownloadsInfo = prefs.getString(KEY_ZLIB_DOWNLOADS_INFO, "").orEmpty().trim(),
            mirrorAutoMode = isMirrorAutoMode(),
            readerPreferenceEpub = getReaderPreferenceEpub(),
            readerPreferencePdf = getReaderPreferencePdf(),
            backgroundVerification = isBackgroundVerificationEnabled(),
            readerPaperTheme = getReaderPaperTheme(),
            readerFontFamily = getReaderFontFamily(),
            readerFontScale = getReaderFontScale(),
            readerLineHeight = getReaderLineHeight(),
            readerPageMargins = getReaderPageMargins(),
            readerPublisherStyles = getReaderPublisherStyles(),
            readerScrollMode = getReaderScrollMode(),
            readerTextAlign = getReaderTextAlign(),
            readerBlueLightFilter = isReaderBlueLightFilterEnabled()
        )
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }

    fun saveProgressDisplayMode(mode: ProgressDisplayMode) {
        prefs.edit { putString(KEY_PROGRESS_DISPLAY_MODE, mode.name) }
    }

    fun savePreferredExportFormat(format: String) {
        val clean = if (format.trim().equals("PDF", ignoreCase = true)) "PDF" else "EPUB"
        prefs.edit { putString(KEY_PREFERRED_EXPORT_FORMAT, clean) }
    }

    fun saveNotificationSettings(
        notifyNewPolls: Boolean,
        notifyClubSessions: Boolean,
        notifyThoughtReplies: Boolean
    ) {
        prefs.edit {
            putBoolean(KEY_NOTIFY_POLLS, notifyNewPolls)
            putBoolean(KEY_NOTIFY_SESSIONS, notifyClubSessions)
            putBoolean(KEY_NOTIFY_THOUGHTS, notifyThoughtReplies)
        }
    }

    /**
     * Guarda cifrados con Android Keystore los tokens de sesión de Z-Library devueltos por
     * `/eapi/user/login` o `/eapi/user/profile`. Nunca almacena la contraseña del usuario.
     */
    fun saveZLibrarySession(
        userId: String,
        userKey: String,
        email: String,
        downloadsInfo: String = ""
    ) {
        val cleanId = userId.trim()
        val cleanKey = userKey.trim()
        prefs.edit(commit = true) {
            putString(KEY_ZLIB_USER_ID, HipatiaKeystoreCrypto.encrypt(cleanId))
            putString(KEY_ZLIB_USER_KEY, HipatiaKeystoreCrypto.encrypt(cleanKey))
            putString(KEY_ZLIB_EMAIL, email.trim())
            putString(KEY_ZLIB_DOWNLOADS_INFO, downloadsInfo.trim())
        }
    }

    /**
     * Elimina la sesión persistida de Z-Library.
     */
    fun clearZLibrarySession() {
        prefs.edit(commit = true) {
            remove(KEY_ZLIB_USER_ID)
            remove(KEY_ZLIB_USER_KEY)
            remove(KEY_ZLIB_EMAIL)
            remove(KEY_ZLIB_DOWNLOADS_INFO)
        }
    }

    /**
     * Recupera la sesión de Z-Library si existen `userId` y `userKey` válidos, o `null` en caso contrario.
     */
    fun loadZLibrarySession(): ZLibrarySession? {
        val (userId, userKey) = readAndMigrateZLibCredentials()
        if (userId.isEmpty() || userKey.isEmpty()) return null

        val email = prefs.getString(KEY_ZLIB_EMAIL, "").orEmpty().trim()
        val downloadsInfo = prefs.getString(KEY_ZLIB_DOWNLOADS_INFO, "").orEmpty().trim()
        val (downloadsToday, downloadsLimit) = parseDownloadsInfo(downloadsInfo)

        return ZLibrarySession(
            userId = userId,
            userKey = userKey,
            email = email,
            downloadsToday = downloadsToday,
            downloadsLimit = downloadsLimit
        )
    }

    private fun readAndMigrateZLibCredentials(): Pair<String, String> {
        val rawId = prefs.getString(KEY_ZLIB_USER_ID, "").orEmpty().trim()
        val rawKey = prefs.getString(KEY_ZLIB_USER_KEY, "").orEmpty().trim()
        if (rawId.isEmpty() && rawKey.isEmpty()) return "" to ""

        val decryptedId = HipatiaKeystoreCrypto.decrypt(rawId).orEmpty().trim()
        val decryptedKey = HipatiaKeystoreCrypto.decrypt(rawKey).orEmpty().trim()

        val needsMigration = (rawId.isNotEmpty() && !HipatiaKeystoreCrypto.isEncrypted(rawId)) ||
            (rawKey.isNotEmpty() && !HipatiaKeystoreCrypto.isEncrypted(rawKey))
        if (needsMigration && (decryptedId.isNotEmpty() || decryptedKey.isNotEmpty())) {
            prefs.edit(commit = true) {
                putString(KEY_ZLIB_USER_ID, HipatiaKeystoreCrypto.encrypt(decryptedId))
                putString(KEY_ZLIB_USER_KEY, HipatiaKeystoreCrypto.encrypt(decryptedKey))
            }
        }
        return decryptedId to decryptedKey
    }

    /**
     * Indica si la selección de espejos está en modo automático (`true`) o manual (`false`).
     */
    fun isMirrorAutoMode(): Boolean = prefs.getBoolean(KEY_MIRROR_AUTO_MODE, true)

    /**
     * Guarda de forma atómica el modo automático/manual de espejos.
     */
    fun setMirrorAutoMode(autoMode: Boolean) {
        prefs.edit { putBoolean(KEY_MIRROR_AUTO_MODE, autoMode) }
    }

    /**
     * Devuelve el JSON con la ordenación manual de hosts por servicio de catálogo.
     */
    fun getMirrorManualOrderJson(): String =
        prefs.getString(KEY_MIRROR_MANUAL_ORDER_JSON, "").orEmpty()

    /**
     * Guarda de forma atómica el JSON de ordenación manual de espejos.
     */
    fun setMirrorManualOrderJson(json: String) {
        prefs.edit { putString(KEY_MIRROR_MANUAL_ORDER_JSON, json) }
    }

    /**
     * Devuelve el JSON con los hosts desactivados por el usuario por servicio de catálogo.
     */
    fun getMirrorDisabledHostsJson(): String =
        prefs.getString(KEY_MIRROR_DISABLED_HOSTS_JSON, "").orEmpty()

    /**
     * Guarda de forma atómica el JSON de hosts desactivados.
     */
    fun setMirrorDisabledHostsJson(json: String) {
        prefs.edit { putString(KEY_MIRROR_DISABLED_HOSTS_JSON, json) }
    }

    /**
     * Devuelve el último catálogo serializado de `open-slum.org`, o cadena vacía si no existe caché.
     */
    fun getSlumCatalogueCacheJson(): String =
        prefs.getString(KEY_SLUM_CATALOGUE_CACHE_JSON, "").orEmpty()

    /**
     * Guarda de forma atómica el JSON en caché del catálogo de `open-slum.org`.
     */
    fun setSlumCatalogueCacheJson(json: String) {
        prefs.edit { putString(KEY_SLUM_CATALOGUE_CACHE_JSON, json) }
    }

    /**
     * Devuelve la lista CSV de identificadores de proveedores de búsqueda habilitados.
     */
    fun getEnabledSearchProvidersCsv(): String {
        val stored = prefs.getString(
            KEY_ENABLED_SEARCH_PROVIDERS_CSV,
            DEFAULT_ENABLED_SEARCH_PROVIDERS_CSV
        ).orEmpty().trim()
        return stored.ifEmpty { DEFAULT_ENABLED_SEARCH_PROVIDERS_CSV }
    }

    /**
     * Devuelve la preferencia de lector para EPUB (`"internal"`, `"ask"` o `packageName`).
     */
    fun getReaderPreferenceEpub(): String {
        val raw = prefs.getString(KEY_READER_PREF_EPUB, READER_PREF_INTERNAL).orEmpty().trim()
        return raw.ifEmpty { READER_PREF_INTERNAL }
    }

    /**
     * Guarda de forma atómica la preferencia de lector para archivos EPUB.
     */
    fun setReaderPreferenceEpub(preference: String) {
        val clean = preference.trim().ifEmpty { READER_PREF_INTERNAL }
        prefs.edit { putString(KEY_READER_PREF_EPUB, clean) }
    }

    /**
     * Devuelve la preferencia de lector para PDF (`"internal"`, `"ask"` o `packageName`).
     */
    fun getReaderPreferencePdf(): String {
        val raw = prefs.getString(KEY_READER_PREF_PDF, READER_PREF_INTERNAL).orEmpty().trim()
        return raw.ifEmpty { READER_PREF_INTERNAL }
    }

    /**
     * Guarda de forma atómica la preferencia de lector para archivos PDF.
     */
    fun setReaderPreferencePdf(preference: String) {
        val clean = preference.trim().ifEmpty { READER_PREF_INTERNAL }
        prefs.edit { putString(KEY_READER_PREF_PDF, clean) }
    }

    /**
     * Devuelve la preferencia de lector adecuada según el formato o tipo MIME indicado (`PDF` vs `EPUB`).
     */
    fun getReaderPreferenceForFormat(formatOrMime: String): String {
        return if (formatOrMime.contains("pdf", ignoreCase = true)) {
            getReaderPreferencePdf()
        } else {
            getReaderPreferenceEpub()
        }
    }

    /**
     * Indica si la persona usuaria ya ha visto el tutorial inicial del lector.
     */
    fun hasSeenReaderTutorial(): Boolean =
        prefs.getBoolean(KEY_HAS_SEEN_READER_TUTORIAL, false)

    /**
     * Guarda de forma atómica si el tutorial inicial del lector ya ha sido mostrado.
     */
    fun setHasSeenReaderTutorial(seen: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_SEEN_READER_TUTORIAL, seen) }
    }

    /**
     * Indica si la verificación anti-bot automática en segundo plano está activada.
     */
    fun isBackgroundVerificationEnabled(): Boolean =
        prefs.getBoolean(KEY_BACKGROUND_VERIFICATION, true)

    /**
     * Guarda de forma atómica si la verificación anti-bot en segundo plano está activada.
     */
    fun setBackgroundVerificationEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BACKGROUND_VERIFICATION, enabled) }
    }

    fun getReaderPaperTheme(): String {
        val raw = prefs.getString(KEY_READER_PAPER_THEME, "AUTO").orEmpty().trim()
        return raw.ifEmpty { "AUTO" }
    }

    fun setReaderPaperTheme(theme: String) {
        val clean = theme.trim().ifEmpty { "AUTO" }
        prefs.edit { putString(KEY_READER_PAPER_THEME, clean) }
    }

    fun getReaderFontFamily(): String {
        val raw = prefs.getString(KEY_READER_FONT_FAMILY, "ORIGINAL").orEmpty().trim()
        return raw.ifEmpty { "ORIGINAL" }
    }

    fun setReaderFontFamily(fontFamily: String) {
        val clean = fontFamily.trim().ifEmpty { "ORIGINAL" }
        prefs.edit { putString(KEY_READER_FONT_FAMILY, clean) }
    }

    fun getReaderFontScale(): Float {
        val value = prefs.getFloat(KEY_READER_FONT_SCALE, 1.0f)
        return if (value > 0f) value.coerceIn(0.5f, 3.0f) else 1.0f
    }

    fun setReaderFontScale(scale: Float) {
        prefs.edit { putFloat(KEY_READER_FONT_SCALE, scale.coerceIn(0.5f, 3.0f)) }
    }

    fun getReaderLineHeight(): Float {
        val value = prefs.getFloat(KEY_READER_LINE_HEIGHT, 1.4f)
        return if (value > 0f) value.coerceIn(1.0f, 3.0f) else 1.4f
    }

    fun setReaderLineHeight(lineHeight: Float) {
        prefs.edit { putFloat(KEY_READER_LINE_HEIGHT, lineHeight.coerceIn(1.0f, 3.0f)) }
    }

    fun getReaderPageMargins(): Float {
        val value = prefs.getFloat(KEY_READER_PAGE_MARGINS, 1.0f)
        return if (value > 0f) value.coerceIn(0.25f, 3.0f) else 1.0f
    }

    fun setReaderPageMargins(margins: Float) {
        prefs.edit { putFloat(KEY_READER_PAGE_MARGINS, margins.coerceIn(0.25f, 3.0f)) }
    }

    fun getReaderPublisherStyles(): Boolean =
        prefs.getBoolean(KEY_READER_PUBLISHER_STYLES, true)

    fun setReaderPublisherStyles(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_READER_PUBLISHER_STYLES, enabled) }
    }

    fun getReaderScrollMode(): Boolean =
        prefs.getBoolean(KEY_READER_SCROLL_MODE, false)

    fun setReaderScrollMode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_READER_SCROLL_MODE, enabled) }
    }

    fun getReaderTextAlign(): String {
        val raw = prefs.getString(KEY_READER_TEXT_ALIGN, "JUSTIFY").orEmpty().trim()
        return raw.ifEmpty { "JUSTIFY" }
    }

    fun setReaderTextAlign(textAlign: String) {
        val clean = textAlign.trim().ifEmpty { "JUSTIFY" }
        prefs.edit { putString(KEY_READER_TEXT_ALIGN, clean) }
    }

    fun isReaderBlueLightFilterEnabled(): Boolean =
        prefs.getBoolean(KEY_READER_BLUE_LIGHT_FILTER, true)

    fun setReaderBlueLightFilterEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_READER_BLUE_LIGHT_FILTER, enabled) }
    }

    fun getSkippedUpdateTag(): String? {
        val raw = prefs.getString(KEY_SKIPPED_UPDATE_TAG, null)?.trim()
        return raw?.takeIf { it.isNotEmpty() }
    }

    fun saveSkippedUpdateTag(tag: String?) {
        val clean = tag?.trim().orEmpty()
        prefs.edit {
            if (clean.isEmpty()) remove(KEY_SKIPPED_UPDATE_TAG)
            else putString(KEY_SKIPPED_UPDATE_TAG, clean)
        }
    }

    private fun parseDownloadsInfo(raw: String): Pair<Int, Int> {
        if (raw.isBlank()) return 0 to 0
        val match = DOWNLOADS_INFO_REGEX.find(raw) ?: return 0 to 0
        val today = match.groupValues.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val limit = match.groupValues.getOrNull(2)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return today to limit
    }

    companion object {
        const val READER_PREF_INTERNAL: String = "internal"
        const val READER_PREF_ASK: String = "ask"
        const val DEFAULT_ENABLED_SEARCH_PROVIDERS_CSV: String =
            "AUTO,ZLIBRARY,LIBGEN,ANNAS_ARCHIVE,WELIB"

        private const val PREFS_NAME = "hipatia_app_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PROGRESS_DISPLAY_MODE = "progress_display_mode"
        private const val KEY_PREFERRED_EXPORT_FORMAT = "preferred_export_format"
        private const val KEY_NOTIFY_POLLS = "notify_new_polls"
        private const val KEY_NOTIFY_SESSIONS = "notify_club_sessions"
        private const val KEY_NOTIFY_THOUGHTS = "notify_thought_replies"
        private const val KEY_ZLIB_USER_ID = "zlib_user_id"
        private const val KEY_ZLIB_USER_KEY = "zlib_user_key"
        private const val KEY_ZLIB_EMAIL = "zlib_email"
        private const val KEY_ZLIB_DOWNLOADS_INFO = "zlib_downloads_info"
        private const val KEY_MIRROR_AUTO_MODE = "mirror_auto_mode"
        private const val KEY_MIRROR_MANUAL_ORDER_JSON = "mirror_manual_order_json"
        private const val KEY_MIRROR_DISABLED_HOSTS_JSON = "mirror_disabled_hosts_json"
        private const val KEY_SLUM_CATALOGUE_CACHE_JSON = "slum_catalogue_cache_json"
        private const val KEY_ENABLED_SEARCH_PROVIDERS_CSV = "enabled_search_providers_csv"
        private const val KEY_READER_PREF_EPUB = "reader_preference_epub"
        private const val KEY_READER_PREF_PDF = "reader_preference_pdf"
        private const val KEY_HAS_SEEN_READER_TUTORIAL = "has_seen_reader_tutorial"
        private const val KEY_BACKGROUND_VERIFICATION = "background_verification"
        private const val KEY_READER_PAPER_THEME = "reader_paper_theme"
        private const val KEY_READER_FONT_FAMILY = "reader_font_family"
        private const val KEY_READER_FONT_SCALE = "reader_font_scale"
        private const val KEY_READER_LINE_HEIGHT = "reader_line_height"
        private const val KEY_READER_PAGE_MARGINS = "reader_page_margins"
        private const val KEY_READER_PUBLISHER_STYLES = "reader_publisher_styles"
        private const val KEY_READER_SCROLL_MODE = "reader_scroll_mode"
        private const val KEY_READER_TEXT_ALIGN = "reader_text_align"
        private const val KEY_READER_BLUE_LIGHT_FILTER = "reader_blue_light_filter"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"

        private val DOWNLOADS_INFO_REGEX = Regex("""(\d+)\s*/\s*(\d+)""")
    }
}
