package com.example.common.data.entities

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

@Parcelize
@Entity(
    tableName = "bedrooms",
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
        // ✅ Ensure no duplicate room names per (org, hotel)
        Index(value = ["organizationId", "hotelId", "roomName"], unique = true),
        // ✅ Keep remoteId globally unique for sync
        Index(value = ["remoteId"], unique = true)
    ]
)
data class Bedroom(
    @PrimaryKey(autoGenerate = true) val roomid: Long = 0,
    val organizationId: Long,
    val hotelId: Long,
    val roomName: String,

    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
) : Parcelable
