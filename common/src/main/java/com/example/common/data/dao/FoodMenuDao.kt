package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Ingredient
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodMenuDao {

    // ---------- Categories ----------
    @Insert(onConflict = OnConflictStrategy.IGNORE) // avoid UNIQUE crash on duplicate seeds
    suspend fun insertCategory(category: FoodCategory): Long

    @Update
    suspend fun updateCategory(category: FoodCategory)

    @Delete
    suspend fun deleteCategory(category: FoodCategory)

    @Query("SELECT * FROM food_categories WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllCategoriesForHotel(organizationId: Long, hotelId: Long): Flow<List<FoodCategory>>


    // ---------- Food Items ----------
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFoodItem(foodItem: FoodItem): Long

    @Update
    suspend fun updateFoodItem(foodItem: FoodItem)

    @Delete
    suspend fun deleteFoodItem(foodItem: FoodItem)

    @Query("SELECT * FROM food_items WHERE categoryId = :categoryId AND organizationId = :organizationId AND hotelId = :hotelId")
    fun getFoodItemsByCategory(categoryId: Long, organizationId: Long, hotelId: Long): Flow<List<FoodItem>>

    @Query("SELECT * FROM food_items WHERE id = :itemId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getFoodItemById(itemId: Long, organizationId: Long, hotelId: Long): FoodItem?

    @Query("SELECT * FROM food_items WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllFoodItemsForHotel(organizationId: Long, hotelId: Long): Flow<List<FoodItem>>

    // ---- Cloud helpers: FoodItem ----
    @Query("SELECT * FROM food_items WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getFoodItemByRemoteId(remoteId: String): FoodItem?

    @Query("DELETE FROM food_items WHERE remoteId = :remoteId")
    suspend fun deleteFoodItemByRemoteId(remoteId: String)

    @Query("""
        SELECT * FROM food_items 
        WHERE organizationId = :orgId AND hotelId = :hotelId AND categoryId = :categoryId AND name = :name
        LIMIT 1
    """)
    suspend fun findFoodItemByNaturalKey(orgId: Long, hotelId: Long, categoryId: Long, name: String): FoodItem?

    @Transaction
    suspend fun upsertFoodItemFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localOrgId: Long,
        localHotelId: Long,
        localCategoryId: Long,
        name: String,
        cost: Double,
        gst: Double,
        hsnCode: String,
        updatedAt: Long
    ) {
        getFoodItemByRemoteId(remoteId)?.let { existing ->
            updateFoodItem(
                existing.copy(
                    name = name,
                    cost = cost,
                    gst = gst,
                    hsnCode = hsnCode,
                    categoryId = localCategoryId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        if (localOrgId <= 0L || localHotelId <= 0L || localCategoryId <= 0L) return

        val natural = findFoodItemByNaturalKey(localOrgId, localHotelId, localCategoryId, name)
        if (natural != null) {
            updateFoodItem(
                natural.copy(
                    cost = cost,
                    gst = gst,
                    hsnCode = hsnCode,
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        insertFoodItem(
            FoodItem(
                organizationId = localOrgId,
                hotelId = localHotelId,
                categoryId = localCategoryId,
                name = name,
                cost = cost,
                gst = gst,
                hsnCode = hsnCode,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }


    // ---------- Ingredients ----------
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertIngredient(ingredient: Ingredient)

    @Update
    suspend fun updateIngredient(ingredient: Ingredient)

    @Delete
    suspend fun deleteIngredient(ingredient: Ingredient)

    @Query("DELETE FROM ingredients WHERE foodItemId = :foodItemId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun deleteIngredientsForFoodItem(foodItemId: Long, organizationId: Long, hotelId: Long)

    @Query("SELECT * FROM ingredients WHERE foodItemId = :foodItemId AND organizationId = :organizationId AND hotelId = :hotelId")
    fun getIngredientsForFoodItem(foodItemId: Long, organizationId: Long, hotelId: Long): Flow<List<Ingredient>>

    @Query("SELECT * FROM ingredients WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllIngredientsForHotel(organizationId: Long, hotelId: Long): Flow<List<Ingredient>>

    @Query("DELETE FROM ingredients WHERE foodItemId = :foodItemId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun deleteIngredientsByFoodItemId(foodItemId: Long, organizationId: Long, hotelId: Long)

    // ---- Cloud helpers: Ingredient ----
    @Query("SELECT * FROM ingredients WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getIngredientByRemoteId(remoteId: String): Ingredient?

    @Query("DELETE FROM ingredients WHERE remoteId = :remoteId")
    suspend fun deleteIngredientByRemoteId(remoteId: String)

    @Query("""
        SELECT * FROM ingredients 
        WHERE organizationId = :orgId AND hotelId = :hotelId AND foodItemId = :foodItemId AND name = :name
        LIMIT 1
    """)
    suspend fun findIngredientByNaturalKey(orgId: Long, hotelId: Long, foodItemId: Long, name: String): Ingredient?

    @Transaction
    suspend fun upsertIngredientFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localOrgId: Long,
        localHotelId: Long,
        localFoodItemId: Long,
        name: String,
        unit: String,
        quantity: Double,
        updatedAt: Long
    ) {
        getIngredientByRemoteId(remoteId)?.let { existing ->
            updateIngredient(
                existing.copy(
                    name = name,
                    unit = unit,
                    quantity = quantity,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        if (localOrgId <= 0L || localHotelId <= 0L || localFoodItemId <= 0L) return

        val natural = findIngredientByNaturalKey(localOrgId, localHotelId, localFoodItemId, name)
        if (natural != null) {
            updateIngredient(
                natural.copy(
                    unit = unit,
                    quantity = quantity,
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        insertIngredient(
            Ingredient(
                organizationId = localOrgId,
                hotelId = localHotelId,
                name = name,
                unit = unit,
                quantity = quantity,
                foodItemId = localFoodItemId,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }


    // ---------- Aggregation ----------
    @Transaction
    @Query("SELECT * FROM food_categories WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getCategorizedFoodItemsForHotel(organizationId: Long, hotelId: Long): Flow<List<CategorizedFoodItems>>

    data class CategorizedFoodItems(
        val id: Long,
        val name: String,
        @Relation(
            parentColumn = "id",
            entityColumn = "categoryId",
            entity = FoodItem::class
        )
        val items: List<FoodItem>?
    )
}
