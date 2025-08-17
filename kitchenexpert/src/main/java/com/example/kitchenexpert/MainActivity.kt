package com.example.kitchenexpert

import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.FoodItem
import com.example.kitchenexpert.databinding.ActivityMainBinding
import com.example.kitchenexpert.databinding.DialogManualQuantityBinding
import com.example.kitchenexpert.fragments.FoodMenuFragment
import com.example.kitchenexpert.fragments.KdsFragment
import com.example.kitchenexpert.fragments.ManageOrdersFragment
import com.example.kitchenexpert.fragments.RoomSelectionFragment
import com.example.kitchenexpert.fragments.TakeOrderFragment
import com.google.android.material.snackbar.Snackbar

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var source: String? = null   // For context-aware navigation

    // Get IDs from SharedPreferences or Intent
    val organizationId: Long by lazy {
        intent.getLongExtra("organizationId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("organizationId", 1L)
    }

    val hotelId: Long by lazy {
        intent.getLongExtra("hotelId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("currentHotelId", -1L)
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        source = intent.getStringExtra("SOURCE")

        if (savedInstanceState == null) {
            val action = intent.getStringExtra("action")
            when (action) {
                "take_order" -> showRoomSelection()         // staff can then select a room for order
                "show_kds" -> showKds()
                "manage_orders" -> showManageOrders()
                "food_menu" -> showFoodMenu()
                else -> {
                    when {
                        intent.getBooleanExtra("SHOW_KDS", false) -> showKds()
                        intent.getBooleanExtra("SHOW_MANAGE_ORDERS", false) -> showManageOrders()
                        intent.getBooleanExtra("SHOW_FOOD_MENU", false) -> showFoodMenu()
                        else -> showRoomSelection()
                    }
                }
            }
        }
    }


    fun showRoomSelection() {
        val fragment = RoomSelectionFragment.newInstance(organizationId, hotelId).apply {
            arguments = Bundle().apply {
                putString("source", source)
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId)
            }
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }


    fun showTakeOrderFragment(bedroom: Bedroom) {
        val fragment = TakeOrderFragment().apply {
            arguments = Bundle().apply {
                putParcelable("bedroom", bedroom)
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId) // ✅ added
                putString("source", source)
            }
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    fun showManageOrders() {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE) // 🧹 clear everything

        val fragment = ManageOrdersFragment().apply {
            arguments = Bundle().apply {
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId)
            }
        }

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }


    fun showFoodMenu() {
        val fragment = FoodMenuFragment().apply {
            arguments = Bundle().apply {
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId) // ✅ added
            }
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    fun showKds() {
        val fragment = KdsFragment().apply {
            arguments = Bundle().apply {
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId) // ✅ added
            }
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    fun showManualQuantityDialog(
        item: FoodItem,
        currentQuantity: Int,
        callback: (Int) -> Unit
    ) {
        Log.d("MainActivity", "showManualQuantityDialog: item=$item, currentQuantity=$currentQuantity")
        val dialogBinding = DialogManualQuantityBinding.inflate(layoutInflater)
        dialogBinding.editQuantity.setText(currentQuantity.toString())

        AlertDialog.Builder(this)
            .setTitle("Set Quantity for ${item.name}")
            .setView(dialogBinding.root)
            .setPositiveButton("OK") { _, _ ->
                val newQty = dialogBinding.editQuantity.text.toString().toIntOrNull() ?: 0
                if (newQty in 0..250) {
                    callback(newQty)
                } else {
                    Snackbar.make(
                        binding.root,
                        "Quantity must be between 0 and 250",
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
            .show()
    }

    override fun onBackPressed() {
        super.onBackPressed()
    }
}
