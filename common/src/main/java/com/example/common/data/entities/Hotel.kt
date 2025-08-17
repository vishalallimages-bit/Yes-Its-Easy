package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "hotels",
    foreignKeys = [ForeignKey(
        entity = Organization::class,
        parentColumns = ["organizationId"],
        childColumns = ["organizationId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index("organizationId"),
        // ✅ Unique within an organization (not global)
        Index(value = ["organizationId", "code"], unique = true),
        // Keep remoteId globally unique for cloud sync
        Index("remoteId", unique = true)
    ]
)
data class Hotel(
    @PrimaryKey(autoGenerate = true)
    val hotelId: Long = 0,
    val organizationId: Long,
    val name: String,
    val gstNumber: String?,
    val address: String,
    val code: String,
    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
)
