package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "permissions")
data class Permission(
    @PrimaryKey
    val code: String, // e.g., "CAN_TAKE_ORDER" (unique)
    val label: String,
    val name: String// e.g., "Take Order"
)