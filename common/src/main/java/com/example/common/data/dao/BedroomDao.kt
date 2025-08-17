package com.example.common.data.dao

import androidx.room.*
import com.example.common.data.entities.Bedroom
import kotlinx.coroutines.flow.Flow

@Dao
interface BedroomDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBedroom(bedroom: Bedroom)

    @Update
    suspend fun updateBedroom(bedroom: Bedroom)

    @Delete
    suspend fun deleteBedroom(bedroom: Bedroom)

    @Query("SELECT * FROM bedrooms WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllBedroomsForHotel(organizationId: Long, hotelId: Long): Flow<List<Bedroom>>

    @Query("SELECT * FROM bedrooms WHERE roomid = :id AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getBedroomById(id: Long, organizationId: Long, hotelId: Long): Bedroom?

    @Query("SELECT * FROM bedrooms WHERE roomid IN (:ids) AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getBedroomsByIds(ids: List<Long>, organizationId: Long, hotelId: Long): List<Bedroom>

    // --- cloud helpers ---
    @Query("SELECT * FROM bedrooms WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): Bedroom?

    @Query("DELETE FROM bedrooms WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    @Query("""
        SELECT * FROM bedrooms 
        WHERE organizationId = :orgId AND hotelId = :hotelId AND roomName = :roomName
        LIMIT 1
    """)
    suspend fun findByNaturalKey(orgId: Long, hotelId: Long, roomName: String): Bedroom?

    /**
     * True upsert from cloud:
     * 1) If remoteId exists locally -> UPDATE that row.
     * 2) Else if (orgId, hotelId, roomName) exists -> UPDATE that row and attach remoteId.
     * 3) Else INSERT a new row.
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localHotelId: Long,
        localOrgId: Long,
        roomName: String,
        updatedAt: Long
    ) {
        // 1) Try by remoteId first
        getByRemoteId(remoteId)?.let { existing ->
            updateBedroom(
                existing.copy(
                    hotelId = localHotelId,
                    roomName = roomName,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 2) Try the natural key (prevents duplicates on first sync)
        findByNaturalKey(localOrgId, localHotelId, roomName)?.let { existingByKey ->
            updateBedroom(
                existingByKey.copy(
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) Insert new
        insertBedroom(
            Bedroom(
                organizationId = localOrgId,
                hotelId = localHotelId,
                roomName = roomName,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }
}
