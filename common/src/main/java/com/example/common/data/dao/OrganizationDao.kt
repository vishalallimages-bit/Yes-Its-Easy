package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.common.data.entities.Organization
import kotlinx.coroutines.flow.Flow

@Dao
interface OrganizationDao {

    @Insert
    suspend fun insert(organization: Organization): Long

    @Update
    suspend fun update(organization: Organization)

    @Delete
    suspend fun delete(organization: Organization)

    @Query("SELECT * FROM organizations WHERE organizationId = :id")
    suspend fun getOrganizationById(id: Long): Organization?

    @Query("SELECT * FROM organizations")
    fun getAllOrganizations(): Flow<List<Organization>>

    @Query("SELECT * FROM organizations WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getOrganizationByName(name: String): Organization?
}