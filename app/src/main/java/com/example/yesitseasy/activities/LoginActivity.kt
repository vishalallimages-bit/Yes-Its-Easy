package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.entities.Organization
import com.example.yesitseasy.databinding.ActivityLoginBinding
import com.example.yesitseasy.viewmodel.LoginViewModel
import com.example.yesitseasy.viewmodel.LoginViewModelFactory
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var loginViewModel: LoginViewModel
    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- AUTO-LOGIN CHECK ---
        val isLoggedIn = prefs.getBoolean("isLoggedIn", false)
        val isAdmin = prefs.getBoolean("isAdmin", false)
        val savedOrgId = prefs.getLong("organizationId", -1L)
        val savedHotel = prefs.getLong("currentHotelId", -1L)
        if (isLoggedIn && isAdmin) {
            startActivity(
                Intent(this, ManagerDashboardActivity::class.java).apply {
                    putExtra("organizationId", savedOrgId)
                    putExtra("hotelId", savedHotel)
                }
            )
            finish()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        intent.getStringExtra("orgName")?.let { binding.editOrgName.setText(it) }

        // Setup DB & VM
        val db = AppCommonDatabase.getDatabase(this)
        val repo = DataRepository(
            db.bedroomDao(),
            db.bookingDao(),
            db.foodMenuDao(),
            db.orderDao(),
            db.foodCategoryDao(),
            db.orderItemDao(),
            db.billSettlementDao(),
            db.userDao(),
            db.organizationDao(),
            db.hotelDao(),
            db.roleDao()
        )
        loginViewModel = LoginViewModelFactory(repo).let { factory ->
            androidx.lifecycle.ViewModelProvider(this, factory)
                .get(LoginViewModel::class.java)
        }

        // LOGIN
        binding.btnLogin.setOnClickListener {
            val orgNameInput = binding.editOrgName.text.toString().trim()
            val emailOrMobile = binding.editEmail.text.toString().trim()
            val password = binding.editPassword.text.toString().trim()

            if (orgNameInput.isBlank() || emailOrMobile.isBlank() || password.isBlank()) {
                Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show(); return@setOnClickListener
            }
            val isMobile = emailOrMobile.matches(Regex("^\\d{10,}$"))
            val isEmail = Patterns.EMAIL_ADDRESS.matcher(emailOrMobile).matches()
            if (!isMobile && !isEmail) {
                Toast.makeText(this, "Enter a valid mobile number or email", Toast.LENGTH_SHORT).show(); return@setOnClickListener
            }

            val normalizedOrgName = orgNameInput.lowercase()
            FirebaseFirestore.getInstance()
                .collection("organizations")
                .whereEqualTo("orgName", normalizedOrgName)
                .get()
                .addOnSuccessListener { snap ->
                    if (snap.isEmpty) {
                        Toast.makeText(this, "Organization not found", Toast.LENGTH_SHORT).show()
                        return@addOnSuccessListener
                    }
                    val doc = snap.documents.first()

                    // SAVE remote orgId for sync
                    val fsOrgId = doc.id
                    prefs.edit().putString("orgRemoteId", fsOrgId).apply()

                    val fsOrgName = doc.getString("orgName") ?: normalizedOrgName
                    val createdAtLong: Long = when (val raw = doc.get("createdAt")) {
                        is Long -> raw
                        is Double -> raw.toLong()
                        is com.google.firebase.Timestamp -> raw.toDate().time
                        else -> System.currentTimeMillis()
                    }
                    val createdByStr = doc.getString("createdBy")
                        ?: doc.getString("email")
                        ?: emailOrMobile

                    lifecycleScope.launch(Dispatchers.IO) {
                        // Try to reuse an existing local org row by name (if your DAO has this method)
                        val orgDao = db.organizationDao()
                        val existing = try {
                            orgDao.getOrganizationByName(fsOrgName.trim().lowercase())
                        } catch (e: Exception) {
                            null
                        }

                        val newLocalOrgId = existing?.organizationId ?: orgDao.insert(
                            Organization(
                                name = fsOrgName,
                                createdBy = createdByStr,
                                createdAt = createdAtLong
                            )
                        )

                        withContext(Dispatchers.Main) {
                            loginViewModel.login(emailOrMobile, password, newLocalOrgId)
                        }
                    }

                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }

        // HANDLE LOGIN RESULT
        lifecycleScope.launch {
            loginViewModel.loginResult.collectLatest { user ->
                if (user == null) return@collectLatest
                if (!user.role.equals("ADMIN", ignoreCase = true)) {
                    Toast.makeText(this@LoginActivity, "Only ADMIN can log in here.", Toast.LENGTH_SHORT).show()
                    return@collectLatest
                }

                val hotels = withContext(Dispatchers.IO) {
                    db.hotelDao().getHotelsForOrganization(user.organizationId).first()
                }
                val currentHotelId = hotels.firstOrNull()?.hotelId ?: 0L

                prefs.edit()
                    .putBoolean("isLoggedIn", true)
                    .putBoolean("isAdmin", true)
                    .putLong("userId", user.id)
                    .putString("userName", user.username)
                    .putLong("organizationId", user.organizationId)
                    .putLong("currentHotelId", currentHotelId)
                    .apply()

                startActivity(
                    Intent(this@LoginActivity, ManagerDashboardActivity::class.java).apply {
                        putExtra("organizationId", user.organizationId)
                        putExtra("hotelId", currentHotelId)
                    }
                )
                finish()
            }
        }

        binding.tvForgotPassword.setOnClickListener {
            val orgName = binding.editOrgName.text.toString().trim()
            if (orgName.isBlank()) {
                Toast.makeText(this, "Enter your organization name first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(this, ForgotPasswordActivity::class.java).putExtra("orgName", orgName))
        }

        binding.btnSignup.setOnClickListener {
            startActivity(Intent(this, ManagerSignupActivity::class.java)
                .putExtra("orgName", binding.editOrgName.text.toString().trim()))
        }
    }

    override fun onBackPressed() {
        startActivity(Intent(this, LandingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        })
        super.onBackPressed()
    }
}
