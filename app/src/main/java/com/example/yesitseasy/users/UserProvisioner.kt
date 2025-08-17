package com.example.yesitseasy.users

import android.content.Context
import android.util.Patterns
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.User
import com.example.yesitseasy.firebase.FirebaseAdmin
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Creates a staff user:
 * 1) Firebase Auth account (email+password) via secondary app (manager stays signed in)
 * 2) Firestore user doc in org scope (roles/permissions/hotel)
 * 3) Local Room mirror so current device updates immediately
 *
 * Returns the created Firebase UID.
 */
object UserProvisioner {

    data class Input(
        val name: String,
        val email: String,
        val password: String,
        val role: String,                 // keep single role for Room compatibility
        val permissions: List<String>,    // your ManagePermissionsFragment can provide this
        val organizationLocalId: Long,
        val hotelId: Long?,               // nullable if not assigned
        val organizationRemoteId: String  // must be set in prefs during manager signup/login
    )

    suspend fun create(context: Context, input: Input): String = withContext(Dispatchers.IO) {
        require(input.name.isNotBlank()) { "Name is required" }
        require(Patterns.EMAIL_ADDRESS.matcher(input.email).matches()) { "Invalid email" }
        require(input.password.length >= 6) { "Password must be at least 6 characters" }
        require(input.organizationRemoteId.isNotBlank()) { "Missing organization remote id" }

        // 1) Create Firebase Auth user with secondary app so manager session is preserved
        val adminAuth: FirebaseAuth = FirebaseAdmin.auth(context)
        val cred = adminAuth.createUserWithEmailAndPassword(input.email, input.password).await()
        val uid = cred.user?.uid ?: error("No UID from Firebase")

        // 2) Write Firestore user profile in org scope
        val fs = FirebaseFirestore.getInstance()
        val userDoc = mapOf(
            "email" to input.email,
            "name" to input.name,
            "roles" to listOf(input.role),              // stores as array; your app can expand later
            "permissions" to input.permissions,
            "hotelId" to (input.hotelId ?: -1L),
            "organizationId" to input.organizationRemoteId,
            "active" to true,
            "requiresPasswordReset" to false,
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
        fs.collection("organizations")
            .document(input.organizationRemoteId)
            .collection("users")
            .document(uid)
            .set(userDoc)
            .await()

        // 3) Mirror immediately into local Room so UI updates now
        val db = AppCommonDatabase.getDatabase(context)
        val userDao = db.userDao()
        // NOTE: keep Room scheme unchanged — store single role and no password (or empty)
        val local = User(
            username = input.email,
            password = "", // do not store Firebase passwords locally
            name = input.name,
            role = input.role,
            organizationId = input.organizationLocalId,
            hotelId = input.hotelId,
            email = input.email,
            mobileNumber = null // fill if you collect it
        )
        userDao.insertUser(local)

        // optional: sign out secondary admin auth (does not affect manager session)
        adminAuth.signOut()

        uid
    }
}
