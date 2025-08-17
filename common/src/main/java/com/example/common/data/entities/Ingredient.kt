package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ingredients",
    foreignKeys = [
        ForeignKey(
            entity = FoodItem::class,
            parentColumns = ["id"],
            childColumns = ["foodItemId"],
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
        Index("foodItemId"),
        // Ingredient name should be unique per (org, hotel, foodItem)
        Index(value = ["organizationId", "hotelId", "foodItemId", "name"], unique = true),
        Index("remoteId", unique = true)
    ]
)
data class Ingredient(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    val organizationId: Long,
    val hotelId: Long,
    var name: String,
    var unit: String,
    var quantity: Double,
    var foodItemId: Long,

    // --- cloud sync fields ---
    val remoteId: String? = null,
    val orgRemoteId: String? = null,
    val hotelRemoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
)
