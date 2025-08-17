package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.Organization
import com.example.common.data.entities.User
import com.example.yesitseasy.databinding.ActivityStaffLoginBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class StaffLoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityStaffLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val isLoggedIn = prefs.getBoolean("isLoggedIn", false)
        val currentRole = prefs.getString("role", null)?.uppercase()?.trim()
        val orgId = prefs.getLong("organizationId", -1L)
        val hotelId = prefs.getLong("currentHotelId", 0L)

        if (isLoggedIn) {
            if (currentRole == "MANAGER") {
                Toast.makeText(
                    this,
                    "You are already logged in as Management. Please log out to access staff login.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(this, ManagerDashboardActivity::class.java).apply {
                    putExtra("organizationId", orgId)
                    putExtra("hotelId", hotelId)
                })
                finish()
                return
            } else {
                startActivity(Intent(this, StaffDashboardActivity::class.java).apply {
                    putExtra("organizationId", orgId)
                    putExtra("hotelId", hotelId)
                })
                finish()
                return
            }
        }

        binding = ActivityStaffLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = AppCommonDatabase.getDatabase(this)
        val orgDao = db.organizationDao()
        val userDao = db.userDao()

        binding.btnLogin.setOnClickListener {
            val orgNameInput = binding.editOrgName.text.toString().trim() // used only for local fallback
            val username = binding.editUsername.text.toString().trim()
            val password = binding.editPassword.text.toString().trim()

            if (username.isBlank() || password.isBlank()) {
                Toast.makeText(this, "Username and password are required", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                // 1) CLOUD FIRST: sign in + discover org via collectionGroup("users")
                val cloudSuccess = tryCloudLoginAutoDiscoverOrgAndMirror(username, password)
                if (cloudSuccess) {
                    // prefs already set by cloud method; just route
                    val p = getSharedPreferences("app_prefs", MODE_PRIVATE)
                    val role = p.getString("role", "Staff") ?: "Staff"
                    val orgLocalId = p.getLong("organizationId", -1L)
                    val currentHotel = p.getLong("currentHotelId", 0L)

                    if (role.uppercase().trim() == "MANAGER") {
                        startActivity(Intent(this@StaffLoginActivity, ManagerDashboardActivity::class.java).apply {
                            putExtra("organizationId", orgLocalId)
                            putExtra("hotelId", currentHotel)
                        })
                    } else {
                        startActivity(Intent(this@StaffLoginActivity, StaffDashboardActivity::class.java).apply {
                            putExtra("organizationId", orgLocalId)
                            putExtra("hotelId", currentHotel)
                        })
                    }
                    finish()
                    return@launch
                }

                // 2) If cloud failed, FALL BACK to original local flow (requires org name)
                if (orgNameInput.isBlank()) {
                    Toast.makeText(this@StaffLoginActivity, "Organization name required for offline/local login.", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val normalizedOrgName = orgNameInput.lowercase()
                val organization = withContext(Dispatchers.IO) {
                    orgDao.getOrganizationByName(normalizedOrgName)
                }
                if (organization == null) {
                    Toast.makeText(this@StaffLoginActivity, "Organization not found", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val user = withContext(Dispatchers.IO) {
                    userDao.login(username, password, organization.organizationId)
                }
                if (user != null) {
                    prefs.edit()
                        .putBoolean("isLoggedIn", true)
                        .putLong("userId", user.id)
                        .putString("userName", user.username)
                        .putString("role", user.role)
                        .putLong("organizationId", organization.organizationId)
                        .putLong("currentHotelId", user.hotelId ?: 0L)
                        .apply()

                    if (user.role.uppercase().trim() == "MANAGER") {
                        startActivity(Intent(this@StaffLoginActivity, ManagerDashboardActivity::class.java).apply {
                            putExtra("organizationId", organization.organizationId)
                            putExtra("hotelId", user.hotelId)
                        })
                    } else {
                        startActivity(Intent(this@StaffLoginActivity, StaffDashboardActivity::class.java).apply {
                            putExtra("organizationId", organization.organizationId)
                            putExtra("hotelId", user.hotelId)
                        })
                    }
                    finish()
                } else {
                    Toast.makeText(this@StaffLoginActivity, "Invalid credentials", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * Cloud-first login:
     *  - FirebaseAuth sign-in
     *  - Find the user's org via collectionGroup("users").whereEqualTo("email", username)
     *  - Ensure a local Organization row for that org; save orgRemoteId in prefs
     *  - Mirror the user into Room; save session prefs (same keys as the app already uses)
     */
    private suspend fun tryCloudLoginAutoDiscoverOrgAndMirror(
        username: String,
        password: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // 1) Auth
            val auth = FirebaseAuth.getInstance()
            auth.signInWithEmailAndPassword(username, password).await()

            // 2) Discover org via collection group query
            val fs = FirebaseFirestore.getInstance()
            val cg = fs.collectionGroup("users")
                .whereEqualTo("email", username)
                .limit(1)
                .get()
                .await()

            val userDoc = cg.documents.firstOrNull() ?: return@withContext false
            val orgDocRef = userDoc.reference.parent.parent ?: return@withContext false
            val orgRemoteId = orgDocRef.id

            // Load org display name (fallback to input if missing)
            val orgSnap = orgDocRef.get().await()
            val orgDisplayName = orgSnap.getString("name")?.trim().takeUnless { it.isNullOrEmpty() } ?: "Organization"

            // 3) Ensure local Organization row (by name; insert if missing)
            val appDb = AppCommonDatabase.getDatabase(applicationContext)
            val orgDao = appDb.organizationDao()
            val existingOrgByName =
                orgDao.getOrganizationByName(orgDisplayName.lowercase()) ?: // if DAO normalizes
                orgDao.getOrganizationByName(orgDisplayName)                 // fallback exact
            val orgLocalId: Long = existingOrgByName?.organizationId
                ?: orgDao.insert(Organization(name = orgDisplayName, createdBy = "cloud"))

            // 4) Read user profile fields
            val name = userDoc.getString("name") ?: ""
            val roles = (userDoc.get("roles") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            val role = roles.firstOrNull() ?: "Staff"
            val hotelId = (userDoc.getLong("hotelId") ?: -1L).let { if (it <= 0) null else it }

            // 5) Mirror user into Room (keep password for local fallback)
            val userDao = appDb.userDao()
            val existing = userDao.findUserByUsername(username, orgLocalId)
            val localUser = if (existing == null) {
                User(
                    username = username,
                    password = password,
                    name = name,
                    role = role,
                    organizationId = orgLocalId,
                    hotelId = hotelId,
                    email = username,
                    mobileNumber = null
                )
            } else {
                existing.copy(
                    name = name,
                    role = role,
                    hotelId = hotelId,
                    email = username
                )
            }
            userDao.insertUser(localUser) // upsert

            // 6) Save session prefs (same keys)
            val reloaded = userDao.findUserByUsername(username, orgLocalId)
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE).edit()
            prefs.putBoolean("isLoggedIn", true)
            prefs.putLong("userId", reloaded?.id ?: (existing?.id ?: 0L))
            prefs.putString("userName", username)
            prefs.putString("role", role)
            prefs.putLong("organizationId", orgLocalId)
            prefs.putLong("currentHotelId", hotelId ?: 0L)
            prefs.putString("orgRemoteId", orgRemoteId) // <-- critical for sync
            prefs.apply()

            true
        } catch (_: Exception) {
            false
        }
    }

    override fun onBackPressed() {
        val intent = Intent(this, LandingActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(intent)
        finish()
        super.onBackPressed()
    }
}
