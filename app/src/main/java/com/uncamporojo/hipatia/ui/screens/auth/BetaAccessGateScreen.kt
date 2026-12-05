package com.uncamporojo.hipatia.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LockPerson
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.R
import com.uncamporojo.hipatia.domain.auth.BetaAccessStatus
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing

/**
 * Pantalla de control para la Beta privada de Hipatia.
 * Permite solicitar acceso, mostrar el estado pendiente en tiempo real o reintentar ante fallos de red.
 */
@Composable
fun BetaAccessGateScreen(
    status: BetaAccessStatus,
    userEmail: String,
    userDisplayName: String,
    isRequesting: Boolean,
    errorMessage: String?,
    onRequestAccess: () -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.ic_hipatia_logo),
                        contentDescription = "Logotipo de Hipatia",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Hipatia",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            Text(
                text = "Acceso a Beta privada",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            HipatiaCard(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val icon = when (status) {
                        BetaAccessStatus.PENDING -> Icons.Outlined.HourglassEmpty
                        BetaAccessStatus.REJECTED -> Icons.Outlined.Block
                        BetaAccessStatus.ERROR -> Icons.Outlined.CloudOff
                        else -> Icons.Outlined.LockPerson
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (status == BetaAccessStatus.REJECTED) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (status == BetaAccessStatus.REJECTED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    val title = when (status) {
                        BetaAccessStatus.PENDING -> "Solicitud enviada"
                        BetaAccessStatus.REJECTED -> "Acceso no autorizado"
                        BetaAccessStatus.ERROR -> "No se pudo comprobar tu acceso"
                        BetaAccessStatus.LOADING -> "Comprobando acceso…"
                        else -> "Solicita acceso para continuar"
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    val accountLabel = listOf(userDisplayName.trim(), userEmail.trim())
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")
                    if (accountLabel.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = accountLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    val description = when (status) {
                        BetaAccessStatus.PENDING ->
                            "Tu solicitud está pendiente de aprobación. En cuanto te demos acceso, entrarás automáticamente."
                        BetaAccessStatus.REJECTED ->
                            "Esta cuenta no tiene permiso para acceder a la Beta privada en este momento."
                        BetaAccessStatus.ERROR ->
                            "Revisa tu conexión a internet e inténtalo de nuevo."
                        BetaAccessStatus.LOADING ->
                            "Estamos verificando el estado de tu invitación."
                        else ->
                            "Esta versión está limitada a usuarios autorizados. Envía una solicitud para que podamos activar tu cuenta."
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    when (status) {
                        BetaAccessStatus.NONE -> {
                            Button(
                                onClick = onRequestAccess,
                                enabled = !isRequesting,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isRequesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(if (isRequesting) "Enviando solicitud…" else "Solicitar acceso")
                            }
                        }
                        BetaAccessStatus.ERROR -> {
                            Button(
                                onClick = onRetry,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reintentar")
                            }
                        }
                        BetaAccessStatus.LOADING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        BetaAccessStatus.PENDING,
                        BetaAccessStatus.REJECTED,
                        BetaAccessStatus.APPROVED -> Unit
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isRequesting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cerrar sesión")
                    }
                }
            }
        }
    }
}
