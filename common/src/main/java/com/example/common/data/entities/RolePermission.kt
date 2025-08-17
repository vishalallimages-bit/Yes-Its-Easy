package com.example.common.data.entities

import androidx.room.Entity

@Entity(
    tableName = "role_permissions",
    primaryKeys = ["roleId", "permissionCode"]
)
data class RolePermission(
    val roleId: Long,
    val permissionCode: String
)