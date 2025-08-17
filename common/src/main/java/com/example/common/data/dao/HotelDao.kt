package com.example.common.data.dao

import androidx.room.*
import com.example.common.data.entities.Hotel
import kotlinx.coroutines.flow.Flow

@Dao
interface HotelDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(hotel: Hotel): Long

    @Update
    suspend fun update(hotel: Hotel)

    @Delete
    suspend fun delete(hotel: Hotel)

    @Query("SELECT * FROM hotels WHERE organizationId = :orgId")
    fun getHotelsForOrganization(orgId: Long): Flow<List<Hotel>>

    @Query("SELECT * FROM hotels WHERE hotelId = :hotelId")
    suspend fun getHotelById(hotelId: Long): Hotel?

    @Query("SELECT * FROM hotels WHERE code = :code AND organizationId = :orgId LIMIT 1")
    suspend fun getHotelByCode(code: String, orgId: Long): Hotel?

    @Query("SELECT * FROM hotels WHERE hotelId = :hotelId AND organizationId = :orgId LIMIT 1")
    suspend fun getHotelById(hotelId: Long, orgId: Long): Hotel?

    // --- cloud helpers ---
    @Query("SELECT * FROM hotels WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): Hotel?

    @Query("DELETE FROM hotels WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    /**
     * True upsert from cloud:
     * 1) If remoteId exists locally -> UPDATE that row.
     * 2) Else if (organizationIdLocal, code) exists -> UPDATE that row and attach remoteId.
     * 3) Else INSERT a new row.
     *
     * Note: organizationIdLocal MUST be the local org row id (FK). Ensure it's created/mapped before calling.
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        orgRemoteId: String,
        organizationIdLocal: Long?,
        name: String,
        gstNumber: String?,
        address: String,
        code: String,
        updatedAt: Long
    ) {
        // 1) Try by remoteId first (ideal path)
        getByRemoteId(remoteId)?.let { existing ->
            update(
                existing.copy(
                    name = name,
                    gstNumber = gstNumber,
                    address = address,
                    code = code,                  // keep/replace code as per remote
                    orgRemoteId = orgRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // Guard: we need a valid local org id to satisfy FK
        val orgId = organizationIdLocal ?: 0L
        if (orgId <= 0L) {
            // No valid local org mapping yet — skip to avoid FK crash.
            // Caller should ensure org is created/mapped before invoking this.
            return
        }

        // 2) Match by (organizationId, code) to avoid UNIQUE(orgId,code) violation
        val byOrgCode = getHotelByCode(code, orgId)
        if (byOrgCode != null) {
            update(
                byOrgCode.copy(
                    name = name,
                    gstNumber = gstNumber,
                    address = address,
                    // keep same code, attach remote ids
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) No match -> insert
        insert(
            Hotel(
                organizationId = orgId,
                name = name,
                gstNumber = gstNumber,
                address = address,
                code = code,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }
}
