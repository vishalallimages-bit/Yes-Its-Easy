package com.example.common.data

import android.app.AlertDialog
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.entities.Bedroom
import com.example.common.databinding.DialogAddBedroomBinding
import com.example.common.databinding.ActivityBedroomManagementBinding
import com.example.common.viewmodels.BedroomViewModel
import com.example.common.viewmodels.BedroomViewModelFactory
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import com.example.common.sync.SyncBridge // <- NEW

class BedroomManagementActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBedroomManagementBinding

    private val organizationId: Long by lazy {
        val intentId = intent.getLongExtra("organizationId", 0L)
        if (intentId > 0) intentId else {
            val prefId = getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("organizationId", 0L)
            if (prefId > 0) prefId else {
                Toast.makeText(this, "Organization ID missing. Please login again.", Toast.LENGTH_LONG).show()
                throw IllegalStateException("organizationId required! Please login again.")
            }
        }
    }

    private val hotelId: Long by lazy {
        val idFromIntent = intent.getLongExtra("hotelId", 0L)
        if (idFromIntent != 0L) idFromIntent
        else getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("currentHotelId", 0L)
    }

    private val bedroomViewModel: BedroomViewModel by lazy {
        val db = AppCommonDatabase.getDatabase(this)
        androidx.lifecycle.ViewModelProvider(
            this,
            BedroomViewModelFactory(
                DataRepository(
                    bedroomDao = db.bedroomDao(),
                    bookingDao = db.bookingDao(),
                    foodMenuDao = db.foodMenuDao(),
                    orderDao = db.orderDao(),
                    foodCategoryDao = db.foodCategoryDao(),
                    orderItemDao = db.orderItemDao(),
                    billSettlementDao = db.billSettlementDao(),
                    userDao = db.userDao(),
                    organizationDao = db.organizationDao(),
                    hotelDao = db.hotelDao(),
                    roleDao = db.roleDao()
                ),
                organizationId = organizationId,
                hotelId = hotelId
            )
        )[BedroomViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBedroomManagementBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.bedroomListRecyclerView.layoutManager = LinearLayoutManager(this)
        val adapter = BedroomManagementAdapter { bedroom -> showEditBedroomDialog(bedroom) }
        binding.bedroomListRecyclerView.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                bedroomViewModel.allBedrooms.collect { bedrooms -> adapter.submitList(bedrooms) }
            }
        }

        binding.btnAddNewBedroom.setOnClickListener { showAddBedroomDialog() }
    }

    private fun showAddBedroomDialog() {
        val dialogBinding = DialogAddBedroomBinding.inflate(layoutInflater)
        AlertDialog.Builder(this)
            .setTitle("Add New Bedroom")
            .setView(dialogBinding.root)
            .setPositiveButton("Add") { _, _ ->
                val bedroomName = dialogBinding.editBedroomName.text.toString().trim()
                if (bedroomName.isNotEmpty()) {
                    val bedroom = Bedroom(
                        roomName = bedroomName,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                    bedroomViewModel.insertBedroom(bedroom)

                    // ✅ push to cloud via bridge (no app dependency)
                    SyncBridge.port?.pushBedroom(bedroom)

                    Snackbar.make(binding.root, "Bedroom added: $bedroomName", Snackbar.LENGTH_SHORT).show()
                } else {
                    Snackbar.make(binding.root, "Name required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditBedroomDialog(bedroom: Bedroom) {
        val dialogBinding = DialogAddBedroomBinding.inflate(layoutInflater)
        dialogBinding.editBedroomName.setText(bedroom.roomName)
        AlertDialog.Builder(this)
            .setTitle("Edit Bedroom")
            .setView(dialogBinding.root)
            .setPositiveButton("Edit") { _, _ ->
                val bedroomName = dialogBinding.editBedroomName.text.toString().trim()
                if (bedroomName.isNotEmpty()) {
                    val updatedBedroom = bedroom.copy(roomName = bedroomName)
                    bedroomViewModel.updateBedroom(updatedBedroom)

                    // ✅ push changes to cloud
                    SyncBridge.port?.pushBedroom(updatedBedroom)

                    Snackbar.make(binding.root, "Bedroom updated: $bedroomName", Snackbar.LENGTH_SHORT).show()
                } else {
                    Snackbar.make(binding.root, "Name required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete") { _, _ ->
                bedroomViewModel.deleteBedroom(bedroom)

                // ✅ soft delete in cloud if we have remote id
                bedroom.remoteId?.let { rid -> SyncBridge.port?.deleteBedroom(rid) }

                Snackbar.make(binding.root, "Bedroom deleted: ${bedroom.roomName}", Snackbar.LENGTH_SHORT).show()
            }
            .show()
    }
}
