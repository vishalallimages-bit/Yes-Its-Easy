package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bill_number_counter")
data class BillNumberCounter(
    @PrimaryKey val hotelId: Long,
    val lastBillNumber: Int
)