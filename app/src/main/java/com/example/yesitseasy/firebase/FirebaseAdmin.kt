package com.example.yesitseasy.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth

/**
 * Secondary FirebaseApp to create users without signing out the manager.
 * Using a named instance keeps the primary session intact.
 */
object FirebaseAdmin {
    @Volatile private var secondaryApp: FirebaseApp? = null

    fun auth(context: Context): FirebaseAuth {
        secondaryApp?.let { return FirebaseAuth.getInstance(it) }
        val default = FirebaseApp.getInstance()
        val opts: FirebaseOptions = default.options
        val adminApp = FirebaseApp.initializeApp(context, opts, "admin-app")
        secondaryApp = adminApp
        return FirebaseAuth.getInstance(adminApp!!)
    }
}
