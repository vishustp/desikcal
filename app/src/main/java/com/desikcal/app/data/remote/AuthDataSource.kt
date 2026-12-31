package com.desikcal.app.data.remote

import com.desikcal.app.core.util.AppError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthDataSource @Inject constructor(
    private val auth: FirebaseAuth
) {

    val currentUid: String?
        get() = auth.currentUser?.uid

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun observeAuthState(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        trySend(auth.currentUser?.uid)
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInAnonymously(): Result<String> = try {
        val uid = auth.signInAnonymously().await().user?.uid
            ?: return Result.failure(AppError.Unauthenticated)
        Result.success(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AppError.Unknown(e.message ?: "Anonymous sign-in failed.", e))
    }

    suspend fun signInWithEmail(email: String, password: String): Result<String> = try {
        val uid = auth.signInWithEmailAndPassword(email.trim(), password).await().user?.uid
            ?: return Result.failure(AppError.Unauthenticated)
        Result.success(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AppError.Unknown(e.message ?: "Email sign-in failed.", e))
    }

    suspend fun signUpWithEmail(email: String, password: String): Result<String> = try {
        val uid = auth.createUserWithEmailAndPassword(email.trim(), password).await().user?.uid
            ?: return Result.failure(AppError.Unauthenticated)
        Result.success(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AppError.Unknown(e.message ?: "Email sign-up failed.", e))
    }

    suspend fun signInWithGoogleIdToken(idToken: String): Result<String> = try {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val uid = auth.signInWithCredential(credential).await().user?.uid
            ?: return Result.failure(AppError.Unauthenticated)
        Result.success(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AppError.Unknown(e.message ?: "Google sign-in failed.", e))
    }

    fun signOut() {
        auth.signOut()
    }
}
