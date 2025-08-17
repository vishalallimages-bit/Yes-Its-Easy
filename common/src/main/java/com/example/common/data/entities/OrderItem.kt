package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(
            entity = Order::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FoodItem::class,
            parentColumns = ["id"],
            childColumns = ["foodItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["foodItemId"]),
        Index(value = ["remoteId"], unique = true),       // cloud id
        Index(value = ["orderId","name"])                 // natural key inside an order
    ]
)
data class OrderItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val foodItemId: Long,
    val quantity: Int,
    val name: String,
    val cost: Double,
    val gst: Double,
    val hsnCode: String,

    // --- cloud sync fields ---
    val remoteId: String? = null,
    val updatedAt: Long = 0L,
    val isDeleted: Boolean = false
)
