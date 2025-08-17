package com.example.kitchenexpert.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.dao.FoodMenuDao
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Ingredient
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import com.example.common.sync.SyncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    private val database: AppCommonDatabase,
    val organizationId: Long,
    val hotelId: Long
) : ViewModel() {

    val repository = DataRepository(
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

    // Categorized food items by org + hotel
    val categorizedFoodItems: StateFlow<List<FoodMenuDao.CategorizedFoodItems>> =
        database.foodMenuDao()
            .getCategorizedFoodItemsForHotel(organizationId, hotelId)
            .stateIn(
                viewModelScope,
                kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    private val _orderTotals = MutableStateFlow(Pair(0.0, 0.0))
    val orderTotals: StateFlow<Pair<Double, Double>> = _orderTotals

    // Food Category
    suspend fun insertFoodCategory(category: FoodCategory) =
        repository.insertFoodCategory(category.copy(organizationId = organizationId, hotelId = hotelId))

    suspend fun updateFoodCategory(category: FoodCategory) =
        repository.updateFoodCategory(category.copy(organizationId = organizationId, hotelId = hotelId))

    suspend fun deleteFoodCategory(category: FoodCategory) =
        repository.deleteFoodCategory(category.copy(organizationId = organizationId, hotelId = hotelId))

    // Food Item
    suspend fun insertFoodItem(foodItem: FoodItem) =
        repository.insertFoodItem(foodItem.copy(organizationId = organizationId, hotelId = hotelId))

    suspend fun updateFoodItem(foodItem: FoodItem) =
        repository.updateFoodItem(foodItem.copy(organizationId = organizationId, hotelId = hotelId))

    suspend fun deleteFoodItem(foodItem: FoodItem) =
        repository.deleteFoodItem(foodItem.copy(organizationId = organizationId, hotelId = hotelId))

    // Ingredient
    suspend fun insertIngredient(ingredient: Ingredient) =
        repository.insertIngredient(ingredient.copy(organizationId = organizationId, hotelId = hotelId))

    suspend fun deleteIngredientsForFoodItem(foodItemId: Long) =
        repository.deleteIngredientsForFoodItem(foodItemId, organizationId, hotelId)

    fun updateOrderTotals(quantities: Map<Long, Int>) {
        viewModelScope.launch(Dispatchers.Default) {
            var totalItemCost = 0.0
            var totalGst = 0.0
            categorizedFoodItems.value.forEach { category ->
                category.items?.forEach { item ->
                    val qty = quantities[item.id] ?: 0
                    if (qty > 0) {
                        val itemTotal = item.cost * qty
                        val gstAmount = itemTotal * (item.gst / 100.0)
                        totalItemCost += itemTotal
                        totalGst += gstAmount
                    }
                }
            }
            _orderTotals.value = totalItemCost to totalGst
        }
    }

    enum class OrderStatus { RECEIVED, DELIVERED, CANCELED }

    fun placeOrder(
        bedroomId: Long,
        quantities: Map<Long, Int>,
        bookingId: Int,
        note: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val timestamp = System.currentTimeMillis()
                val orderCount = repository.getOrderCount(organizationId, hotelId) + 1
                val orderNumber = "ORD-${orderCount.toString().padStart(3, '0')}"
                val orderItems = mutableListOf<OrderItem>()
                var totalAmount = 0.0

                quantities.forEach { (itemId, qty) ->
                    if (qty > 0) {
                        val item = repository.getFoodItemById(itemId, organizationId, hotelId) ?: return@forEach
                        val itemTotal = item.cost * qty
                        val gstAmount = itemTotal * (item.gst / 100.0)
                        orderItems.add(
                            OrderItem(
                                orderId = 0,
                                foodItemId = item.id,
                                quantity = qty,
                                name = item.name,
                                cost = item.cost,
                                gst = item.gst,
                                hsnCode = item.hsnCode
                            )
                        )
                        totalAmount += itemTotal + gstAmount
                    }
                }

                if (orderItems.isEmpty()) {
                    withContext(Dispatchers.Main) { onError("No valid items selected") }
                    return@launch
                }

                val guestName = repository.getGuestNameForRoom(bedroomId, organizationId, hotelId) ?: "Guest"
                val roomResult = repository.getBedroomById(bedroomId, organizationId, hotelId)
                val roomName = (roomResult as? DataRepository.Result.Success)?.data?.roomName ?: "Room $bedroomId"

                val activeBooking = repository.getActiveBookingForRoom(bedroomId, organizationId, hotelId)
                val resolvedBookingId = activeBooking?.id ?: bookingId

                val order = Order(
                    id = 0,
                    organizationId = organizationId,
                    hotelId = hotelId,
                    bedroomId = bedroomId,
                    bookingId = resolvedBookingId,
                    guestName = guestName,
                    roomName = roomName,
                    totalAmount = totalAmount,
                    note = note,
                    timestamp = timestamp,
                    orderNumber = orderNumber,
                    status = OrderStatus.RECEIVED.name,
                    deliveredTimestamp = null
                )

                when (val result = repository.insertOrder(order, orderItems)) {
                    is DataRepository.Result.Success -> {
                        // 🔹 Push to Firestore after saving locally
                        val saved = database.orderDao()
                            .findByNaturalKey(organizationId, hotelId, orderNumber)
                        if (saved != null) {
                            SyncBridge.port?.pushOrder(saved, orderItems)
                        }
                        withContext(Dispatchers.Main) {
                            onSuccess("Order for $roomName placed successfully")
                        }
                    }
                    is DataRepository.Result.Error -> withContext(Dispatchers.Main) {
                        onError("Failed to place order: ${result.exception.message}")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onError("Failed to place order: ${e.message}") }
            }
        }
    }

    fun updateOrder(
        order: Order,
        quantities: Map<Long, Int>,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var totalAmount = 0.0
                val orderItems = mutableListOf<OrderItem>()

                quantities.forEach { (itemId, qty) ->
                    if (qty > 0) {
                        val item = repository.getFoodItemById(itemId, organizationId, hotelId) ?: return@forEach
                        val itemTotal = item.cost * qty
                        val gstAmount = itemTotal * (item.gst / 100.0)
                        orderItems.add(
                            OrderItem(
                                orderId = order.id,
                                foodItemId = item.id,
                                quantity = qty,
                                name = item.name,
                                cost = item.cost,
                                gst = item.gst,
                                hsnCode = item.hsnCode
                            )
                        )
                        totalAmount += itemTotal + gstAmount
                    }
                }

                val updatedOrder = order.copy(
                    totalAmount = totalAmount,
                    organizationId = organizationId,
                    hotelId = hotelId,
                    note = order.note
                )

                when (val result = repository.updateOrderWithItems(updatedOrder, orderItems)) {
                    is DataRepository.Result.Success -> {
                        // 🔹 Push updated order to Firestore
                        SyncBridge.port?.pushOrder(updatedOrder, orderItems)
                        withContext(Dispatchers.Main) {
                            onSuccess("Order ${order.orderNumber} updated successfully")
                        }
                    }
                    is DataRepository.Result.Error -> withContext(Dispatchers.Main) {
                        onError("Failed to update order: ${result.exception.message}")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onError("Failed to update order: ${e.message}") }
            }
        }
    }
}
