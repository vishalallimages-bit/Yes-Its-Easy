package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.bedexpert.ui.views.bedexpert_MainActivity
import com.example.common.data.AppCommonDatabase
import com.example.kitchenexpert.MainActivity
import com.example.yesitseasy.databinding.ActivityStaffDashboardBinding
import com.example.yesitseasy.activities.LoginActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StaffDashboardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityStaffDashboardBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStaffDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val userId = getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("userId", -1L)
        if (userId == -1L) {
            Toast.makeText(this, "User not found. Please re-login.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // I need to add more permissions for user here
        binding.btnTakeOrder.visibility = View.GONE
        binding.btnManageOrders.visibility = View.GONE
        binding.btnViewKDS.visibility = View.GONE
        binding.btnBilling.visibility = View.GONE
        binding.btnBookingChart.visibility = View.GONE
        // Add more as you add more features



        // Show features and set enabled state based on permissions
        lifecycleScope.launch {
            val permissions = withContext(Dispatchers.IO) {
                AppCommonDatabase.Companion.getDatabase(this@StaffDashboardActivity)
                    .userPermissionDao()
                    .getPermissionObjectsForUser(userId)
                    .map { it.code }
            }


            // Buttons of Staff Dashboard which become visible on providing permissions

            // Take Order Permission
            if ("CAN_TAKE_ORDER" in permissions) {
                binding.btnTakeOrder.visibility = View.VISIBLE
                binding.btnTakeOrder.isEnabled = true
            }

            // View KDS Permission
            if ("CAN_VIEW_KDS" in permissions) {
                binding.btnViewKDS.visibility = View.VISIBLE
                binding.btnViewKDS.isEnabled = true
            }

            // Manage Orders Permission
            if ("CAN_MANAGE_ORDERS" in permissions) {
                binding.btnManageOrders.visibility = View.VISIBLE
                binding.btnManageOrders.isEnabled = true
            }

            // Billing Permission
            if ("CAN_DO_BILLING" in permissions) {
                binding.btnBilling.visibility = View.VISIBLE
                binding.btnBilling.isEnabled = true
            }

            // Booking Chart Permission
            if ("CAN_VIEW_BOOKINGS" in permissions){
                binding.btnBookingChart.visibility = View.VISIBLE
                binding.btnBookingChart.isEnabled = true
            }
        }



        // Binding of above buttons with actual landing

        // Take Order Button
        binding.btnTakeOrder.setOnClickListener {
            if (binding.btnTakeOrder.isEnabled) {
                val intent = Intent(this, MainActivity::class.java)
                intent.putExtra("action", "take_order")
                startActivity(intent)
            } else {
                Toast.makeText(this, "You do not have permission to take orders.", Toast.LENGTH_SHORT).show()
            }
        }

        // Manage Orders Button
        binding.btnManageOrders.setOnClickListener {
            if (binding.btnManageOrders.isEnabled) {
                val intent = Intent(this, MainActivity::class.java)
                intent.putExtra("action", "manage_orders")
                startActivity(intent)
            } else {
                Toast.makeText(this, "You do not have permission to manage orders.", Toast.LENGTH_SHORT).show()
            }
        }

        // KDS Button
        binding.btnViewKDS.setOnClickListener {
            if (binding.btnViewKDS.isEnabled) {
                val intent = Intent(this, MainActivity::class.java)
                intent.putExtra("action", "show_kds")
                startActivity(intent)
            } else {
                Toast.makeText(this, "You do not have permission to view KDS.", Toast.LENGTH_SHORT).show()
            }
        }


        // Billing Button
        binding.btnBilling.setOnClickListener {
            if (binding.btnBilling.isEnabled) {
                val prefs   = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val orgId   = prefs.getLong("organizationId", 0L)
                val hotelId = prefs.getLong("currentHotelId", 0L)
                Intent(this, BillingActivity::class.java).apply {
                    putExtra("organizationId", orgId)
                    putExtra("hotelId",         hotelId)
                    startActivity(this)
                }
            } else {
                Toast.makeText(this, "You do not have permission to do billing.", Toast.LENGTH_SHORT).show()
            }
        }


        // Booking Chart Button
        binding.btnBookingChart.setOnClickListener {
            if (binding.btnBookingChart.isEnabled) {
                startActivity(Intent(this, bedexpert_MainActivity::class.java))
            } else {
                Toast.makeText(this, "You do not have permission to view booking chart.", Toast.LENGTH_SHORT).show()
            }
        }

        // Logout button logic
        binding.btnLogout.setOnClickListener {
            getSharedPreferences("app_prefs", MODE_PRIVATE).edit().clear().apply()
            val intent = Intent(this, LandingActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }

    }
}