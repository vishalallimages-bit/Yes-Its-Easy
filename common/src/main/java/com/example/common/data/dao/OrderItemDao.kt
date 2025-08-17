package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.common.data.entities.OrderItem
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderItemDao {

    // ---------- Existing APIs ----------
    @Insert
    suspend fun insertOrderItem(orderItem: OrderItem)

    @Insert
    suspend fun insertOrderItems(orderItems: List<OrderItem>)

    @Update
    suspend fun updateOrderItem(orderItem: OrderItem)

    @Delete
    suspend fun deleteOrderItem(orderItem: OrderItem)

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    suspend fun getOrderItemsByOrderId(orderId: Long): List<OrderItem>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    fun getOrderItems(orderId: Long): Flow<List<OrderItem>>

    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteOrderItemsByOrderId(orderId: Long)

    @Query("SELECT * FROM order_items WHERE id = :itemId")
    suspend fun getOrderItemById(itemId: Long): OrderItem?


    // ---------- Cloud helpers ----------
    @Query("SELECT * FROM order_items WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): OrderItem?

    @Query("DELETE FROM order_items WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    // Natural key: inside one order, a line is uniquely identified by its name
    // (If you allow duplicate lines for the same name, we’ll merge by updating quantity instead of inserting a new row.)
    @Query("""
        SELECT * FROM order_items 
        WHERE orderId = :orderId AND name = :name 
        LIMIT 1
    """)
    suspend fun findByNaturalKey(orderId: Long, name: String): OrderItem?

    /**
     * Upsert from Firestore:
     * 1) If remoteId exists -> UPDATE.
     * 2) Else if (orderId, name) exists -> UPDATE & attach remoteId.
     * 3) Else INSERT.
     *
     * NOTE: localOrderId must already be resolved (e.g., by matching the Order via its remoteId).
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        localOrderId: Long,
        name: String,
        quantity: Int,
        cost: Double,
        gst: Double,
        hsnCode: String,
        updatedAt: Long
    ) {
        // 1) remoteId match
        getByRemoteId(remoteId)?.let { existing ->
            updateOrderItem(
                existing.copy(
                    name = name,
                    quantity = quantity,
                    cost = cost,
                    gst = gst,
                    hsnCode = hsnCode,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        if (localOrderId <= 0L) return

        // 2) natural key within the order (orderId + name)
        val natural = findByNaturalKey(localOrderId, name)
        if (natural != null) {
            updateOrderItem(
                natural.copy(
                    quantity = quantity,
                    cost = cost,
                    gst = gst,
                    hsnCode = hsnCode,
                    remoteId = remoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) insert new
        insertOrderItem(
            OrderItem(
                orderId = localOrderId,
                foodItemId = 0L,        // optional: resolve from menu if you want
                quantity = quantity,
                name = name,
                cost = cost,
                gst = gst,
                hsnCode = hsnCode,
                remoteId = remoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }
}
