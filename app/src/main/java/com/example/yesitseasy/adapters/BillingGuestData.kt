// BillingGuestData.kt
package com.example.yesitseasy.adapters

import com.example.common.data.entities.Booking

data class BillingGuestData(
    val booking: Booking,
    val roomName: String,
    val hasUnpaidOrders: Boolean,
    val hasRoomBill: Boolean,
    val canCheckOut: Boolean
)
