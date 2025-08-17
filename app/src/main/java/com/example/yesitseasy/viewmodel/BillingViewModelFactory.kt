package com.example.yesitseasy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.common.data.dao.BedroomDao
import com.example.common.data.dao.BillSettlementDao
import com.example.common.data.dao.BookingDao
import com.example.common.data.dao.OrderDao

class BillingViewModelFactory(
    private val bookingDao: BookingDao,
    private val billDao: BillSettlementDao,
    private val orderDao: OrderDao,
    private val bedroomDao: BedroomDao,
    private val orgId: Long,
    private val hotelId: Long
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BillingViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BillingViewModel(
                bookingDao,
                billDao,
                orderDao,
                bedroomDao,
                orgId,
                hotelId
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
