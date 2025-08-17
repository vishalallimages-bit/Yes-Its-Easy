package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "food_items",
    foreignKeys = [
        ForeignKey(
            entity = FoodCategory::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        ),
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
        Index("categoryId"),
        // unique by (org, hotel, category, name)
        Index(value = ["organizationId", "hotelId", "categoryId", "name"], unique = true),
        // cloud
        Index(value = ["remoteId"], unique = true)
    ]
)
data class FoodItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val organizationId: Long,
    val hotelId: Long,
    val categoryId: Long,
    val name: String,
    val cost: Double,
    val gst: Double,
    val hsnCode: String,
    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val categoryRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
)
