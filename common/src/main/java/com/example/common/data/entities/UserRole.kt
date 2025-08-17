package com.example.common.data.entities

import androidx.room.Entity

@Entity(
    tableName = "user_roles",
    primaryKeys = ["userId", "roleId"]
)
data class UserRole(
    val userId: Long,
    val roleId: Long
)