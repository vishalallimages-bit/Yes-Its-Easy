package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.common.data.entities.Permission
import com.example.common.data.entities.UserPermission
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPermissionDao {
    @Query("SELECT * FROM user_permissions WHERE userId = :userId")
    suspend fun getPermissionsForUser(userId: Long): List<UserPermission>

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertUserPermission(userPermission: UserPermission)

    @Query("DELETE FROM user_permissions WHERE userId = :userId AND permissionCode = :permissionCode")
    suspend fun removeUserPermission(userId: Long, permissionCode: String)

    @Query("SELECT p.* FROM permissions p INNER JOIN user_permissions up ON p.code = up.permissionCode WHERE up.userId = :userId")
    suspend fun getPermissionObjectsForUser(userId: Long): List<Permission>

    @Query("SELECT * FROM user_permissions WHERE userId = :userId")
    fun getPermissionsForUserFlow(userId: Long): Flow<List<UserPermission>>
}