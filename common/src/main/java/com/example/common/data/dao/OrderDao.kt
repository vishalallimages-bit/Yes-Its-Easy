package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderDao {

    // -------------------- Inserts / Updates --------------------
    @Insert
    suspend fun insertOrder(order: Order): Long

    @Insert
    suspend fun insertOrderItem(orderItem: OrderItem)

    @Transaction
    suspend fun insertOrderWithItems(order: Order, orderItems: List<OrderItem>) {
        val orderId = insertOrder(order)
        val updatedOrderItems = orderItems.map { it.copy(orderId = orderId) }
        updatedOrderItems.forEach { insertOrderItem(it) }
    }

    @Update
    suspend fun updateOrder(order: Order)

    // Delete order items (multiple entry points kept for compatibility)
    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteOrderItemsForOrder(orderId: Long)

    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteOrderItemsByOrderId(orderId: Long)

    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteOrderItems(orderId: Long)

    // -------------------- Reads --------------------
    @Query("""
        SELECT * FROM orders 
        WHERE bedroomId = :bedroomId AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    suspend fun getOrdersForBedroom(bedroomId: Long, organizationId: Long, hotelId: Long): List<Order>

    @Query("SELECT * FROM orders WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("SELECT * FROM orders WHERE status = 'DELIVERED' AND organizationId = :organizationId AND hotelId = :hotelId")
    fun getCompletedOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("""
        SELECT * FROM orders 
        WHERE status != 'DELIVERED' AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    fun getActiveOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    // KDS expects this:
    @Query("""
        SELECT * FROM orders 
        WHERE status NOT IN ('DELIVERED', 'CANCELED')
          AND organizationId = :organizationId 
          AND hotelId = :hotelId
        ORDER BY timestamp DESC
    """)
    fun getCurrentOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("SELECT COUNT(*) FROM orders WHERE organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getOrderCountForHotel(organizationId: Long, hotelId: Long): Int

    @Query("SELECT * FROM orders WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getOrderById(orderId: Long, organizationId: Long, hotelId: Long): Order?

    @Query("""
        SELECT * FROM orders 
        WHERE status = 'CANCELED' AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    fun getCanceledOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("""
        SELECT * FROM orders 
        WHERE status = 'DELIVERED' AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    fun getDeliveredOrdersForHotel(organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("""
        SELECT * FROM orders 
        WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay 
          AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    fun getTodaysOrdersForHotel(startOfDay: Long, endOfDay: Long, organizationId: Long, hotelId: Long): Flow<List<Order>>

    @Query("""
        SELECT SUM(totalAmount) FROM orders 
        WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay 
          AND organizationId = :organizationId AND hotelId = :hotelId
    """)
    fun getTodaysRevenueForHotel(startOfDay: Long, endOfDay: Long, organizationId: Long, hotelId: Long): Flow<Double?>

    @Query("""
        SELECT SUM(totalAmount) FROM orders 
        WHERE status = 'DELIVERED' AND organizationId = :organizationId AND hotelId = :hotelId
    """)
    fun getDeliveredRevenueForHotel(organizationId: Long, hotelId: Long): Flow<Double?>

    @Query("""
        SELECT * FROM orders 
        WHERE status = :status AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    suspend fun getOrdersByStatusForHotel(status: String, organizationId: Long, hotelId: Long): List<Order>

    @Query("""
        SELECT * FROM orders 
        WHERE timestamp >= :start AND timestamp < :end 
          AND organizationId = :organizationId AND hotelId = :hotelId 
        ORDER BY timestamp DESC
    """)
    suspend fun getOrdersByDateRangeForHotel(start: Long, end: Long, organizationId: Long, hotelId: Long): List<Order>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    fun getOrderItems(orderId: Long): Flow<List<OrderItem>>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    suspend fun getOrderItemsList(orderId: Long): List<OrderItem>

    @Transaction
    @Query("SELECT * FROM orders WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getOrderWithItems(orderId: Long, organizationId: Long, hotelId: Long): OrderWithItems

    @Query("""
        SELECT * FROM orders 
        WHERE bedroomId = :roomId 
          AND timestamp >= :startTimestamp 
          AND timestamp <= :endTimestamp
          AND organizationId = :organizationId
          AND hotelId = :hotelId
        ORDER BY timestamp ASC
    """)
    suspend fun getOrdersForRoomAndDateRange(
        roomId: Long,
        startTimestamp: Long,
        endTimestamp: Long,
        organizationId: Long,
        hotelId: Long
    ): List<Order>

    // -------------------- Status updates --------------------
    // Alias kept for older callers (DataRepository etc.)
    @Query("UPDATE orders SET status = :status WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun updateOrderStatus(orderId: Long, status: String, organizationId: Long, hotelId: Long)

    // Newer name (both point to same SQL)
    @Query("UPDATE orders SET status = :status WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun updateStatus(orderId: Long, status: String, organizationId: Long, hotelId: Long)

    @Query("UPDATE orders SET status = 'DELIVERED', deliveredTimestamp = :deliveredTimestamp WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun markDelivered(orderId: Long, deliveredTimestamp: Long, organizationId: Long, hotelId: Long)

    @Query("UPDATE orders SET status = :status WHERE orderNumber = :orderNumber AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun updateOrderStatusByOrderNumber(orderNumber: String, status: String, organizationId: Long, hotelId: Long)

    @Query("UPDATE orders SET totalAmount = :totalAmount, note = :note WHERE id = :orderId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun updateOrderDetails(orderId: Long, totalAmount: Double, note: String?, organizationId: Long, hotelId: Long)

    // -------------------- Cloud helpers --------------------
    @Query("SELECT * FROM orders WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): Order?

    @Query("DELETE FROM orders WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    @Query("""
        SELECT * FROM orders
        WHERE organizationId = :orgId AND hotelId = :hotelId AND orderNumber = :orderNumber
        LIMIT 1
    """)
    suspend fun findByNaturalKey(orgId: Long, hotelId: Long, orderNumber: String): Order?

    @Query("""
    SELECT * FROM orders 
    WHERE bedroomId = :roomId 
      AND bookingId = :bookingId 
      AND organizationId = :organizationId 
      AND hotelId = :hotelId
""")
    suspend fun getOrdersForRoomAndBooking(
        roomId: Long,
        bookingId: Int,
        organizationId: Long,
        hotelId: Long
    ): List<Order>

    /**
     * Upsert used by cloud → room sync.
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localOrgId: Long,
        localHotelId: Long,
        bedroomId: Long,
        bookingId: Int,
        totalAmount: Double,
        note: String?,
        timestamp: Long,
        orderNumber: String,
        status: String,
        deliveredTimestamp: Long?,
        guestName: String,
        roomName: String,
        updatedAt: Long
    ) {
        // 1) by remoteId
        getByRemoteId(remoteId)?.let { existing ->
            updateOrder(
                existing.copy(
                    bedroomId = bedroomId,
                    bookingId = bookingId,
                    totalAmount = totalAmount,
                    note = note,
                    timestamp = timestamp,
                    orderNumber = orderNumber,
                    status = status,
                    deliveredTimestamp = deliveredTimestamp,
                    guestName = guestName,
                    roomName = roomName,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        if (localOrgId <= 0L || localHotelId <= 0L) return

        // 2) natural key
        findByNaturalKey(localOrgId, localHotelId, orderNumber)?.let { natural ->
            updateOrder(
                natural.copy(
                    bedroomId = bedroomId,
                    bookingId = bookingId,
                    totalAmount = totalAmount,
                    note = note,
                    timestamp = timestamp,
                    status = status,
                    deliveredTimestamp = deliveredTimestamp,
                    guestName = guestName,
                    roomName = roomName,
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) insert
        insertOrder(
            Order(
                organizationId = localOrgId,
                hotelId = localHotelId,
                bedroomId = bedroomId,
                bookingId = bookingId,
                totalAmount = totalAmount,
                note = note,
                timestamp = timestamp,
                orderNumber = orderNumber,
                status = status,
                deliveredTimestamp = deliveredTimestamp,
                guestName = guestName,
                roomName = roomName,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }

    // -------------------- Aggregation --------------------
    data class OrderWithItems(
        @Embedded val order: Order,
        @Relation(
            parentColumn = "id",
            entityColumn = "orderId",
            entity = OrderItem::class
        )
        val items: List<OrderItem>
    )
}
