package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.common.data.entities.Permission
import kotlinx.coroutines.flow.Flow

@Dao
interface PermissionDao {


    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertPermission(permission: Permission)

    @Delete
    suspend fun deletePermission(permission: Permission)

    @Query("SELECT * FROM permissions")
    suspend fun getAllPermissions(): List<Permission>

    @Query("SELECT * FROM permissions")
    fun getAllPermissionsFlow(): Flow<List<Permission>>
}