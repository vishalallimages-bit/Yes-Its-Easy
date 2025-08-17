package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.common.data.entities.RolePermission

@Dao
interface RolePermissionDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertRolePermission(rolePermission: RolePermission)

    @Query("SELECT permissionCode FROM role_permissions WHERE roleId = :roleId")
    suspend fun getPermissionsForRole(roleId: Long): List<String>

    @Query("DELETE FROM role_permissions WHERE roleId = :roleId AND permissionCode = :permissionCode")
    suspend fun removeRolePermission(roleId: Long, permissionCode: String)

    @Query("DELETE FROM role_permissions WHERE roleId = :roleId")
    suspend fun deleteAllForRole(roleId: Long)
}