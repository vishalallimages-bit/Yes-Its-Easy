package com.example.common.data.entities

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.common.data.PaymentStatus
import kotlinx.parcelize.Parcelize
import java.util.Date

@Parcelize
@Entity(
    tableName = "bookings",
    foreignKeys = [
        ForeignKey(
            entity = Hotel::class,
            parentColumns = ["hotelId"],
            childColumns = ["hotelId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("organizationId"),
        Index("hotelId"),
        Index(value = ["remoteId"], unique = true), // cloud id
        // natural key to avoid dup rows from cloud
        Index(value = ["organizationId", "hotelId", "roomid", "checkInDate"], unique = false)
    ]
)
data class Booking(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val organizationId: Long,
    val hotelId: Long,
    val guestName: String,
    val guestMobile: String?,
    val checkInDate: Date,
    val checkOutDate: Date,
    val numAdults: Int,
    val numKids: Int,
    val roomid: Long,
    val roomids: List<Long>?, // Group booking
    val finalPrice: Double,
    val advancePaid: Double,
    val balance: Double,
    val paymentStatus: PaymentStatus,
    val notes: String? = null,
    val status: BookingStatus = BookingStatus.CHECKED_OUT,

    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
) : Parcelable

enum class BookingStatus { CHECKED_IN, CHECKED_OUT }
