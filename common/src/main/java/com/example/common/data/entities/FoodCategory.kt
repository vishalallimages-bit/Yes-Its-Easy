package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "food_categories",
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
        // unique per hotel by name to avoid dup categories
        Index(value = ["organizationId", "hotelId", "name"], unique = true),
        // cloud
        Index(value = ["remoteId"], unique = true)
    ]
)
data class FoodCategory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val organizationId: Long,
    val hotelId: Long,
    val name: String,
    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
)
