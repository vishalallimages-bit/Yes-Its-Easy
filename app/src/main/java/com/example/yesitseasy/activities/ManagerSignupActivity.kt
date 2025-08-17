package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.yesitseasy.databinding.ActivityManagerSignupBinding
import com.example.yesitseasy.viewmodel.SignupViewModel
import kotlinx.coroutines.launch

class ManagerSignupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManagerSignupBinding
    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }
    private val signupViewModel: SignupViewModel by viewModels()
    private var isSigningUp = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManagerSignupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        intent.getStringExtra("orgName")?.let { binding.editOrgName.setText(it) }

        // Auto-forward if already logged in as admin
        val isLoggedIn = prefs.getBoolean("isLoggedIn", false)
        val isAdmin = prefs.getBoolean("isAdmin", false)
        val orgId = prefs.getLong("organizationId", -1L)
        val hotelId = prefs.getLong("currentHotelId", -1L)
        if (isLoggedIn && isAdmin) {
            startActivity(Intent(this, ManagerDashboardActivity::class.java).apply {
                putExtra("organizationId", orgId)
                putExtra("hotelId", hotelId)
            })
            finish()
            return
        }

        // Repository
        val db = AppCommonDatabase.getDatabase(this)
        val repository = DataRepository(
            db.bedroomDao(), db.bookingDao(), db.foodMenuDao(), db.orderDao(),
            db.foodCategoryDao(), db.orderItemDao(), db.billSettlementDao(),
            db.userDao(), db.organizationDao(), db.hotelDao(), db.roleDao()
        )

        binding.btnSignup.setOnClickListener {
            val orgNameRaw = binding.editOrgName.text.toString().trim()
            val adminName = binding.editAdminName.text.toString().trim().ifEmpty { orgNameRaw }
            val emailOrMobile = binding.editEmail.text.toString().trim()
            val password = binding.editPassword.text.toString().trim()

            if (orgNameRaw.isBlank() || adminName.isBlank() || emailOrMobile.isBlank() || password.isBlank()) {
                Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val isMobile = emailOrMobile.matches(Regex("^\\d{10,}$"))
            val isEmail = Patterns.EMAIL_ADDRESS.matcher(emailOrMobile).matches()
            if (!isMobile && !isEmail) {
                Toast.makeText(this, "Enter a valid mobile number or email", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // UI loading state
            isSigningUp = true
            binding.btnSignup.isEnabled = false
            binding.btnSignup.text = "Creating Organisation..."

            val normalizedOrgName = orgNameRaw.lowercase()

            lifecycleScope.launch {
                signupViewModel.signup(
                    repository = repository,
                    orgName = normalizedOrgName,
                    adminName = adminName,
                    emailOrMobile = emailOrMobile,
                    password = password,
                    isMobile = isMobile,
                    isEmail = isEmail
                ) { success, message, newOrgId, orgRemoteId ->
                    isSigningUp = false
                    binding.btnSignup.isEnabled = true
                    binding.btnSignup.text = "Create Organisation"

                    if (success) {
                        // Save local org id + orgRemoteId for sync
                        prefs.edit()
                            .putBoolean("isLoggedIn", false)
                            .putBoolean("isAdmin", true)
                            .putLong("organizationId", newOrgId)
                            .apply()

                        if (!orgRemoteId.isNullOrBlank()) {
                            prefs.edit().putString("orgRemoteId", orgRemoteId).apply()
                        }

                        Toast.makeText(this@ManagerSignupActivity, message, Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this@ManagerSignupActivity, LoginActivity::class.java).apply {
                            putExtra("orgName", normalizedOrgName)
                        })
                        finish()
                    } else {
                        Toast.makeText(this@ManagerSignupActivity, "Signup failed: $message", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onBackPressed() {
        if (isSigningUp) {
            Toast.makeText(this, "Please wait, signup is in progress", Toast.LENGTH_SHORT).show()
            return
        }
        super.onBackPressed()
    }
}
