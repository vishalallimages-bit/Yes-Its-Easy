package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.Serializable

@Entity(
    tableName = "orders",
    indices = [
        Index("organizationId"),
        Index("hotelId"),
        // Cloud id unique
        Index(value = ["remoteId"], unique = true),
        // Natural-ish key to help dedupe/upsert from cloud
        Index(value = ["organizationId", "hotelId", "orderNumber"], unique = false)
    ]
)
data class Order(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,

    val organizationId: Long,
    val hotelId: Long,
    val bedroomId: Long,
    val bookingId: Int,
    val totalAmount: Double,
    val note: String? = null,
    val timestamp: Long,
    val orderNumber: String,
    val status: String,
    val deliveredTimestamp: Long? = null,
    val guestName: String,
    val roomName: String,

    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
) : Serializable
