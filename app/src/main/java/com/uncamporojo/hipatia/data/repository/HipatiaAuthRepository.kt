package com.uncamporojo.hipatia.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.uncamporojo.hipatia.data.model.EmailClaimDocument
import com.uncamporojo.hipatia.data.model.UserDocument
import com.uncamporojo.hipatia.data.model.UsernameClaimDocument
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class DuplicateHandleException(val handle: String) :
    IllegalStateException("El alias @$handle ya está registrado por otro lector.")

class DuplicateEmailException(val email: String) :
    IllegalStateException("El correo $email ya está registrado. Inicia sesión con tu cuenta existente.")

class HipatiaAuthRepository(
    private val auth: FirebaseAuth = Firebase.auth,
    private val firestore: FirebaseFirestore = Firebase.firestore
) {

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun observeAuthUser(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Inicia sesión con credenciales básicas (correo y contraseña).
     */
    suspend fun signInWithEmailAndPassword(email: String, password: String): Result<FirebaseUser> {
        val cleanEmail = AuthValidators.normalizeEmail(email)
        return try {
            val authResult = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: error("No se pudo recuperar la sesión del usuario.")
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Registra un nuevo usuario garantizando la unicidad de correo y alias (@handle)
     * mediante comprobación previa y transacción atómica en Firestore.
     */
    suspend fun registerWithEmailAndPassword(
        displayName: String,
        rawHandle: String,
        rawEmail: String,
        password: String
    ): Result<UserDocument> {
        val normalizedHandle = AuthValidators.normalizeHandle(rawHandle)
        val normalizedEmail = AuthValidators.normalizeEmail(rawEmail)
        val emailKey = AuthValidators.emailRegistryKey(normalizedEmail)

        if (!AuthValidators.isValidHandle(normalizedHandle)) {
            return Result.failure(
                IllegalArgumentException("El alias debe tener entre 3 y 20 caracteres (letras, números, punto o guion bajo).")
            )
        }
        if (!AuthValidators.isValidEmail(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("Introduce un correo electrónico válido."))
        }

        return try {
            // 1. Pre-chequeo de unicidad de @handle antes de crear el usuario en Firebase Auth
            val existingHandleSnap = firestore.collection("usernames")
                .document(normalizedHandle)
                .get()
                .await()

            if (existingHandleSnap.exists()) {
                return Result.failure(DuplicateHandleException(normalizedHandle))
            }

            // 2. Creación en Firebase Auth (protege unicidad de correo en Auth)
            val authResult = auth.createUserWithEmailAndPassword(normalizedEmail, password).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(IllegalStateException("No se pudo crear la cuenta de usuario."))

            // 3. Transacción atómica en Firestore para reservar @handle, correo y crear el perfil
            try {
                val createdDoc = claimIdentityAndCreateProfileTransaction(
                    uid = firebaseUser.uid,
                    email = normalizedEmail,
                    emailKey = emailKey,
                    normalizedHandle = normalizedHandle,
                    displayName = displayName.trim(),
                    photoUrl = null,
                    authProvider = "PASSWORD"
                )
                Result.success(createdDoc)
            } catch (txError: Exception) {
                // Si el @handle se ocupó en esa fracción de segundo, revertimos el usuario recién creado en Auth
                runCatching { firebaseUser.delete().await() }
                Result.failure(mapFirebaseException(txError))
            }
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Inicia sesión con un Google ID Token obtenido desde Credential Manager.
     * Devuelve el UserDocument si ya tiene perfil completo, o `null` si es su primer acceso
     * y necesita reclamar su `@handle` único.
     */
    suspend fun signInWithGoogleIdToken(idToken: String): Result<UserDocument?> {
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(credential).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(IllegalStateException("No se pudo autenticar con Google."))

            val userSnap = firestore.collection("users")
                .document(firebaseUser.uid)
                .get()
                .await()

            val existingDoc = userSnap.toObject(UserDocument::class.java)
            if (existingDoc != null && existingDoc.handle.isNotBlank()) {
                Result.success(existingDoc)
            } else {
                // Requiere elegir @handle único antes de finalizar registro en Firestore
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Completa el perfil de un usuario autenticado con Google reclamando un @handle único en transacción.
     */
    suspend fun completeProfileWithUniqueHandle(
        displayName: String,
        rawHandle: String
    ): Result<UserDocument> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay una sesión activa."))
        val normalizedHandle = AuthValidators.normalizeHandle(rawHandle)
        if (!AuthValidators.isValidHandle(normalizedHandle)) {
            return Result.failure(
                IllegalArgumentException("El alias debe tener entre 3 y 20 caracteres (letras, números, punto o guion bajo).")
            )
        }
        val normalizedEmail = AuthValidators.normalizeEmail(firebaseUser.email ?: "")
        val emailKey = AuthValidators.emailRegistryKey(normalizedEmail.ifBlank { firebaseUser.uid })

        return try {
            val createdDoc = claimIdentityAndCreateProfileTransaction(
                uid = firebaseUser.uid,
                email = normalizedEmail,
                emailKey = emailKey,
                normalizedHandle = normalizedHandle,
                displayName = displayName.trim().ifBlank { firebaseUser.displayName ?: "Lector" },
                photoUrl = firebaseUser.photoUrl?.toString(),
                authProvider = "GOOGLE"
            )
            Result.success(createdDoc)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    private suspend fun claimIdentityAndCreateProfileTransaction(
        uid: String,
        email: String,
        emailKey: String,
        normalizedHandle: String,
        displayName: String,
        photoUrl: String?,
        authProvider: String
    ): UserDocument {
        val usernameRef = firestore.collection("usernames").document(normalizedHandle)
        val emailRef = firestore.collection("email_registry").document(emailKey)
        val userRef = firestore.collection("users").document(uid)

        return firestore.runTransaction { transaction ->
            val usernameSnap = transaction.get(usernameRef)
            if (usernameSnap.exists()) {
                val ownerUid = usernameSnap.getString("uid")
                if (ownerUid != null && ownerUid != uid) {
                    throw DuplicateHandleException(normalizedHandle)
                }
            }

            val emailSnap = transaction.get(emailRef)
            if (emailSnap.exists()) {
                val ownerUid = emailSnap.getString("uid")
                if (ownerUid != null && ownerUid != uid) {
                    throw DuplicateEmailException(email)
                }
            }

            val existingUserSnap = transaction.get(userRef)
            val existingUser = existingUserSnap.toObject(UserDocument::class.java)

            val newUserDoc = UserDocument(
                uid = uid,
                email = email,
                handle = normalizedHandle,
                displayName = displayName,
                initials = AuthValidators.computeInitials(displayName),
                photoUrl = photoUrl,
                authProvider = authProvider,
                activeClubId = existingUser?.activeClubId,
                activeClubName = existingUser?.activeClubName,
                activeClubInviteCode = existingUser?.activeClubInviteCode,
                activeClubRole = existingUser?.activeClubRole,
                booksReadCount = existingUser?.booksReadCount ?: 0,
                thoughtsSharedCount = existingUser?.thoughtsSharedCount ?: 0,
                hasCompletedClubOnboarding = existingUser?.hasCompletedClubOnboarding ?: false
            )

            transaction.set(
                usernameRef,
                UsernameClaimDocument(uid = uid, handle = normalizedHandle)
            )
            transaction.set(
                emailRef,
                EmailClaimDocument(uid = uid, email = email, authProvider = authProvider)
            )
            transaction.set(userRef, newUserDoc)

            newUserDoc
        }.await()
    }

    /**
     * Envía un correo de restablecimiento de contraseña si el formato es válido.
     */
    suspend fun sendPasswordResetEmail(rawEmail: String): Result<Unit> {
        val normalizedEmail = AuthValidators.normalizeEmail(rawEmail)
        if (!AuthValidators.isValidEmail(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("Introduce un correo electrónico válido."))
        }
        return try {
            auth.sendPasswordResetEmail(normalizedEmail).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Reautentica la sesión actual mediante contraseña antes de operaciones sensibles.
     */
    suspend fun reauthenticateWithPassword(currentPassword: String): Result<Unit> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay una sesión activa."))
        val email = firebaseUser.email?.takeIf { it.isNotBlank() }
            ?: return Result.failure(
                IllegalStateException("Tu cuenta no tiene un correo electrónico asociado para confirmar con contraseña.")
            )
        if (currentPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("Introduce tu contraseña actual."))
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            firebaseUser.reauthenticate(credential).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Reautentica la sesión actual mediante un Google ID Token antes de operaciones sensibles.
     */
    suspend fun reauthenticateWithGoogleIdToken(idToken: String): Result<Unit> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay una sesión activa."))
        if (idToken.isBlank()) {
            return Result.failure(IllegalArgumentException("No se pudo verificar tu cuenta de Google. Inténtalo de nuevo."))
        }
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            firebaseUser.reauthenticate(credential).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Actualiza la contraseña del usuario autenticado tras validar la política de seguridad.
     */
    suspend fun updatePassword(newPassword: String): Result<Unit> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay una sesión activa."))
        if (!AuthValidators.validatePassword(newPassword, newPassword).isValid) {
            return Result.failure(
                IllegalArgumentException(
                    "La contraseña debe tener al menos 8 caracteres e incluir mayúscula, minúscula, número y carácter especial."
                )
            )
        }
        return try {
            firebaseUser.updatePassword(newPassword).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    /**
     * Elimina la cuenta de autenticación actual. Requiere reautenticación reciente.
     */
    suspend fun deleteCurrentFirebaseAuthUser(): Result<Unit> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay una sesión activa."))
        return try {
            firebaseUser.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    fun signOut() {
        auth.signOut()
    }

    private fun mapFirebaseException(e: Exception): Throwable {
        return when (e) {
            is DuplicateHandleException, is DuplicateEmailException -> e
            is FirebaseAuthUserCollisionException ->
                DuplicateEmailException("Este correo electrónico ya está registrado en Hipatia.")
            is FirebaseAuthInvalidUserException ->
                IllegalArgumentException("No existe ninguna cuenta asociada a este correo electrónico.")
            is FirebaseAuthInvalidCredentialsException ->
                IllegalArgumentException("Las credenciales introducidas no son correctas.")
            is FirebaseAuthRecentLoginRequiredException ->
                IllegalStateException("Por seguridad, vuelve a confirmar tu identidad antes de realizar esta acción.")
            is FirebaseAuthWeakPasswordException ->
                IllegalArgumentException("La contraseña no cumple los requisitos mínimos de seguridad.")
            else -> IllegalStateException(e.localizedMessage ?: "Error de conexión. Inténtalo de nuevo.")
        }
    }
}
