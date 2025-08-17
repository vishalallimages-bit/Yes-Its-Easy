package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.common.data.entities.UserRole

@Dao
interface UserRoleDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertUserRole(userRole: UserRole)

    @Query("SELECT roleId FROM user_roles WHERE userId = :userId")
    suspend fun getRolesForUser(userId: Long): List<Long>

    @Query("DELETE FROM user_roles WHERE userId = :userId AND roleId = :roleId")
    suspend fun removeUserRole(userId: Long, roleId: Long)
}