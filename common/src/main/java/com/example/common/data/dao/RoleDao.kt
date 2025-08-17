package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.common.data.entities.Role
import kotlinx.coroutines.flow.Flow

@Dao
interface RoleDao {

    // Used by UI when adding/renaming. IGNORE prevents a crash if a duplicate slips past the UI guard.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRole(role: Role): Long

    // For safety, do NOT use this directly from UI code.
    @Delete
    suspend fun unsafeDeleteRole(role: Role)

    @Update
    suspend fun updateRole(role: Role)

    @Query("SELECT * FROM roles WHERE organizationId = :organizationId")
    fun getAllRoles(organizationId: Long): Flow<List<Role>>

    @Query(
        "SELECT * FROM roles " +
                "WHERE organizationId = :organizationId AND name = :roleName COLLATE NOCASE " +
                "LIMIT 1"
    )
    suspend fun getRoleByName(roleName: String, organizationId: Long): Role?

    @Query("DELETE FROM roles WHERE organizationId = :orgId AND name = :name")
    suspend fun deleteByName(orgId: Long, name: String)

    // Internal helpers for CloudSync upsert path
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insert(role: Role): Long

    // No-op update used to keep API simple when insert() returns -1 (already exists)
    @Query("UPDATE roles SET name = name WHERE organizationId = :orgId AND name = :name")
    fun touch(orgId: Long, name: String)

    @Transaction
    fun upsertByName(orgId: Long, name: String) {
        val inserted = insert(Role(organizationId = orgId, name = name))
        if (inserted == -1L) touch(orgId, name)
    }
}
