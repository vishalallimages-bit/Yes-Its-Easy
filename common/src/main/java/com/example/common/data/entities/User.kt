package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val organizationId: Long,
    val hotelId: Long?,
    val username: String,
    val password: String,
    val name: String,
    val role: String,
    val mobileNumber: String? = null, // NEW
    val email: String? = null         // NEW
)