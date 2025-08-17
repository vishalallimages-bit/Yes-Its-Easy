package com.example.common.data.entities

import androidx.room.Entity

@Entity(
    tableName = "user_permissions",
    primaryKeys = ["userId", "permissionCode"]
)
data class UserPermission(
    val userId: Long,
    val permissionCode: String
)