package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.BookingStatus
import com.example.yesitseasy.adapters.BillingGuestAdapter
import com.example.yesitseasy.adapters.BillingGuestData
import com.example.yesitseasy.databinding.ActivityBillingBinding
import com.example.yesitseasy.fragments.FoodBillDialogFragment
import com.example.yesitseasy.fragments.RoomBillDialogFragment
import com.example.yesitseasy.viewmodel.BillingViewModel
import com.example.yesitseasy.viewmodel.BillingViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BillingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBillingBinding
    private lateinit var viewModel: BillingViewModel
    private lateinit var adapter: BillingGuestAdapter

    // Keep track of the current list so we can remove checked-out entries
    private var currentEntries: List<BillingGuestData> = emptyList()

    private val organizationId: Long by lazy {
        intent.getLongExtra("organizationId", 0L).takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE)
                .getLong("organizationId", 1L)
    }
    private val hotelId: Long by lazy {
        intent.getLongExtra("hotelId", 0L).takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBillingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = AppCommonDatabase.getDatabase(this)
        viewModel = ViewModelProvider(
            this,
            BillingViewModelFactory(
                db.bookingDao(),
                db.billSettlementDao(),
                db.orderDao(),
                db.bedroomDao(),
                organizationId,
                hotelId
            )
        )[BillingViewModel::class.java]

        adapter = BillingGuestAdapter(
            onFoodBill = { data -> showFoodBill(data) },
            onRoomBill = { data -> showRoomBill(data) },
            onCheckOut = { data -> handleCheckOut(data) }  // NEW
        )

        binding.recyclerViewBillingGuests.apply {
            layoutManager = LinearLayoutManager(this@BillingActivity)
            adapter = this@BillingActivity.adapter
        }

        // Collect entries and keep local copy
        lifecycleScope.launch {
            viewModel.entries.collect { list ->
                currentEntries = list
                adapter.submitList(list)
            }
        }

        binding.btnViewPaidBills.setOnClickListener {
            startActivity(
                Intent(this, PaidBillsActivity::class.java).apply {
                    putExtra("organizationId", organizationId)
                    putExtra("hotelId", hotelId)
                }
            )
        }
    }

    private fun showFoodBill(data: BillingGuestData) {
        if (!data.hasUnpaidOrders) {
            Toast.makeText(this, "No delivered food for this guest", Toast.LENGTH_SHORT).show()
            return
        }
        FoodBillDialogFragment.newInstance(
            organizationId = organizationId,
            hotelId = hotelId,
            roomId = data.booking.roomid,
            bookingId = data.booking.id.toLong(),
            guestName = data.booking.guestName,
            roomName = data.roomName
        ).show(supportFragmentManager, "food_bill_dialog")
    }

    private fun showRoomBill(data: BillingGuestData) {
        if (data.hasRoomBill) {
            Toast.makeText(this, "Room bill already generated for this guest", Toast.LENGTH_SHORT).show()
            return
        }
        RoomBillDialogFragment.newInstance(
            booking = data.booking,
            roomName = data.roomName,
            organizationId = organizationId,
            hotelId = hotelId
        ).show(supportFragmentManager, "room_bill_dialog")
    }

    private fun handleCheckOut(data: BillingGuestData) {
        // Update booking status in DB and remove from list
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val updatedBooking = data.booking.copy(status = BookingStatus.CHECKED_OUT)
                AppCommonDatabase.getDatabase(this@BillingActivity)
                    .bookingDao()
                    .updateBooking(updatedBooking)

                withContext(Dispatchers.Main) {
                    Toast.makeText(this@BillingActivity, "Guest checked out", Toast.LENGTH_SHORT).show()
                    // Remove the entry from our local list and refresh adapter
                    currentEntries = currentEntries.filterNot { it.booking.id == data.booking.id }
                    adapter.submitList(currentEntries)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@BillingActivity, "Error checking out", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
