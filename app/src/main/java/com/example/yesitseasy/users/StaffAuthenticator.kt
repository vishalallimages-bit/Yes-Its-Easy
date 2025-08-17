package com.example.yesitseasy.users

import android.content.Context
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Signs in staff with Firebase Auth. Falls back to local Room if cloud unavailable,
 * so your current login keeps working.
 */
object StaffAuthenticator {

    data class Session(
        val email: String,
        val name: String,
        val role: String,
        val permissions: List<String>,
        val hotelId: Long?
    )

    suspend fun signIn(context: Context, email: String, password: String): Session = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val orgRemoteId = prefs.getString("orgRemoteId", null)
        val orgLocalId = prefs.getLong("organizationId", -1L)

        return@withContext try {
            // Try Firebase first
            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: error("Login error: no UID")

            val doc = FirebaseFirestore.getInstance()
                .collection("organizations").document(orgRemoteId ?: error("Missing orgRemoteId"))
                .collection("users").document(uid)
                .get().await()

            val name = doc.getString("name") ?: ""
            val roles = doc.get("roles") as? List<*> ?: emptyList<Any>()
            val role = roles.firstOrNull()?.toString() ?: "Staff"
            val permissions = (doc.get("permissions") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            val hotelId = (doc.getLong("hotelId") ?: -1L).let { if (it <= 0) null else it }

            // Mirror/update local
            val db = AppCommonDatabase.getDatabase(context)
            val userDao = db.userDao()
            val existing = userDao.findUserByUsername(email, orgLocalId)
            if (existing == null) {
                userDao.insertUser(
                    User(
                        username = email,
                        password = "", // never store Firebase passwords
                        name = name,
                        role = role,
                        organizationId = orgLocalId,
                        hotelId = hotelId,
                        email = email,
                        mobileNumber = null
                    )
                )
            } else {
                // keep your original update call (assuming DAO has updateUser)
                userDao.updateUser(existing.copy(name = name, role = role, hotelId = hotelId, email = email))
            }

            Session(email, name, role, permissions, hotelId)
        } catch (_: Exception) {
            // Fallback to local (keeps current behavior working offline / pre-cloud)
            val db = AppCommonDatabase.getDatabase(context)
            val userDao = db.userDao()
            val local = userDao.login(email, password, orgLocalId)   // <-- FIXED: use existing DAO method
                ?: error("Login failed. Check connection or credentials.")
            Session(
                email = local.email ?: local.username,
                name = local.name ?: "",
                role = local.role ?: "Staff",
                permissions = emptyList(), // local fallback doesn't include perms
                hotelId = local.hotelId
            )
        }
    }
}
