package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.Serializable

@Entity(tableName = "bill_settlements")
data class BillSettlement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val organizationId: Long,
    val hotelId: Long,
    val guestName: String,
    val roomName: String,
    val roomId: Long,
    val billType: String,      // "FOOD" or "ROOM"
    val orderIds: String,      // comma-separated order IDs
    val subtotal: Double,
    val discount: Double,
    val grandTotal: Double,
    val settledAt: Long,       // timestamp
    val generatedBy: String? = null,
    val billNumber: String? = null,
    val billDetails: String? = null // New field for bill preview
): Serializable