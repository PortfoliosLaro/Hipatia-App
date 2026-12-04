package com.uncamporojo.hipatia.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.uncamporojo.hipatia.data.catalog.InstanceView
import com.uncamporojo.hipatia.data.catalog.MirrorService
import com.uncamporojo.hipatia.data.catalog.Protection
import com.uncamporojo.hipatia.data.catalog.SlumStatus
import com.uncamporojo.hipatia.data.local.ExternalReaderApp
import com.uncamporojo.hipatia.data.local.ExternalReaderHelper
import com.uncamporojo.hipatia.data.local.HipatiaPreferencesManager
import com.uncamporojo.hipatia.data.notifications.HipatiaNotificationManager
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.screens.auth.GoogleSignInHelper
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import kotlinx.coroutines.launch

private val MIRROR_SERVICE_ORDER = listOf(
    MirrorService.LIBGEN,
    MirrorService.ZLIBRARY,
    MirrorService.WELIB,
    MirrorService.ANNAS_ARCHIVE
)

/**
 * Pantalla de ajustes de Hipatia: cuenta Z-Library eAPI, espejos de `open-slum.org`,
 * lector predeterminado EPUB/PDF, tema, progresión de lectura, exportación y avisos.
 */
@Composable
fun SettingsScreen(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    currentProgressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    onProgressDisplayModeChange: (ProgressDisplayMode) -> Unit = {},
    preferredExportFormat: String = "EPUB",
    onPreferredExportFormatChange: (String) -> Unit = {},
    notifyNewPolls: Boolean = true,
    onNotifyNewPollsChange: (Boolean) -> Unit = {},
    notifyClubSessions: Boolean = true,
    onNotifyClubSessionsChange: (Boolean) -> Unit = {},
    notifyThoughtReplies: Boolean = true,
    onNotifyThoughtRepliesChange: (Boolean) -> Unit = {},
    zLibEmail: String? = null,
    zLibConnected: Boolean = false,
    zLibDownloadsInfo: String? = null,
    zLibErrorMessage: String? = null,
    isZLibAuthenticating: Boolean = false,
    onConnectZLibrary: (email: String, password: String) -> Unit = { _, _ -> },
    onConnectZLibraryBrowser: () -> Unit = {},
    onDisconnectZLibrary: () -> Unit = {},
    mirrorAutoMode: Boolean = true,
    mirrorsByService: Map<MirrorService, List<InstanceView>> = emptyMap(),
    isRefreshingMirrors: Boolean = false,
    onRefreshMirrors: () -> Unit = {},
    onMirrorAutoModeChange: (Boolean) -> Unit = {},
    onToggleMirrorEnabled: (MirrorService, String, Boolean) -> Unit = { _, _, _ -> },
    onMoveMirror: (MirrorService, String, Int) -> Unit = { _, _, _ -> },
    readerPreferenceEpub: String = HipatiaPreferencesManager.READER_PREF_INTERNAL,
    onReaderPreferenceEpubChange: (String) -> Unit = {},
    readerPreferencePdf: String = HipatiaPreferencesManager.READER_PREF_INTERNAL,
    onReaderPreferencePdfChange: (String) -> Unit = {},
    readerBlueLightFilter: Boolean = true,
    onReaderBlueLightFilterChange: (Boolean) -> Unit = {},
    backgroundVerification: Boolean = true,
    onBackgroundVerificationChange: (Boolean) -> Unit = {},
    authProvider: String = "PASSWORD",
    userEmail: String = "",
    hasActiveClub: Boolean = false,
    isAccountBusy: Boolean = false,
    onOpenClubManagementClick: () -> Unit = {},
    onOpenMistbookSyncClick: () -> Unit = {},
    onChangePassword: (currentPassword: String, newPassword: String) -> Unit = { _, _ -> },
    onDeleteAccountWithPassword: (currentPassword: String) -> Unit = {},
    onDeleteAccountWithGoogleIdToken: (idToken: String) -> Unit = {},
    onAccountError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isMirrorsDialogOpen by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ZLibraryAccountCard(
                    email = zLibEmail,
                    isConnected = zLibConnected,
                    downloadsInfo = zLibDownloadsInfo,
                    errorMessage = zLibErrorMessage,
                    isAuthenticating = isZLibAuthenticating,
                    onConnect = onConnectZLibrary,
                    onConnectBrowser = onConnectZLibraryBrowser,
                    onDisconnect = onDisconnectZLibrary
                )
            }

            item {
                MirrorsSummaryCard(
                    mirrorAutoMode = mirrorAutoMode,
                    mirrorsByService = mirrorsByService,
                    isRefreshingMirrors = isRefreshingMirrors,
                    onOpenMirrorsManager = { isMirrorsDialogOpen = true },
                    onRefreshMirrors = onRefreshMirrors
                )
            }

            item {
                BackgroundVerificationCard(
                    enabled = backgroundVerification,
                    onEnabledChange = onBackgroundVerificationChange
                )
            }

            item {
                DefaultReaderSelectionCard(
                    readerPreferenceEpub = readerPreferenceEpub,
                    onReaderPreferenceEpubChange = onReaderPreferenceEpubChange,
                    readerPreferencePdf = readerPreferencePdf,
                    onReaderPreferencePdfChange = onReaderPreferencePdfChange,
                    readerBlueLightFilter = readerBlueLightFilter,
                    onReaderBlueLightFilterChange = onReaderBlueLightFilterChange
                )
            }

            item {
                ThemeSelectionCard(
                    currentThemeMode = currentThemeMode,
                    onThemeModeChange = onThemeModeChange
                )
            }

            item {
                ProgressDisplayModeCard(
                    currentMode = currentProgressDisplayMode,
                    onModeChange = onProgressDisplayModeChange
                )
            }

            item {
                ExportFormatCard(
                    selectedFormat = preferredExportFormat,
                    onFormatSelect = onPreferredExportFormatChange
                )
            }

            item {
                NotificationsPreferencesCard(
                    notifyNewPolls = notifyNewPolls,
                    onNotifyNewPollsChange = onNotifyNewPollsChange,
                    notifyClubSessions = notifyClubSessions,
                    onNotifyClubSessionsChange = onNotifyClubSessionsChange,
                    notifyThoughtReplies = notifyThoughtReplies,
                    onNotifyThoughtRepliesChange = onNotifyThoughtRepliesChange
                )
            }

            item {
                MistbookIntegrationCard(
                    onOpenMistbookSyncClick = onOpenMistbookSyncClick
                )
            }

            item {
                AccountSecurityCard(
                    authProvider = authProvider,
                    userEmail = userEmail,
                    hasActiveClub = hasActiveClub,
                    isAccountBusy = isAccountBusy,
                    onOpenClubManagementClick = onOpenClubManagementClick,
                    onChangePassword = onChangePassword,
                    onDeleteAccountWithPassword = onDeleteAccountWithPassword,
                    onDeleteAccountWithGoogleIdToken = onDeleteAccountWithGoogleIdToken,
                    onAccountError = onAccountError
                )
            }
        }
    }

    if (isMirrorsDialogOpen) {
        MirrorsManagementDialog(
            mirrorAutoMode = mirrorAutoMode,
            mirrorsByService = mirrorsByService,
            isRefreshingMirrors = isRefreshingMirrors,
            onRefreshMirrors = onRefreshMirrors,
            onMirrorAutoModeChange = onMirrorAutoModeChange,
            onToggleMirrorEnabled = onToggleMirrorEnabled,
            onMoveMirror = onMoveMirror,
            onDismiss = { isMirrorsDialogOpen = false }
        )
    }
}

@Composable
private fun MistbookIntegrationCard(
    onOpenMistbookSyncClick: () -> Unit
) {
    HipatiaCard(
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Integraciones y portabilidad",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Importa o exporta tu biblioteca, listas y valoraciones en CSV o JSON compatible con Mistbook, Goodreads y The StoryGraph.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onOpenMistbookSyncClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Conectar e importar desde Mistbook")
            }
        }
    }
}

@Composable
private fun ZLibraryAccountCard(
    email: String?,
    isConnected: Boolean,
    downloadsInfo: String?,
    errorMessage: String?,
    isAuthenticating: Boolean,
    onConnect: (email: String, password: String) -> Unit,
    onConnectBrowser: () -> Unit,
    onDisconnect: () -> Unit
) {
    var emailInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            passwordInput = ""
        }
    }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Cuenta de Z-Library (eAPI / Web)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Opcional: puedes buscar en Z-Library sin cuenta, o vincular la tuya por credenciales o navegador para descargar directamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isConnected) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Conectada: ${email.orEmpty().ifBlank { "Cuenta activa detectada" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!downloadsInfo.isNullOrBlank()) {
                        Text(
                            text = downloadsInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Desconectar",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Email") },
                    singleLine = true,
                    enabled = !isAuthenticating,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Contraseña") },
                    singleLine = true,
                    enabled = !isAuthenticating,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val cleanEmail = emailInput.trim()
                        val cleanPassword = passwordInput
                        if (cleanEmail.isNotBlank() && cleanPassword.isNotBlank()) {
                            onConnect(cleanEmail, cleanPassword)
                        }
                    },
                    enabled = !isAuthenticating && emailInput.isNotBlank() && passwordInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isAuthenticating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Conectando…")
                    } else {
                        Text("Conectar con email y contraseña")
                    }
                }
                OutlinedButton(
                    onClick = onConnectBrowser,
                    enabled = !isAuthenticating,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Iniciar sesión en el navegador integrado")
                }
            }
        }
    }
}

@Composable
private fun MirrorsSummaryCard(
    mirrorAutoMode: Boolean,
    mirrorsByService: Map<MirrorService, List<InstanceView>>,
    isRefreshingMirrors: Boolean,
    onOpenMirrorsManager: () -> Unit,
    onRefreshMirrors: () -> Unit
) {
    val allViews = remember(mirrorsByService) {
        MIRROR_SERVICE_ORDER.flatMap { mirrorsByService[it].orEmpty() }
    }
    val activeCount = allViews.count { it.enabled && !it.isDown }
    val totalCount = allViews.size

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Espejos del catálogo (open-slum.org)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = if (totalCount > 0) {
                            "$activeCount de $totalCount espejos operativos · Modo ${if (mirrorAutoMode) "Automático" else "Manual"}"
                        } else {
                            "Estado dinámico de LibGen, Z-Library, WeLib y Anna's Archive"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshMirrors,
                    enabled = !isRefreshingMirrors,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isRefreshingMirrors) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Actualizando…")
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refrescar")
                    }
                }
                Button(
                    onClick = onOpenMirrorsManager,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Gestionar espejos")
                }
            }
        }
    }
}

@Composable
private fun MirrorsManagementDialog(
    mirrorAutoMode: Boolean,
    mirrorsByService: Map<MirrorService, List<InstanceView>>,
    isRefreshingMirrors: Boolean,
    onRefreshMirrors: () -> Unit,
    onMirrorAutoModeChange: (Boolean) -> Unit,
    onToggleMirrorEnabled: (MirrorService, String, Boolean) -> Unit,
    onMoveMirror: (MirrorService, String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Espejos del catálogo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                        Text(
                            text = "Estado en vivo desde open-slum.org",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshMirrors,
                        enabled = !isRefreshingMirrors
                    ) {
                        if (isRefreshingMirrors) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refrescar desde open-slum.org",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        HipatiaCard(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (mirrorAutoMode) {
                                        Icons.Outlined.AutoAwesome
                                    } else {
                                        Icons.Outlined.TouchApp
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ordenación automática",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                                    Text(
                                        text = if (mirrorAutoMode) {
                                            "Menor fricción anti-bot primero y menor latencia. Recomendado."
                                        } else {
                                            "Modo manual: usa las flechas para fijar tu orden de preferencia."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = mirrorAutoMode,
                                    onCheckedChange = onMirrorAutoModeChange
                                )
                            }
                        }
                    }

                    item(key = "mirrors_security_notice") {
                        HipatiaCard(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Seguridad y control de dominios",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Los dominios pueden rotar o expirar con el tiempo. Desactivar un espejo revoca de inmediato el envío de credenciales y la captura de cookies de sesión para ese host; además, la app exige HTTPS y bloquea redirecciones externas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    MIRROR_SERVICE_ORDER.forEach { service ->
                        val views = mirrorsByService[service].orEmpty()
                        item(key = "header_${service.wireName}") {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                Text(
                                    text = service.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                                Text(
                                    text = serviceSubtitle(service),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (views.isEmpty()) {
                            item(key = "empty_${service.wireName}") {
                                HipatiaCard(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Sin espejos cargados aún. Pulsa refrescar para consultar open-slum.org.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "list_${service.wireName}") {
                                HipatiaCard(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        views.forEachIndexed { index, view ->
                                            MirrorInstanceRow(
                                                service = service,
                                                view = view,
                                                index = index,
                                                total = views.size,
                                                autoMode = mirrorAutoMode,
                                                onMove = { delta ->
                                                    onMoveMirror(service, view.host, delta)
                                                },
                                                onToggleEnabled = { enabled ->
                                                    onToggleMirrorEnabled(service, view.host, enabled)
                                                }
                                            )
                                            if (index < views.lastIndex) {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Las direcciones y su estado provienen de open-slum.org. Los espejos marcados como DOWN nunca se contactan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MirrorInstanceRow(
    service: MirrorService,
    view: InstanceView,
    index: Int,
    total: Int,
    autoMode: Boolean,
    onMove: (Int) -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    val site = view.site
    val isDown = site.isDown
    val (statusIcon, statusColor, statusBg) = when (site.status) {
        SlumStatus.UP -> Triple(
            Icons.Outlined.CheckCircle,
            Color(0xFF2E7D32),
            Color(0xFF2E7D32).copy(alpha = 0.14f)
        )
        SlumStatus.PROTECTED -> Triple(
            Icons.Outlined.Shield,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        )
        SlumStatus.DEGRADED -> Triple(
            Icons.Outlined.ErrorOutline,
            Color(0xFFEF6C00),
            Color(0xFFEF6C00).copy(alpha = 0.14f)
        )
        SlumStatus.DOWN -> Triple(
            Icons.Outlined.Cancel,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
        )
        SlumStatus.UNKNOWN -> Triple(
            Icons.AutoMirrored.Outlined.HelpOutline,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDown) 0.55f else 1f)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = statusIcon,
            contentDescription = site.status.name,
            tint = statusColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = site.host,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDown) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = statusBg
                ) {
                    Text(
                        text = site.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            val details = buildList {
                if (site.protection != Protection.NONE) add(site.protection.label)
                site.latencyMs?.let { add("${it} ms") }
                if (isDown) add("caído · no se contacta")
            }.joinToString(" · ").ifBlank { service.displayName }
            Text(
                text = details,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!autoMode) {
            IconButton(
                onClick = { onMove(-1) },
                enabled = index > 0,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "Subir",
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { onMove(1) },
                enabled = index < total - 1,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Bajar",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))
        Switch(
            checked = view.enabled && !isDown,
            enabled = !isDown,
            onCheckedChange = onToggleEnabled
        )
    }
}

private fun serviceSubtitle(service: MirrorService): String {
    return when (service) {
        MirrorService.LIBGEN -> "Descargas directas rápidas sin reto cuando el espejo está activo"
        MirrorService.ZLIBRARY -> "Espejos web y eAPI de Z-Library"
        MirrorService.WELIB -> "Búsqueda con Cloudflare y páginas de descarga directa"
        MirrorService.ANNAS_ARCHIVE -> "Fichas MD5, detalles y descargas"
    }
}

@Composable
private fun DefaultReaderSelectionCard(
    readerPreferenceEpub: String,
    onReaderPreferenceEpubChange: (String) -> Unit,
    readerPreferencePdf: String,
    onReaderPreferencePdfChange: (String) -> Unit,
    readerBlueLightFilter: Boolean,
    onReaderBlueLightFilterChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val isInPreview = LocalInspectionMode.current

    val installedEpubReaders = remember(isInPreview) {
        if (isInPreview) emptyList()
        else runCatching {
            ExternalReaderHelper.getInstalledReaders(context, ExternalReaderHelper.MIME_EPUB)
        }.getOrDefault(emptyList())
    }
    val installedPdfReaders = remember(isInPreview) {
        if (isInPreview) emptyList()
        else runCatching {
            ExternalReaderHelper.getInstalledReaders(context, ExternalReaderHelper.MIME_PDF)
        }.getOrDefault(emptyList())
    }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Lector predeterminado",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Elige si abrir tus libros EPUB y PDF en el lector integrado de Hipatia o en una app externa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ReaderFormatDropdown(
                formatLabel = "EPUB",
                selectedPreference = readerPreferenceEpub,
                installedApps = installedEpubReaders,
                onPreferenceSelected = onReaderPreferenceEpubChange
            )

            ReaderFormatDropdown(
                formatLabel = "PDF",
                selectedPreference = readerPreferencePdf,
                installedApps = installedPdfReaders,
                onPreferenceSelected = onReaderPreferencePdfChange
            )

            HorizontalDivider()

            SettingToggleRow(
                title = "Filtro de luz azul al leer",
                subtitle = "Activa automáticamente un filtro cálido al abrir el lector integrado y lo desactiva al salir (usa el modo nocturno del sistema si está permitido, o un filtro integrado).",
                checked = readerBlueLightFilter,
                onCheckedChange = onReaderBlueLightFilterChange
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderFormatDropdown(
    formatLabel: String,
    selectedPreference: String,
    installedApps: List<ExternalReaderApp>,
    onPreferenceSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val choices = remember(installedApps) {
        buildList {
            add(
                ExternalReaderApp(
                    packageName = HipatiaPreferencesManager.READER_PREF_INTERNAL,
                    label = "Lector Hipatia (Integrado)"
                )
            )
            add(
                ExternalReaderApp(
                    packageName = HipatiaPreferencesManager.READER_PREF_ASK,
                    label = "Preguntar siempre"
                )
            )
            addAll(installedApps)
        }
    }

    val selectedLabel = choices.firstOrNull { it.packageName == selectedPreference }?.label
        ?: "App no disponible ($selectedPreference)"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text("Lector para $formatLabel") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            choices.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        expanded = false
                        onPreferenceSelected(option.packageName)
                    }
                )
            }
        }
    }
}

@Composable
private fun ThemeSelectionCard(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Identidad Visual y Tema",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Alterna entre los tonos cálidos de papiro antiguo y el modo nocturno de biblioteca.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onThemeModeChange(mode) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = currentThemeMode == mode,
                        onClick = { onThemeModeChange(mode) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressDisplayModeCard(
    currentMode: ProgressDisplayMode,
    onModeChange: (ProgressDisplayMode) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Formato de Progresión de Lectura",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Elige una única métrica para el lector y las fichas de libro para evitar solapamientos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            ProgressDisplayMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onModeChange(mode) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = currentMode == mode,
                        onClick = { onModeChange(mode) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportFormatCard(
    selectedFormat: String,
    onFormatSelect: (String) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.FileDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Descarga y Exportación de Libros",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Formato preferido al descargar y exportar desde el catálogo digital.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("EPUB", "PDF").forEach { format ->
                    FilterChip(
                        selected = selectedFormat == format,
                        onClick = { onFormatSelect(format) },
                        label = { Text("Preferir $format") }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationsPreferencesCard(
    notifyNewPolls: Boolean,
    onNotifyNewPollsChange: (Boolean) -> Unit,
    notifyClubSessions: Boolean,
    onNotifyClubSessionsChange: (Boolean) -> Unit,
    notifyThoughtReplies: Boolean,
    onNotifyThoughtRepliesChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val isInPreview = LocalInspectionMode.current
    val notificationPermissionLauncher = if (!isInPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { _ ->
            // La preferencia ya se guarda al pulsar el toggle; si se deniega el permiso, degradamos sin bloquear.
        }
    } else {
        null
    }

    val handleNotificationToggle: (Boolean, (Boolean) -> Unit) -> Unit = { enabled, onPreferenceChange ->
        onPreferenceChange(enabled)
        if (enabled &&
            !isInPreview &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !HipatiaNotificationManager.hasNotificationPermission(context)
        ) {
            runCatching {
                notificationPermissionLauncher?.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Avisos del club",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!isInPreview &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !HipatiaNotificationManager.hasNotificationPermission(context)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Permiso de notificaciones desactivado en Android.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                runCatching {
                                    notificationPermissionLauncher?.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        ) {
                            Text("Conceder")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            SettingToggleRow(
                title = "Encuestas de próximo libro",
                subtitle = "Recibir aviso cuando se abra o cierre una votación del mes",
                checked = notifyNewPolls,
                onCheckedChange = { enabled ->
                    handleNotificationToggle(enabled, onNotifyNewPollsChange)
                }
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            SettingToggleRow(
                title = "Recordatorios del calendario",
                subtitle = "Avisar antes de las sesiones de debate y metas de capítulos",
                checked = notifyClubSessions,
                onCheckedChange = { enabled ->
                    handleNotificationToggle(enabled, onNotifyClubSessionsChange)
                }
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            SettingToggleRow(
                title = "Actividad en Pensamientos",
                subtitle = "Notificar cuando comenten un fragmento que hayas compartido",
                checked = notifyThoughtReplies,
                onCheckedChange = { enabled ->
                    handleNotificationToggle(enabled, onNotifyThoughtRepliesChange)
                }
            )
        }
    }
}

@Composable
private fun BackgroundVerificationCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Verificación anti-bot",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                title = "Verificar en segundo plano",
                subtitle = "Resuelve Cloudflare y DDoS-Guard de forma invisible en Anna's Archive y WeLib. Desactívalo si el navegador oculto no termina en tu dispositivo.",
                checked = enabled,
                onCheckedChange = onEnabledChange
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun AccountSecurityCard(
    authProvider: String,
    userEmail: String,
    hasActiveClub: Boolean,
    isAccountBusy: Boolean,
    onOpenClubManagementClick: () -> Unit,
    onChangePassword: (currentPassword: String, newPassword: String) -> Unit,
    onDeleteAccountWithPassword: (currentPassword: String) -> Unit,
    onDeleteAccountWithGoogleIdToken: (idToken: String) -> Unit,
    onAccountError: (String) -> Unit
) {
    val context = LocalContext.current
    val isInPreview = LocalInspectionMode.current
    val coroutineScope = rememberCoroutineScope()

    var showChangePasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteFirstConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteReauthDialog by rememberSaveable { mutableStateOf(false) }
    var isGoogleReauthInProgress by rememberSaveable { mutableStateOf(false) }

    val isGoogleProvider = authProvider.equals("GOOGLE", ignoreCase = true)
    val isPasswordProvider = authProvider.equals("PASSWORD", ignoreCase = true)
    val authMethodLabel = if (isGoogleProvider) "Google" else "Correo y contraseña"
    val effectiveBusy = isAccountBusy || isGoogleReauthInProgress

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Seguridad y cuenta",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Consulta tu método de acceso, gestiona tu club de lectura o administra tu cuenta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (effectiveBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Método de acceso: $authMethodLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (userEmail.isNotBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hasActiveClub) {
                OutlinedButton(
                    onClick = onOpenClubManagementClick,
                    enabled = !effectiveBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gestionar club o abandonar")
                }
            }

            if (isPasswordProvider) {
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    enabled = !effectiveBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cambiar contraseña")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedButton(
                onClick = { showDeleteFirstConfirmDialog = true },
                enabled = !effectiveBusy,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Eliminar cuenta")
            }
        }
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isBusy = effectiveBusy,
            onDismiss = { showChangePasswordDialog = false },
            onConfirm = { currentPassword, newPassword ->
                showChangePasswordDialog = false
                onChangePassword(currentPassword, newPassword)
            }
        )
    }

    if (showDeleteFirstConfirmDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!effectiveBusy) showDeleteFirstConfirmDialog = false
            },
            title = {
                Text(text = "¿Eliminar tu cuenta?")
            },
            text = {
                Text(
                    text = "Esta acción es permanente y no se puede deshacer. Se borrarán tu perfil, tus listas, tus valoraciones y tu progreso de lectura. Si eres responsable de algún club de lectura con más miembros, deberás nombrar antes a otra persona administradora."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteFirstConfirmDialog = false
                        showDeleteReauthDialog = true
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Continuar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFirstConfirmDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showDeleteReauthDialog) {
        if (isGoogleProvider) {
            AlertDialog(
                onDismissRequest = {
                    if (!effectiveBusy) showDeleteReauthDialog = false
                },
                title = {
                    Text(text = "Confirmar con Google")
                },
                text = {
                    Text(
                        text = "Por tu seguridad, confirma de nuevo tu identidad con Google para completar la eliminación definitiva de tu cuenta."
                    )
                },
                confirmButton = {
                    Button(
                        enabled = !effectiveBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        onClick = {
                            if (isInPreview) {
                                showDeleteReauthDialog = false
                                return@Button
                            }
                            isGoogleReauthInProgress = true
                            coroutineScope.launch {
                                val tokenResult = GoogleSignInHelper.requestGoogleIdToken(context)
                                isGoogleReauthInProgress = false
                                tokenResult
                                    .onSuccess { idToken ->
                                        showDeleteReauthDialog = false
                                        onDeleteAccountWithGoogleIdToken(idToken)
                                    }
                                    .onFailure { error ->
                                        showDeleteReauthDialog = false
                                        onAccountError(
                                            error.message ?: "No se pudo confirmar tu identidad con Google."
                                        )
                                    }
                            }
                        }
                    ) {
                        Text(if (isGoogleReauthInProgress) "Verificando..." else "Confirmar y eliminar")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !effectiveBusy,
                        onClick = { showDeleteReauthDialog = false }
                    ) {
                        Text("Cancelar")
                    }
                }
            )
        } else {
            DeleteAccountPasswordReauthDialog(
                isBusy = effectiveBusy,
                onDismiss = { showDeleteReauthDialog = false },
                onConfirm = { currentPassword ->
                    showDeleteReauthDialog = false
                    onDeleteAccountWithPassword(currentPassword)
                }
            )
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (currentPassword: String, newPassword: String) -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }

    val validation = remember(newPassword, confirmPassword) {
        AuthValidators.validatePassword(newPassword, confirmPassword)
    }
    val canSubmit = currentPassword.isNotEmpty() && validation.isValid && !isBusy

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = {
            Text(text = "Cambiar contraseña")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = { Text("Contraseña actual") },
                    singleLine = true,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPasswords) "Ocultar contraseñas" else "Mostrar contraseñas"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("Nueva contraseña") },
                    singleLine = true,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirmar nueva contraseña") },
                    singleLine = true,
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = confirmPassword.isNotEmpty() && !validation.passwordsMatch,
                    modifier = Modifier.fillMaxWidth()
                )

                if (newPassword.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        PasswordRuleLine("Al menos 8 caracteres", validation.hasMinLength)
                        PasswordRuleLine("Una mayúscula y una minúscula", validation.hasUppercase && validation.hasLowercase)
                        PasswordRuleLine("Un número y un símbolo", validation.hasDigit && validation.hasSpecialChar)
                        PasswordRuleLine("Las contraseñas coinciden", validation.passwordsMatch)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = { onConfirm(currentPassword, newPassword) }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onDismiss
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PasswordRuleLine(label: String, satisfied: Boolean) {
    Text(
        text = "${if (satisfied) "✓" else "•"} $label",
        style = MaterialTheme.typography.labelSmall,
        color = if (satisfied) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}

@Composable
private fun DeleteAccountPasswordReauthDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (currentPassword: String) -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = {
            Text(text = "Confirmar eliminación")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Introduce tu contraseña actual para confirmar que quieres eliminar tu cuenta de forma permanente."
                )
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = { Text("Contraseña actual") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Ocultar contraseña" else "Mostrar contraseña"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = currentPassword.isNotEmpty() && !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                onClick = { onConfirm(currentPassword) }
            ) {
                Text("Eliminar cuenta")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onDismiss
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        SettingsScreen(
            currentThemeMode = ThemeMode.LIGHT_PAPYRUS,
            onThemeModeChange = {}
        )
    }
}
