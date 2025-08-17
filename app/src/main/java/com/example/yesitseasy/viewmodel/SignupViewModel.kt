package com.example.yesitseasy.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import com.example.common.data.DataRepository
import com.example.common.data.entities.Organization
import com.example.common.data.entities.User
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SignupViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    /**
     * onResult(success, message, localOrgId, orgRemoteId)
     */
    suspend fun signup(
        repository: DataRepository,
        orgName: String,
        adminName: String,
        emailOrMobile: String,
        password: String,
        isMobile: Boolean,
        isEmail: Boolean,
        onResult: (Boolean, String, Long, String?) -> Unit
    ) {
        Log.d("SignupViewModel", "Starting signup for org: $orgName")

        try {
            val normalizedOrgName = orgName.trim().lowercase()

            // 0) Block duplicate org name in Firestore
            val existingCloud = firestore.collection("organizations")
                .whereEqualTo("orgName", normalizedOrgName)
                .limit(1)
                .get()
                .await()
            if (!existingCloud.isEmpty) {
                onResult(false, "Organization '$orgName' already exists", -1L, null)
                return
            }

            // 1) Block duplicate org name locally
            val existsLocal = withContext(Dispatchers.IO) {
                repository.organizationDao.getOrganizationByName(normalizedOrgName)
            }
            if (existsLocal != null) {
                onResult(false, "Organization '$orgName' already exists", -1L, null)
                return
            }

            // 2) Create Firebase Auth user (email/password)
            val authResult = auth.createUserWithEmailAndPassword(emailOrMobile, password).await()
            val firebaseUser = authResult.user ?: throw Exception("Firebase signup failed")

            // 3) Create Firestore org doc (docId = uid to match your current design)
            val orgDoc = firestore.collection("organizations").document(firebaseUser.uid)
            val orgData = mapOf(
                "orgName" to normalizedOrgName,
                "email" to emailOrMobile,
                "orgId" to firebaseUser.uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            orgDoc.set(orgData).await()
            val orgRemoteId = orgDoc.id
            Log.d("SignupViewModel", "Firestore org saved: $orgRemoteId")

            // 4) Local Room rows (Organization + Admin user)
            val localOrgId = withContext(Dispatchers.IO) {
                val id = repository.insertOrganization(
                    Organization(
                        name = normalizedOrgName,
                        createdBy = emailOrMobile
                    )
                )
                repository.insertUser(
                    User(
                        username = emailOrMobile,
                        password = password,
                        name = adminName,
                        role = "ADMIN",
                        organizationId = id,
                        hotelId = 0L,
                        mobileNumber = if (isMobile) emailOrMobile else null,
                        email = if (isEmail) emailOrMobile else null
                    )
                )
                id
            }

            onResult(true, "Signup successful", localOrgId, orgRemoteId)

        } catch (e: Exception) {
            Log.e("SignupViewModel", "Signup error", e)
            try { auth.currentUser?.delete()?.await() } catch (_: Exception) {}
            onResult(false, e.localizedMessage ?: "Unknown error", -1L, null)
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> cont.resume(result) }
        addOnFailureListener { exception -> cont.resumeWithException(exception) }
    }
}
