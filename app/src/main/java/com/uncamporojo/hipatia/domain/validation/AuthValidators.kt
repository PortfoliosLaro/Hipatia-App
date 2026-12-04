package com.uncamporojo.hipatia.domain.validation

data class PasswordValidationResult(
    val hasMinLength: Boolean,
    val hasUppercase: Boolean,
    val hasLowercase: Boolean,
    val hasDigit: Boolean,
    val hasSpecialChar: Boolean,
    val passwordsMatch: Boolean
) {
    val isValid: Boolean
        get() = hasMinLength &&
            hasUppercase &&
            hasLowercase &&
            hasDigit &&
            hasSpecialChar &&
            passwordsMatch
}

object AuthValidators {
    private val HANDLE_REGEX = Regex("^[a-z0-9._]{3,20}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val SPECIAL_CHARS = "!@#\$%^&*()_+-=[]{};':\"|,.<>/?`~"

    fun validatePassword(password: String, confirmPassword: String): PasswordValidationResult {
        return PasswordValidationResult(
            hasMinLength = password.length >= 8,
            hasUppercase = password.any { it.isUpperCase() },
            hasLowercase = password.any { it.isLowerCase() },
            hasDigit = password.any { it.isDigit() },
            hasSpecialChar = password.any { it in SPECIAL_CHARS || !it.isLetterOrDigit() && !it.isWhitespace() },
            passwordsMatch = password.isNotEmpty() && password == confirmPassword
        )
    }

    fun normalizeHandle(raw: String): String {
        return raw.trim()
            .removePrefix("@")
            .trim()
            .lowercase()
    }

    fun isValidHandle(raw: String): Boolean {
        val normalized = normalizeHandle(raw)
        return HANDLE_REGEX.matches(normalized)
    }

    fun normalizeEmail(raw: String): String {
        return raw.trim().lowercase()
    }

    fun emailRegistryKey(rawEmail: String): String {
        return normalizeEmail(rawEmail)
            .replace(".", "_dot_")
            .replace("@", "_at_")
    }

    fun isValidEmail(raw: String): Boolean {
        return EMAIL_REGEX.matches(raw.trim())
    }

    fun computeInitials(displayName: String): String {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "HL"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
        }
    }
}
