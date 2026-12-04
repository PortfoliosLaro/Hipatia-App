package com.uncamporojo.hipatia.data.reader

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Resultado de intentar activar el filtro de luz azul al entrar en el lector.
 */
sealed interface BlueLightFilterActivationResult {
    /** Se activó el filtro nativo del sistema (`night_display_activated`). */
    data class SystemNightDisplay(val previousState: Int) : BlueLightFilterActivationResult

    /** Se debe usar el filtro cálido integrado dentro de la pantalla del lector. */
    data object InAppOverlay : BlueLightFilterActivationResult
}

/**
 * Gestiona la activación y restauración segura del filtro de luz azul para el lector.
 *
 * No solicita ni declara permisos privilegiados (`WRITE_SECURE_SETTINGS`) para no afectar
 * a la seguridad ni a la distribución de la app: solo usa el ajuste del sistema si el
 * dispositivo ya concedió ese permiso explícitamente (p. ej. vía ADB o ROM privilegiada)
 * y en cualquier otro caso aplica el filtro cálido integrado en el lector.
 */
object ReaderBlueLightFilterController {

    private const val NIGHT_DISPLAY_ACTIVATED = "night_display_activated"

    /**
     * Intenta activar el filtro de luz azul del sistema si la app tiene permiso;
     * de lo contrario devuelve [BlueLightFilterActivationResult.InAppOverlay].
     */
    fun activateForReader(context: Context): BlueLightFilterActivationResult {
        if (!hasWriteSecureSettingsPermission(context)) {
            return BlueLightFilterActivationResult.InAppOverlay
        }
        val resolver = context.applicationContext.contentResolver
        val previous = runCatching {
            Settings.Secure.getInt(resolver, NIGHT_DISPLAY_ACTIVATED, 0)
        }.getOrNull() ?: return BlueLightFilterActivationResult.InAppOverlay

        if (previous == 1) {
            return BlueLightFilterActivationResult.SystemNightDisplay(previousState = 1)
        }

        val updated = runCatching {
            Settings.Secure.putInt(resolver, NIGHT_DISPLAY_ACTIVATED, 1)
        }.getOrDefault(false)

        return if (updated) {
            BlueLightFilterActivationResult.SystemNightDisplay(previousState = previous)
        } else {
            BlueLightFilterActivationResult.InAppOverlay
        }
    }

    /**
     * Restaura el estado previo del filtro del sistema si Hipatia lo modificó al abrir el lector.
     */
    fun restoreSystemState(context: Context, result: BlueLightFilterActivationResult?) {
        val systemResult = result as? BlueLightFilterActivationResult.SystemNightDisplay ?: return
        if (systemResult.previousState == 1) return
        if (!hasWriteSecureSettingsPermission(context)) return

        runCatching {
            Settings.Secure.putInt(
                context.applicationContext.contentResolver,
                NIGHT_DISPLAY_ACTIVATED,
                systemResult.previousState
            )
        }
    }

    private fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
