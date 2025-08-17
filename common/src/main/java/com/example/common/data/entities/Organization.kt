package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "organizations")
data class Organization(
    @PrimaryKey(autoGenerate = true)
    val organizationId: Long = 0,
    val name: String,
    val createdBy: String, // usually the sign-up email or user id
    val createdAt: Long = System.currentTimeMillis()
)