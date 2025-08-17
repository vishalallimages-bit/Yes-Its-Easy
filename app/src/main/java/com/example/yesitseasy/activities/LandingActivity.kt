package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.yesitseasy.activities.ManagerSignupActivity
import com.example.yesitseasy.activities.StaffLoginActivity
import com.example.yesitseasy.databinding.ActivityLandingBinding

class LandingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLandingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- ADMIN/STAFF AUTO-LOGIN CHECK ---
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val isLoggedIn = prefs.getBoolean("isLoggedIn", false)
        val isAdmin = prefs.getBoolean("isAdmin", false)
        val orgId = prefs.getLong("organizationId", -1L)
        val hotelId = prefs.getLong("currentHotelId", -1L)

        if (isLoggedIn) {
            val dashboardClass = if (isAdmin) ManagerDashboardActivity::class.java else StaffDashboardActivity::class.java

            val message = if (isAdmin) {
                "You are logged in as Admin. Log out to access staff login."
            } else {
                "You are logged in as Staff. Log out to access management features."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()

            val dashboardIntent = Intent(this, dashboardClass).apply {
                putExtra("organizationId", orgId)
                putExtra("hotelId", hotelId)
            }
            startActivity(dashboardIntent)
            finish()
            return
        }
        // --- END AUTO-LOGIN CHECK ---

        binding = ActivityLandingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnManager.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
        }

        binding.btnStaff.setOnClickListener {
            startActivity(Intent(this, StaffLoginActivity::class.java))
            finish()
        }
    }
}