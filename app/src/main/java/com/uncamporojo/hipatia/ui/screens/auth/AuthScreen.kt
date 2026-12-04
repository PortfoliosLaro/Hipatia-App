package com.uncamporojo.hipatia.ui.screens.auth

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.R
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import com.uncamporojo.hipatia.domain.validation.PasswordValidationResult
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    isBusy: Boolean,
    errorMessage: String?,
    needsGoogleHandleCompletion: Boolean,
    initialGoogleName: String,
    initialGoogleEmail: String,
    onSignInWithEmail: (email: String, password: String) -> Unit,
    onRegisterWithEmail: (displayName: String, handle: String, email: String, password: String) -> Unit,
    onGoogleIdTokenReceived: (String) -> Unit,
    onGoogleSignInError: (String) -> Unit,
    onCompleteGoogleHandle: (displayName: String, handle: String) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSendPasswordResetEmail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Emblema editorial Hipatia
            Surface(
                modifier = Modifier.size(68.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_hipatia_logo),
                        contentDescription = "Logotipo de Hipatia",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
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
                text = "Tu club de lectura y biblioteca infinita",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            if (errorMessage != null) {
                ErrorBannerCard(message = errorMessage)
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (needsGoogleHandleCompletion) {
                GoogleHandleCompletionCard(
                    initialDisplayName = initialGoogleName,
                    email = initialGoogleEmail,
                    isBusy = isBusy,
                    onSubmit = onCompleteGoogleHandle,
                    onCancelClick = onSignOutClick
                )
            } else {
                StandardAuthCard(
                    isBusy = isBusy,
                    onSignInWithEmail = onSignInWithEmail,
                    onRegisterWithEmail = onRegisterWithEmail,
                    onSendPasswordResetEmail = onSendPasswordResetEmail,
                    onGoogleSignInClick = {
                        coroutineScope.launch {
                            val tokenResult = GoogleSignInHelper.requestGoogleIdToken(context)
                            tokenResult
                                .onSuccess { onGoogleIdTokenReceived(it) }
                                .onFailure { onGoogleSignInError(it.message ?: "Error al iniciar sesión con Google") }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StandardAuthCard(
    isBusy: Boolean,
    onSignInWithEmail: (email: String, password: String) -> Unit,
    onRegisterWithEmail: (displayName: String, handle: String, email: String, password: String) -> Unit,
    onSendPasswordResetEmail: (String) -> Unit,
    onGoogleSignInClick: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Iniciar sesión, 1 = Crear cuenta

    var displayName by rememberSaveable { mutableStateOf("") }
    var handle by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var showForgotPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf("") }

    val passwordValidation = remember(password, confirmPassword) {
        AuthValidators.validatePassword(password, confirmPassword)
    }
    val isHandleValid = remember(handle) { AuthValidators.isValidHandle(handle) }
    val isEmailValid = remember(email) { AuthValidators.isValidEmail(email) }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                listOf("Iniciar sesión", "Crear cuenta").forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (selectedTab == 1) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Nombre") },
                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Alias (ej. elena.lectora)") },
                    leadingIcon = { Icon(Icons.Outlined.AlternateEmail, contentDescription = null) },
                    supportingText = {
                        Text(
                            text = if (handle.isBlank() || isHandleValid) {
                                "Único en Hipatia: 3 a 20 letras, números, punto o guion bajo"
                            } else {
                                "Formato no válido (usa de 3 a 20 caracteres sin espacios)"
                            }
                        )
                    },
                    isError = handle.isNotBlank() && !isHandleValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Correo electrónico") },
                leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                isError = email.isNotBlank() && !isEmailValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Contraseña") },
                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(
                            imageVector = if (isPasswordVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = "Mostrar u ocultar contraseña"
                        )
                    }
                },
                visualTransformation = if (isPasswordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = if (selectedTab == 1) ImeAction.Next else ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedTab == 0) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    TextButton(
                        onClick = {
                            resetEmail = email
                            showForgotPasswordDialog = true
                        },
                        enabled = !isBusy
                    ) {
                        Text(
                            text = "¿Has olvidado tu contraseña?",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (selectedTab == 1) {
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirmar contraseña") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    visualTransformation = if (isPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                PasswordPolicyChecklist(validation = passwordValidation)
            }

            Spacer(modifier = Modifier.height(18.dp))

            val canSubmit = if (selectedTab == 0) {
                isEmailValid && password.length >= 6 && !isBusy
            } else {
                displayName.trim().length >= 2 &&
                    isHandleValid &&
                    isEmailValid &&
                    passwordValidation.isValid &&
                    !isBusy
            }

            Button(
                onClick = {
                    if (selectedTab == 0) {
                        onSignInWithEmail(email, password)
                    } else {
                        onRegisterWithEmail(displayName, handle, email, password)
                    }
                },
                enabled = canSubmit,
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = if (selectedTab == 0) "Entrar" else "Crear cuenta",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "  o accede con  ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = onGoogleSignInClick,
                enabled = !isBusy,
                contentPadding = PaddingValues(vertical = 12.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Continuar con Google",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (showForgotPasswordDialog) {
        val isResetEmailValid = AuthValidators.isValidEmail(resetEmail)
        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            title = {
                Text(
                    text = "Restablecer contraseña",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    Text(
                        text = "Introduce tu correo electrónico y te enviaremos un enlace para restablecer tu contraseña.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text("Correo electrónico") },
                        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                        isError = resetEmail.isNotBlank() && !isResetEmailValid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendPasswordResetEmail(resetEmail.trim())
                        showForgotPasswordDialog = false
                    },
                    enabled = isResetEmailValid && !isBusy
                ) {
                    Text("Enviar enlace")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotPasswordDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun PasswordPolicyChecklist(validation: PasswordValidationResult) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Requisitos de seguridad de la contraseña",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            PasswordRuleRow("Mínimo 8 caracteres", validation.hasMinLength)
            PasswordRuleRow("Al menos 1 letra mayúscula (A-Z)", validation.hasUppercase)
            PasswordRuleRow("Al menos 1 letra minúscula (a-z)", validation.hasLowercase)
            PasswordRuleRow("Al menos 1 número (0-9)", validation.hasDigit)
            PasswordRuleRow("Al menos 1 carácter especial (!@#$%...)", validation.hasSpecialChar)
            PasswordRuleRow("Las contraseñas coinciden", validation.passwordsMatch)
        }
    }
}

@Composable
private fun PasswordRuleRow(label: String, isMet: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (isMet) {
                Icons.Outlined.CheckCircle
            } else {
                Icons.Outlined.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = if (isMet) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (isMet) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun GoogleHandleCompletionCard(
    initialDisplayName: String,
    email: String,
    isBusy: Boolean,
    onSubmit: (displayName: String, handle: String) -> Unit,
    onCancelClick: () -> Unit
) {
    var displayName by rememberSaveable(initialDisplayName) { mutableStateOf(initialDisplayName) }
    var handle by rememberSaveable { mutableStateOf("") }
    val isHandleValid = remember(handle) { AuthValidators.isValidHandle(handle) }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Elige tu alias único en Hipatia",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            Text(
                text = "Cuenta de Google verificada ($email). Elige un @alias para tu perfil.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Nombre") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it },
                label = { Text("Alias (ej. elena.lectora)") },
                leadingIcon = { Icon(Icons.Outlined.AlternateEmail, contentDescription = null) },
                isError = handle.isNotBlank() && !isHandleValid,
                supportingText = {
                    Text("3 a 20 caracteres: letras minúsculas, números, punto o guion bajo.")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onCancelClick,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cambiar cuenta")
                }
                Button(
                    onClick = { onSubmit(displayName, handle) },
                    enabled = displayName.isNotBlank() && isHandleValid && !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Guardar alias")
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AuthScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        AuthScreen(
            isBusy = false,
            errorMessage = null,
            needsGoogleHandleCompletion = false,
            initialGoogleName = "",
            initialGoogleEmail = "",
            onSignInWithEmail = { _, _ -> },
            onRegisterWithEmail = { _, _, _, _ -> },
            onGoogleIdTokenReceived = {},
            onGoogleSignInError = {},
            onCompleteGoogleHandle = { _, _ -> },
            onSignOutClick = {}
        )
    }
}
