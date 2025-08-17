package com.example.bedexpert.ui.views

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.bedexpert.ui.viewmodel.BookingViewModel
import com.example.common.viewmodels.BedroomViewModel
import kotlinx.coroutines.launch

class BookingGridController(
    private val lifecycleOwner: LifecycleOwner,
    private val bedroomViewModel: BedroomViewModel,
    private val bookingViewModel: BookingViewModel,
    private val onRoomsUpdated: (List<Bedroom>) -> Unit,
    private val onBookingsUpdated: (List<Booking>) -> Unit
) {
    val roomsList = mutableListOf<Bedroom>()
    val bookingsList = mutableListOf<Booking>()

    fun attach() {
        lifecycleOwner.lifecycleScope.launch {
            bedroomViewModel.allBedrooms.collect { newRooms ->
                val oldRooms = roomsList.toList()
                roomsList.clear()
                roomsList.addAll(newRooms)
                onRoomsUpdated(newRooms)
            }
        }
        lifecycleOwner.lifecycleScope.launch {
            bookingViewModel.bookings.collect { newBookings ->
                bookingsList.clear()
                bookingsList.addAll(newBookings)
                onBookingsUpdated(newBookings)
            }
        }
    }
}
