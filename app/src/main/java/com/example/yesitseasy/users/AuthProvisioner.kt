package com.example.yesitseasy.users

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

object AuthProvisioner {

    /**
     * Creates a Firebase Auth user for [email] with [password] using a secondary FirebaseApp,
     * so the current (manager) session stays signed in. Returns true if the user now exists.
     * If the user already exists, we treat it as success.
     */
    suspend fun ensureAuthUser(context: Context, email: String, password: String): Boolean {
        val secondary = getOrInitSecondaryApp(context, "provisioner")
        val auth = FirebaseAuth.getInstance(secondary)
        return try {
            auth.createUserWithEmailAndPassword(email, password).await()
            true
        } catch (e: Exception) {
            // If account already exists, that's fine—cross-device login will work.
            val msg = e.message?.lowercase() ?: ""
            msg.contains("already in use") || msg.contains("exists")
        } finally {
            try { secondary.delete() } catch (_: Exception) { /* no-op */ }
        }
    }

    private fun getOrInitSecondaryApp(context: Context, name: String): FirebaseApp {
        // Reuse if it already exists
        try { return FirebaseApp.getInstance(name) } catch (_: IllegalStateException) { /* create below */ }

        // Ensure default app exists (FirebaseInitProvider usually does this)
        val defaultApp = try {
            FirebaseApp.getInstance()
        } catch (_: IllegalStateException) {
            FirebaseApp.initializeApp(context)
                ?: throw IllegalStateException("Firebase default app could not be initialized")
        }

        // Use google-services.json options if present; else fall back to default app's options
        val opts: FirebaseOptions = FirebaseOptions.fromResource(context) ?: defaultApp.options

        return FirebaseApp.initializeApp(context, opts, name)
            ?: throw IllegalStateException("Secondary FirebaseApp '$name' could not be initialized")
    }
}
