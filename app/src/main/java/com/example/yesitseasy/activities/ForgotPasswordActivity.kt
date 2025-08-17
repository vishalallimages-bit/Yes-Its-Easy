package com.example.yesitseasy.activities

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.yesitseasy.databinding.ActivityForgotPasswordBinding
import com.example.yesitseasy.viewmodel.LoginViewModel
import com.example.yesitseasy.viewmodel.LoginViewModelFactory
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityForgotPasswordBinding
    private lateinit var loginViewModel: LoginViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = AppCommonDatabase.Companion.getDatabase(this)
        val repository = DataRepository(
            db.bedroomDao(), db.bookingDao(), db.foodMenuDao(), db.orderDao(), db.foodCategoryDao(),
            db.orderItemDao(), db.billSettlementDao(), db.userDao(), db.organizationDao(),
            db.hotelDao(), db.roleDao()
        )
        loginViewModel = ViewModelProvider(this, LoginViewModelFactory(repository))[LoginViewModel::class.java]

        // Handle password reset (skip OTP for now)
        binding.btnResetPassword.setOnClickListener {
            val emailOrMobile = binding.editMobileOrEmail.text.toString().trim()
            val newPassword = binding.editNewPassword.text.toString().trim()

            if (emailOrMobile.isEmpty() || newPassword.isEmpty()) {
                Toast.makeText(this, "Please enter email/mobile and new password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            loginViewModel.resetPassword(emailOrMobile, newPassword)
        }

        // Observe result
        lifecycleScope.launch {
            loginViewModel.passwordResetResult.collectLatest { result ->
                when (result) {
                    is DataRepository.Result.Success -> {
                        Toast.makeText(this@ForgotPasswordActivity, "Password updated successfully", Toast.LENGTH_SHORT).show()
                        finish()
                    }

                    is DataRepository.Result.Error -> {
                        Toast.makeText(this@ForgotPasswordActivity, result.exception.message ?: "Failed to update password", Toast.LENGTH_SHORT).show()
                    }

                    else -> {} // no-op
                }
            }
        }

        // Optional future: Handle btnSendOtp click
        binding.btnSendOtp.setOnClickListener {
            Toast.makeText(this, "OTP feature not implemented yet", Toast.LENGTH_SHORT).show()
        }
    }
}