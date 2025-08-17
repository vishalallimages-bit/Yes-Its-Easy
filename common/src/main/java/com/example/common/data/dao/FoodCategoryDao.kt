package com.example.common.data.dao

import androidx.room.*
import com.example.common.data.entities.FoodCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodCategoryDao {

    @Query("SELECT * FROM food_categories WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllFoodCategoriesForHotel(organizationId: Long, hotelId: Long): Flow<List<FoodCategory>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFoodCategory(category: FoodCategory)

    @Update
    suspend fun updateFoodCategory(category: FoodCategory)

    @Delete
    suspend fun deleteFoodCategory(category: FoodCategory)

    // Fetch by PK (scoped to org + hotel so we don't cross wires)
    @Query("SELECT * FROM food_categories WHERE id = :id AND organizationId = :orgId AND hotelId = :hotelId LIMIT 1")
    suspend fun getCategoryById(id: Long, orgId: Long, hotelId: Long): FoodCategory?

    // Used by CloudSyncManager to map by name
    @Query("SELECT * FROM food_categories WHERE organizationId = :orgId AND hotelId = :hotelId AND name = :name LIMIT 1")
    suspend fun getCategoryByName(orgId: Long, hotelId: Long, name: String): FoodCategory?

    // -------- Cloud helpers --------
    @Query("SELECT * FROM food_categories WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): FoodCategory?

    @Query("DELETE FROM food_categories WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    @Query("""
        SELECT * FROM food_categories 
        WHERE organizationId = :orgId AND hotelId = :hotelId AND name = :name
        LIMIT 1
    """)
    suspend fun findByNaturalKey(orgId: Long, hotelId: Long, name: String): FoodCategory?

    /**
     * True upsert from cloud:
     * 1) If remoteId exists locally -> UPDATE that row.
     * 2) Else if (orgId, hotelId, name) exists -> UPDATE and attach remoteId.
     * 3) Else INSERT a new row.
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localOrgId: Long,
        localHotelId: Long,
        name: String,
        updatedAt: Long
    ) {
        // 1) Prefer matching by remoteId
        getByRemoteId(remoteId)?.let { existing ->
            updateFoodCategory(
                existing.copy(
                    name = name,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // Guard: valid local FKs required
        if (localOrgId <= 0L || localHotelId <= 0L) return

        // 2) Match by natural key to avoid duplicate "Starters" etc.
        val natural = findByNaturalKey(localOrgId, localHotelId, name)
        if (natural != null) {
            updateFoodCategory(
                natural.copy(
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) Insert brand new
        insertFoodCategory(
            FoodCategory(
                organizationId = localOrgId,
                hotelId = localHotelId,
                name = name,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }
}
