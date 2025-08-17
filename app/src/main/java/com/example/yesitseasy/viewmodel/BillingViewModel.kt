// BillingViewModel.kt
package com.example.yesitseasy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.common.data.dao.BedroomDao
import com.example.common.data.dao.BillSettlementDao
import com.example.common.data.dao.BookingDao
import com.example.common.data.dao.OrderDao
import com.example.yesitseasy.adapters.BillingGuestData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class BillingViewModel(
    private val bookingDao: BookingDao,
    private val billDao: BillSettlementDao,
    private val orderDao: OrderDao,
    private val bedroomDao: BedroomDao,
    private val orgId: Long,
    private val hotelId: Long
) : ViewModel() {

    val entries: StateFlow<List<BillingGuestData>> = flow {
        val bookings = bookingDao
            .getAllCheckedInBookingsForOrganizationAndHotel(orgId, hotelId)
        val bills    = billDao.getAllBillsForHotel(orgId, hotelId)

        val paidOrderIds = bills
            .filter { it.billType == "FOOD" }
            .flatMap { it.orderIds.split(",") }
            .mapNotNull(String::toLongOrNull)
            .toSet()

        val list = bookings.map { b ->
            val roomEnt = bedroomDao.getBedroomById(b.roomid, orgId, hotelId)
            val roomName = roomEnt?.roomName ?: "Room ${b.roomid}"

            val delivered = orderDao
                .getOrdersForRoomAndBooking(b.roomid, b.id, orgId, hotelId)
                .filter { it.status == "DELIVERED" }

            val hasUnpaid   = delivered.any { it.id !in paidOrderIds }
            val hasRoomBill = bills.any {
                it.billType == "ROOM" && it.roomId == b.id.toLong()
            }
            val canCheckOut = hasRoomBill && !hasUnpaid

            BillingGuestData(
                booking         = b,
                roomName        = roomName,
                hasUnpaidOrders = hasUnpaid,
                hasRoomBill     = hasRoomBill,
                canCheckOut     = canCheckOut
            )
        }

        emit(list)
    }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )
}


