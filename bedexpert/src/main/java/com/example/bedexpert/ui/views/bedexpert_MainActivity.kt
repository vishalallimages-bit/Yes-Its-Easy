package com.example.bedexpert.ui.views

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.bedexpert.R
import com.example.bedexpert.ui.viewmodel.BookingViewModel
import com.example.bedexpert.ui.viewmodel.BookingViewModelFactory
import com.example.common.data.*
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.common.viewmodels.BedroomViewModel
import com.example.common.viewmodels.BedroomViewModelFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.*

class bedexpert_MainActivity : AppCompatActivity() {
    private lateinit var recyclerDays: RecyclerView
    private lateinit var recyclerRoomRows: RecyclerView
    private lateinit var currentMonthYear: TextView

    private lateinit var daysAdapter: DaysAdapter
    private lateinit var roomRowAdapter: RoomRowAdapter
    private lateinit var gridSyncHelper: BookingGridSyncHelper
    private lateinit var bookingGridController: BookingGridController

    private val daysProvider = BookingDaysProvider()
    private val daysList = mutableListOf<Date>()
    private val roomsList = mutableListOf<Bedroom>()
    private val bookingsList = mutableListOf<Booking>()
    private var lastMonthUpdateTime = 0L

    private val organizationId: Long by lazy {
        intent.getLongExtra("organizationId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("organizationId", 0L)
                .takeIf { it != 0L }
            ?: throw IllegalStateException("organizationId missing! Please login again.")
    }

    private val hotelId: Long by lazy {
        intent.getLongExtra("hotelId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("currentHotelId", 0L)
                .takeIf { it != 0L }
            ?: throw IllegalStateException("hotelId missing! Please login again.")
    }

    private val bedroomViewModel: BedroomViewModel by viewModels {
        val db = AppCommonDatabase.getDatabase(this)
        BedroomViewModelFactory(
            DataRepository(
                db.bedroomDao(),
                db.bookingDao(),
                db.foodMenuDao(),
                db.orderDao(),
                db.foodCategoryDao(),
                db.orderItemDao(),
                billSettlementDao = db.billSettlementDao(),
                userDao = db.userDao(),
                organizationDao = db.organizationDao(),
                hotelDao = db.hotelDao(),
                roleDao = db.roleDao()
            ),
            organizationId,
            hotelId
        )
    }

    private val bookingViewModel: BookingViewModel by viewModels {
        BookingViewModelFactory(application, organizationId, hotelId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.bedexpert_activity_main)

        currentMonthYear = findViewById(R.id.currentMonthYear)
        recyclerDays = findViewById(R.id.recyclerDays)
        recyclerRoomRows = findViewById(R.id.recyclerRoomRows)

        daysList.addAll(daysProvider.getDaysList())
        daysAdapter = DaysAdapter(daysList)
        val todayIndex = daysProvider.getTodayIndex(daysList)

        roomRowAdapter = RoomRowAdapter(
            this,
            roomsList,
            bookingsList,
            daysList,
            onBookingClick = { roomId, checkInDate, existingBooking ->
                showBookingDialog(roomId, checkInDate, existingBooking)
            },
            onRoomClick = {},
            onScroll = { gridSyncHelper.syncScrollPosition() },
            todayIndex = todayIndex
        )

        recyclerDays.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recyclerRoomRows.layoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        recyclerDays.adapter = daysAdapter
        recyclerRoomRows.adapter = roomRowAdapter

        gridSyncHelper = BookingGridSyncHelper(recyclerDays, recyclerRoomRows)
        recyclerDays.addOnScrollListener(gridSyncHelper.getScrollListener { updateCurrentMonthDisplay() })

        bookingGridController = BookingGridController(
            lifecycleOwner = this,
            bedroomViewModel = bedroomViewModel,
            bookingViewModel = bookingViewModel,
            onRoomsUpdated = { newRooms ->
                roomsList.clear()
                roomsList.addAll(newRooms)
                roomRowAdapter.updateRooms(newRooms, newRooms)
                gridSyncHelper.syncScrollPosition()
            },
            onBookingsUpdated = { newBookings ->
                bookingsList.clear()
                bookingsList.addAll(newBookings)
                roomRowAdapter.notifyDataSetChanged()
                gridSyncHelper.syncScrollPosition()
            }
        )
        bookingGridController.attach()

        recyclerDays.post {
            gridSyncHelper.programmaticScrollTo(todayIndex)
            Handler(Looper.getMainLooper()).postDelayed({
                gridSyncHelper.programmaticScrollTo(todayIndex)
                updateCurrentMonthDisplay()
            }, 300)
        }
    }

    private fun updateCurrentMonthDisplay() {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastMonthUpdateTime < 500) return
        val layoutManager = recyclerDays.layoutManager as LinearLayoutManager
        val firstVisiblePosition = layoutManager.findFirstVisibleItemPosition()
        if (firstVisiblePosition != -1) {
            val visibleDate = daysList[firstVisiblePosition]
            val cal = Calendar.getInstance()
            cal.time = visibleDate
            val monthYear = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
            currentMonthYear.text = monthYear
            currentMonthYear.contentDescription = "Current month: $monthYear"
            lastMonthUpdateTime = currentTime
        }
    }

    private fun showBookingDialog(roomId: Long, checkInDate: Date, existingBooking: Booking?) {
        val dialog = BookingDialog(
            this,
            organizationId,
            hotelId,
            roomId,
            checkInDate,
            existingBooking,
            onBookingSaved = { booking ->
                bookingViewModel.upsertBooking(booking) { overlappingRoomIds: List<Long> ->
                    if (overlappingRoomIds.isNotEmpty()) {
                        val roomNames = runBlocking {
                            val rooms = bedroomViewModel.allBedrooms.first()
                            rooms.filter { overlappingRoomIds.contains(it.roomid) }.joinToString(", ") { it.roomName }
                        }
                        Toast.makeText(this, "Booking overlaps with: $roomNames", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onBookingDeleted = if (existingBooking != null) {
                { bookingViewModel.deleteBooking(existingBooking) }
            } else null,
            onRetryFetch = {
                runBlocking { bedroomViewModel.allBedrooms.first() }
            }
        )
        val roomsToPass: List<Bedroom> = runBlocking { bedroomViewModel.allBedrooms.first() }
        dialog.setRooms(roomsToPass)
        dialog.show()
    }
}
