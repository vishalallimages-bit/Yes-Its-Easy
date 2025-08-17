// LoginViewModel.kt
package com.example.yesitseasy.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.data.DataRepository
import com.example.common.data.entities.Organization
import com.example.common.data.entities.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class LoginViewModel(private val repository: DataRepository) : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    private val _loginResult = MutableStateFlow<User?>(null)
    val loginResult: StateFlow<User?> = _loginResult

    private val _registrationResult = MutableStateFlow<DataRepository.Result<Unit>?>(null)
    val registrationResult: StateFlow<DataRepository.Result<Unit>?> = _registrationResult

    private val _passwordResetResult = MutableStateFlow<DataRepository.Result<Unit>?>(null)
    val passwordResetResult: StateFlow<DataRepository.Result<Unit>?> = _passwordResetResult

    /**
     * Global login:
     * 1) Firebase Auth
     * 2) Fetch org from Firestore → seed Room
     * 3) Seed ADMIN user into Room
     * 4) Perform local Room login via repository.login()
     */
    fun login(email: String, password: String, ignoredOrgId: Long) {
        viewModelScope.launch {
            try {
                // 1️⃣ Firebase Auth login
                Log.d("LoginVM", "Signing in via FirebaseAuth…")
                val authResult = auth
                    .signInWithEmailAndPassword(email, password)
                    .await()
                val uid = authResult.user?.uid
                    ?: throw Exception("Firebase login failed")

                // 2️⃣ Fetch org record from Firestore
                Log.d("LoginVM", "Fetching organization from Firestore…")
                val orgDoc = firestore
                    .collection("organizations")
                    .document(uid)
                    .get()
                    .await()
                if (!orgDoc.exists()) {
                    Log.e("LoginVM", "Organization not found for UID=$uid")
                    _loginResult.value = null
                    return@launch
                }

                val orgName   = orgDoc.getString("orgName")
                    ?: throw Exception("Missing orgName in Firestore")
                val createdBy = orgDoc.getString("email") ?: email

                // 3️⃣ Seed organization into Room (returns Long id)
                val localOrgId = withContext(Dispatchers.IO) {
                    val existingOrg = repository.organizationDao.getOrganizationByName(orgName)
                    existingOrg?.organizationId
                        ?: repository.insertOrganization(
                            Organization(name = orgName, createdBy = createdBy)
                        )
                }
                Log.d("LoginVM", "Local organization ID = $localOrgId")

                // 4️⃣ Seed ADMIN user into Room
                withContext(Dispatchers.IO) {
                    repository.insertUser(
                        User(
                            username       = email,
                            password       = password,
                            name           = email,
                            role           = "ADMIN",
                            organizationId = localOrgId,
                            hotelId        = 0L,
                            mobileNumber   = null,
                            email          = email
                        )
                    )
                }
                Log.d("LoginVM", "Local ADMIN user seeded")

                // 5️⃣ Perform your existing Room-based login
                val user = withContext(Dispatchers.IO) {
                    repository.login(email, password, localOrgId)
                }
                _loginResult.value = user
                Log.d("LoginVM", "Login successful: ${user?.username}")

            } catch (e: Exception) {
                Log.e("LoginVM", "Login error", e)
                _loginResult.value = null
            }
        }
    }

    fun register(user: User) {
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                repository.getUserByEmail(user.email ?: "") != null
            }
            _registrationResult.value = if (exists) {
                DataRepository.Result.Error(Exception("User already exists"))
            } else {
                withContext(Dispatchers.IO) {
                    repository.insertUser(user)
                }
            }
        }
    }

    fun resetPassword(email: String, newPassword: String) {
        viewModelScope.launch {
            _passwordResetResult.value = withContext(Dispatchers.IO) {
                repository.updatePassword(email, newPassword)
            }
        }
    }

    fun clearResults() {
        _loginResult.value = null
        _registrationResult.value = null
        _passwordResetResult.value = null
    }
}
