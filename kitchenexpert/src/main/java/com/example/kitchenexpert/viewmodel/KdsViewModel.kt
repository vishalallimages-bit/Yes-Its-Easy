package com.example.kitchenexpert.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.kitchenexpert.adapters.KdsOrder
import com.example.common.sync.SyncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

class KdsViewModel(
    private val database: AppCommonDatabase,
    private val organizationId: Long,
    private val hotelId: Long
) : ViewModel() {

    private val repository = DataRepository(
        bedroomDao = database.bedroomDao(),
        bookingDao = database.bookingDao(),
        foodMenuDao = database.foodMenuDao(),
        orderDao = database.orderDao(),
        foodCategoryDao = database.foodCategoryDao(),
        orderItemDao = database.orderItemDao(),
        billSettlementDao = database.billSettlementDao(),
        userDao = database.userDao(),
        organizationDao = database.organizationDao(),
        hotelDao = database.hotelDao(),
        roleDao = database.roleDao()
    )

    // Stream of active (not delivered / not canceled) orders for this hotel
    val activeOrders: Flow<List<KdsOrder>> =
        // If your DataRepository exposes the DAO directly, this line matches your file:
        repository.orderDao.getCurrentOrdersForHotel(organizationId, hotelId)
            .map { orders ->
                orders.mapNotNull { order ->
                    val itemsResult = repository.getOrderItemsByOrderId(order.id)
                    val orderItems = (itemsResult as? DataRepository.Result.Success)?.data ?: emptyList()
                    KdsOrder(
                        id = order.id,
                        bedroomId = order.bedroomId,
                        items = orderItems.map { it to it.quantity },
                        note = order.note ?: "",
                        status = order.status,
                        timestamp = order.timestamp,
                        orderNumber = order.orderNumber,
                        deliveredTimestamp = order.deliveredTimestamp,
                        guestName = order.guestName,
                        roomName = order.roomName
                    )
                }
            }
            .flowOn(Dispatchers.IO)

    /**
     * Called by KDS when chef changes status (e.g. "PREPARING" -> "DELIVERED" or "CANCELED").
     * We:
     *  1) Load the order (with items) so we keep existing data.
     *  2) Update status locally, bump updatedAt, set deliveredTimestamp only when DELIVERED.
     *  3) Push to Firestore so other devices see it.
     */
    fun updateOrderStatus(orderId: Long, newStatus: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.getOrderWithItems(orderId, organizationId, hotelId)
            val order = (result as? DataRepository.Result.Success)?.data?.order ?: return@launch

            val now = System.currentTimeMillis()
            val deliveredTs =
                if (newStatus.equals("DELIVERED", ignoreCase = true)) now else null

            val updated = order.copy(
                status = newStatus,
                deliveredTimestamp = deliveredTs,
                updatedAt = now,       // <<< important to prevent stale remote overwrites
                isDeleted = false
            )

            // 1) Local DB update (notifies observers in KDS UI)
            repository.updateOrder(updated)

            // 2) Cloud push (so other devices / Firestore get the new status)
            // If you don't have items handy here, the default pushOrder(order) is fine.
            SyncBridge.port?.pushOrder(updated)
        }
    }
}
