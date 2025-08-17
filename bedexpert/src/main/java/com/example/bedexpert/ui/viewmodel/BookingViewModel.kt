package com.example.bedexpert.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.entities.Booking
import com.example.common.data.entities.BookingStatus
import com.example.common.sync.SyncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookingViewModel(
    application: Application,
    private val organizationId: Long,
    private val hotelId: Long
) : AndroidViewModel(application) {

    private val db = AppCommonDatabase.getDatabase(application)
    private val repository = DataRepository(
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
    )

    val bookings: Flow<List<Booking>> =
        repository.getAllBookingsFlow(organizationId, hotelId)

    /**
     * Insert (id==0) or update (id>0).
     * Always bump updatedAt and then push to Firestore.
     */
    fun upsertBooking(booking: Booking, onOverlap: (List<Long>) -> Unit) {
        viewModelScope.launch {
            // --- overlap check ---
            val roomIdsToCheck = booking.roomids ?: listOf(booking.roomid)
            val overlappingRooms = mutableListOf<Long>()
            val existingBookings = bookings.first()
            existingBookings.forEach { existing ->
                val overlap = booking.checkInDate < existing.checkOutDate &&
                        booking.checkOutDate > existing.checkInDate &&
                        existing.id != booking.id
                if (overlap) {
                    val existingRoomIds = existing.roomids ?: listOf(existing.roomid)
                    roomIdsToCheck.forEach { rid ->
                        if (rid in existingRoomIds && rid !in overlappingRooms) overlappingRooms.add(rid)
                    }
                }
            }
            if (overlappingRooms.isNotEmpty()) {
                onOverlap(overlappingRooms)
                return@launch
            }

            // --- local write with updatedAt bump ---
            val now = System.currentTimeMillis()
            val toSave = booking.copy(updatedAt = now)
            val saved = withContext(Dispatchers.IO) {
                if (toSave.id == 0) {
                    val newId: Long = db.bookingDao().insertBooking(toSave) // Room returns Long
                    toSave.copy(id = newId.toInt())
                } else {
                    db.bookingDao().updateBooking(toSave)
                    toSave
                }
            }

            // --- cloud push ---
            SyncBridge.port?.pushBooking(saved)
        }
    }

    /**
     * Call when user taps “Mark as Checked Out”.
     * Makes checkout sticky by bumping updatedAt and pushing immediately.
     */
    fun markCheckedOut(booking: Booking) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = booking.copy(
                status = BookingStatus.CHECKED_OUT,
                updatedAt = System.currentTimeMillis()
            )
            db.bookingDao().updateBooking(updated)
            // Push right away so cloud can't overwrite local on next refresh
            SyncBridge.port?.pushBooking(updated)
        }
    }

    fun deleteBooking(booking: Booking) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteBooking(booking)
            booking.remoteId?.let { SyncBridge.port?.deleteBooking(it) }
        }
    }
}
