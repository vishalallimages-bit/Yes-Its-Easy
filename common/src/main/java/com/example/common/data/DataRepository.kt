package com.example.common.data

import kotlinx.coroutines.flow.Flow
import androidx.room.Transaction
import com.example.common.data.dao.BedroomDao
import com.example.common.data.dao.BillSettlementDao
import com.example.common.data.dao.BookingDao
import com.example.common.data.dao.FoodCategoryDao
import com.example.common.data.dao.FoodMenuDao
import com.example.common.data.dao.HotelDao
import com.example.common.data.dao.OrderDao
import com.example.common.data.dao.OrderItemDao
import com.example.common.data.dao.OrganizationDao
import com.example.common.data.dao.RoleDao
import com.example.common.data.dao.UserDao
import com.example.common.data.entities.*
import com.example.common.sync.SyncBridge
import kotlinx.coroutines.flow.first

class DataRepository(
    val bedroomDao: BedroomDao,
    val bookingDao: BookingDao,
    val foodMenuDao: FoodMenuDao,
    val orderDao: OrderDao,
    val foodCategoryDao: FoodCategoryDao,
    val orderItemDao: OrderItemDao,
    val billSettlementDao: BillSettlementDao,
    val userDao: UserDao,
    val organizationDao: OrganizationDao,
    val hotelDao: HotelDao,
    val roleDao: RoleDao,
) {

    // --- Bedroom ---
    fun getAllRoomsFlow(organizationId: Long, hotelId: Long): Flow<List<Bedroom>> =
        bedroomDao.getAllBedroomsForHotel(organizationId, hotelId)

    suspend fun insertBedroom(bedroom: Bedroom): Result<Unit> = try {
        bedroomDao.insertBedroom(bedroom)
        SyncBridge.port?.pushBedroom(bedroom)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun updateBedroom(bedroom: Bedroom): Result<Unit> = try {
        bedroomDao.updateBedroom(bedroom)
        SyncBridge.port?.pushBedroom(bedroom)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun deleteBedroom(bedroom: Bedroom): Result<Unit> = try {
        val rid = bedroom.remoteId
        bedroomDao.deleteBedroom(bedroom)
        rid?.let { SyncBridge.port?.deleteBedroom(it) }
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun safeDeleteRole(role: Role): Result<Unit> {
        return try {
            if (role.name.uppercase() == "MANAGER") {
                Result.Error(Exception("Manager role cannot be deleted"))
            } else {
                roleDao.unsafeDeleteRole(role)
                Result.Success(Unit)
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    suspend fun seedManagerRoleIfMissing(organizationId: Long) {
        val managerRole = roleDao.getRoleByName("MANAGER", organizationId)
        if (managerRole == null) {
            roleDao.insertRole(Role(organizationId = organizationId, name = "MANAGER"))
        }
    }

    suspend fun getBedroomById(roomId: Long, organizationId: Long, hotelId: Long): Result<Bedroom?> = try {
        Result.Success(bedroomDao.getBedroomById(roomId, organizationId, hotelId))
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun getBedroomsByIds(roomIds: List<Long>, organizationId: Long, hotelId: Long): Result<List<Bedroom>> = try {
        Result.Success(bedroomDao.getBedroomsByIds(roomIds, organizationId, hotelId))
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun getBedroomsWithGuests(organizationId: Long, hotelId: Long): List<BedroomWithGuest> {
        val bedrooms = bedroomDao.getAllBedroomsForHotel(organizationId, hotelId).first()
        return bedrooms.map { bedroom ->
            val guestName = bookingDao.getCheckedInGuestNameNow(bedroom.roomid, organizationId, hotelId)
            BedroomWithGuest(bedroom, guestName)
        }
    }

    suspend fun generateBillNumber(organizationId: Long, hotelId: Long): String {
        val existingBills = billSettlementDao.getAllBillsForHotel(organizationId, hotelId)
        val nextNumber = existingBills.size + 1
        return "FB-%04d".format(nextNumber)
    }

    // --- Booking ---
    fun getAllBookingsFlow(organizationId: Long, hotelId: Long): Flow<List<Booking>> =
        bookingDao.getAllBookingsForHotel(organizationId, hotelId)

    suspend fun insertBooking(booking: Booking): Result<Unit> = try {
        bookingDao.insertBooking(booking)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun updateBooking(booking: Booking): Result<Unit> = try {
        bookingDao.updateBooking(booking)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun deleteBooking(booking: Booking): Result<Unit> = try {
        bookingDao.deleteBooking(booking)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun getActiveBookingForRoom(roomId: Long, organizationId: Long, hotelId: Long): Booking? {
        return bookingDao.getActiveBookingForRoom(roomId, organizationId, hotelId)
    }

    suspend fun getGuestNameForRoom(roomId: Long, organizationId: Long, hotelId: Long): String? {
        return bookingDao.getActiveBookingForRoom(roomId, organizationId, hotelId)?.guestName
    }

    // --- Food Category ---
    fun getAllFoodCategoriesFlow(organizationId: Long, hotelId: Long): Flow<List<FoodCategory>> =
        foodCategoryDao.getAllFoodCategoriesForHotel(organizationId, hotelId)

    suspend fun insertFoodCategory(category: FoodCategory): Result<Unit> = try {
        foodCategoryDao.insertFoodCategory(category)
        // push by name for deterministic doc id
        SyncBridge.port?.pushCategory(category)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun updateFoodCategory(category: FoodCategory): Result<Unit> = try {
        foodCategoryDao.updateFoodCategory(category)
        SyncBridge.port?.pushCategory(category)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun deleteFoodCategory(category: FoodCategory): Result<Unit> = try {
        // capture name before deletion
        val name = category.name
        foodCategoryDao.deleteFoodCategory(category)
        SyncBridge.port?.deleteCategoryByName(name)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Food Items ---
    fun getAllFoodItemsFlow(organizationId: Long, hotelId: Long): Flow<List<FoodItem>> =
        foodMenuDao.getAllFoodItemsForHotel(organizationId, hotelId)

    suspend fun insertFoodItem(foodItem: FoodItem): Result<Long> = try {
        val id = foodMenuDao.insertFoodItem(foodItem)
        val inserted = foodItem.copy(id = id)
        // find category name for push
        val cat = foodCategoryDao.getCategoryById(
            id = inserted.categoryId,
            orgId = inserted.organizationId,
            hotelId = inserted.hotelId
        )
        val catName = cat?.name ?: "Uncategorized"
        SyncBridge.port?.pushFoodItem(inserted, catName)
        Result.Success(id)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun updateFoodItem(foodItem: FoodItem): Result<Unit> = try {
        foodMenuDao.updateFoodItem(foodItem)
        val cat = foodCategoryDao.getCategoryById(
            id = foodItem.categoryId,
            orgId = foodItem.organizationId,
            hotelId = foodItem.hotelId
        )
        val catName = cat?.name ?: "Uncategorized"
        SyncBridge.port?.pushFoodItem(foodItem, catName)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun deleteFoodItem(foodItem: FoodItem): Result<Unit> = try {
        // fetch remote id (if present) before delete
        val existing = foodMenuDao.getFoodItemById(foodItem.id, foodItem.organizationId, foodItem.hotelId)
        val remoteId = existing?.remoteId
        foodMenuDao.deleteFoodItem(foodItem)
        remoteId?.let { SyncBridge.port?.deleteFoodItem(it) }
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun getFoodItemById(foodItemId: Long, organizationId: Long, hotelId: Long): FoodItem? = try {
        foodMenuDao.getFoodItemById(foodItemId, organizationId, hotelId)
    } catch (e: Exception) {
        null
    }

    // --- Ingredient ---
    fun getAllIngredientsFlow(organizationId: Long, hotelId: Long): Flow<List<Ingredient>> =
        foodMenuDao.getAllIngredientsForHotel(organizationId, hotelId)

    suspend fun insertIngredient(ingredient: Ingredient): Result<Unit> = try {
        foodMenuDao.insertIngredient(ingredient)
        // resolve foodItem + category names to push
        val fi = foodMenuDao.getFoodItemById(ingredient.foodItemId, ingredient.organizationId, ingredient.hotelId)
        val cat = fi?.let { foodCategoryDao.getCategoryById(it.categoryId, it.organizationId, it.hotelId) }
        if (fi != null && cat != null) {
            SyncBridge.port?.pushIngredient(ingredient, fi.name, cat.name)
        }
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun updateIngredient(ingredient: Ingredient): Result<Unit> = try {
        foodMenuDao.updateIngredient(ingredient)
        val fi = foodMenuDao.getFoodItemById(ingredient.foodItemId, ingredient.organizationId, ingredient.hotelId)
        val cat = fi?.let { foodCategoryDao.getCategoryById(it.categoryId, it.organizationId, it.hotelId) }
        if (fi != null && cat != null) {
            SyncBridge.port?.pushIngredient(ingredient, fi.name, cat.name)
        }
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun deleteIngredient(ingredient: Ingredient): Result<Unit> = try {
        val rid = ingredient.remoteId
        foodMenuDao.deleteIngredient(ingredient)
        rid?.let { SyncBridge.port?.deleteIngredient(it) }
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun deleteIngredientsForFoodItem(foodItemId: Long, organizationId: Long, hotelId: Long): Result<Unit> = try {
        foodMenuDao.deleteIngredientsByFoodItemId(foodItemId, organizationId, hotelId)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Orders ---
    fun getAllOrdersFlow(organizationId: Long, hotelId: Long): Flow<List<Order>> =
        orderDao.getAllOrdersForHotel(organizationId, hotelId)

    suspend fun getOrderCount(organizationId: Long, hotelId: Long): Int =
        orderDao.getOrderCountForHotel(organizationId, hotelId)

    // INSERT: write locally + push to cloud (with items)
    suspend fun insertOrder(order: Order, orderItems: List<OrderItem>): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val toInsert = order.copy(updatedAt = now, isDeleted = false)
        val orderId = orderDao.insertOrder(toInsert)
        val withId = toInsert.copy(id = orderId)
        val itemsWithOrderId = orderItems.map { it.copy(orderId = orderId) }
        orderItemDao.insertOrderItems(itemsWithOrderId)
        // push to Firestore
        SyncBridge.port?.pushOrder(withId, itemsWithOrderId)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // UPDATE: write locally + push to cloud (no line items)
    suspend fun updateOrder(order: Order): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val updated = order.copy(updatedAt = now, isDeleted = false)
        orderDao.updateOrder(updated)
        // push to Firestore
        SyncBridge.port?.pushOrder(updated)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // UPDATE WITH ITEMS: write locally + push to cloud (with items)
    @Transaction
    suspend fun updateOrderWithItems(order: Order, orderItems: List<OrderItem>): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val updated = order.copy(updatedAt = now, isDeleted = false)
        orderDao.updateOrder(updated)
        orderItemDao.deleteOrderItemsByOrderId(order.id)
        val itemsWithOrderId = orderItems.map { it.copy(orderId = order.id) }
        orderItemDao.insertOrderItems(itemsWithOrderId)
        // push to Firestore
        SyncBridge.port?.pushOrder(updated, itemsWithOrderId)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun insertOrderItem(orderItem: OrderItem): Result<Unit> = try {
        orderItemDao.insertOrderItem(orderItem)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun updateOrderItem(orderItem: OrderItem): Result<Unit> = try {
        orderItemDao.updateOrderItem(orderItem)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun deleteOrderItem(orderItem: OrderItem): Result<Unit> = try {
        orderItemDao.deleteOrderItem(orderItem)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }
    fun getOrderItems(orderId: Long): Flow<List<OrderItem>> = orderItemDao.getOrderItems(orderId)
    suspend fun getOrderItemsByOrderId(orderId: Long): Result<List<OrderItem>> = try {
        val orderItems = orderItemDao.getOrderItemsByOrderId(orderId)
        Result.Success(orderItems)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun getOrderWithItems(orderId: Long, organizationId: Long, hotelId: Long): Result<OrderDao.OrderWithItems> = try {
        val orderWithItems = orderDao.getOrderWithItems(orderId, organizationId, hotelId)
        Result.Success(orderWithItems)
    } catch (e: Exception) {
        Result.Error(e)
    }
    suspend fun getOrderItemById(itemId: Long): Result<OrderItem?> = try {
        val orderItem = orderItemDao.getOrderItemById(itemId)
        Result.Success(orderItem)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Bills ---
    suspend fun getAllBills(organizationId: Long, hotelId: Long): Result<List<BillSettlement>> = try {
        Result.Success(billSettlementDao.getAllBillsForHotel(organizationId, hotelId))
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun settleFoodBill(
        guestName: String,
        roomName: String,
        roomId: Long,
        selectedOrders: List<Order>,
        discount: Double,
        organizationId: Long,
        hotelId: Long,
        generatedBy: String? = null
    ): Result<String> {
        return try {
            val subtotal    = selectedOrders.sumOf { it.totalAmount }
            val grandTotal  = (subtotal - discount).coerceAtLeast(0.0)
            val orderIdsStr = selectedOrders.joinToString(",") { it.id.toString() }

            val existing = billSettlementDao
                .getAllBillsForHotel(organizationId, hotelId)
                .any { it.billType == "FOOD" && it.orderIds == orderIdsStr }
            if (existing) {
                return Result.Error(Exception("Bill already exists for those orders"))
            }

            val billNumber = generateBillNumber(organizationId, hotelId)
            val bill = BillSettlement(
                guestName      = guestName,
                roomName       = roomName,
                roomId         = roomId,
                billType       = "FOOD",
                orderIds       = orderIdsStr,
                subtotal       = subtotal,
                discount       = discount,
                grandTotal     = grandTotal,
                settledAt      = System.currentTimeMillis(),
                generatedBy    = generatedBy ?: "System",
                organizationId = organizationId,
                hotelId        = hotelId,
                billNumber     = billNumber
            )
            billSettlementDao.insertBill(bill)

            // Mark each order as delivered locally + push to cloud
            val now = System.currentTimeMillis()
            selectedOrders.forEach { order ->
                val delivered = order.copy(status = "DELIVERED", deliveredTimestamp = now, updatedAt = now, isDeleted = false)
                orderDao.updateOrder(delivered)
                SyncBridge.port?.pushOrder(delivered)
            }

            Result.Success(billNumber)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    // --- Room Bills ---
    suspend fun settleRoomBill(
        booking: Booking,
        roomName: String,
        organizationId: Long,
        hotelId: Long,
        generatedBy: String? = null
    ): Result<Long> = try {
        val billNumber = "RB-${System.currentTimeMillis()}"
        val bill = BillSettlement(
            guestName     = booking.guestName,
            roomName      = roomName,
            roomId        = booking.roomid,
            billType      = "ROOM",
            orderIds      = "",
            subtotal      = booking.finalPrice,
            discount      = 0.0,
            grandTotal    = booking.finalPrice,
            settledAt     = System.currentTimeMillis(),
            generatedBy   = generatedBy ?: "System",
            organizationId= organizationId,
            hotelId       = hotelId,
            billNumber    = billNumber
        )
        val id = billSettlementDao.insertBill(bill)
        Result.Success(id)
    } catch (e: Exception) {
        Result.Error(e)
    }

    suspend fun getRoomBillSettlement(
        booking: Booking,
        roomName: String,
        organizationId: Long,
        hotelId: Long
    ): Result<BillSettlement?> = try {
        val bills = billSettlementDao.getAllBillsForHotel(organizationId, hotelId)
        val found = bills.firstOrNull {
            it.billType == "ROOM" &&
                    it.roomName == roomName &&
                    it.guestName == booking.guestName
        }
        Result.Success(found)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Users ---
    fun getAllUsersFlow(organizationId: Long): Flow<List<User>> =
        userDao.getAllUsersFlow(organizationId)

    suspend fun login(username: String, password: String, organizationId: Long): User? =
        userDao.login(username, password, organizationId)

    suspend fun countUsers(organizationId: Long): Int =
        userDao.countUsers(organizationId)

    suspend fun insertUser(user: User): Result<Unit> = try {
        userDao.insertUser(user)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Organization ---
    suspend fun insertOrganization(org: Organization): Long = organizationDao.insert(org)

    suspend fun getOrganizationById(id: Long): Organization? = organizationDao.getOrganizationById(id)
    fun getAllOrganizations(): Flow<List<Organization>> = organizationDao.getAllOrganizations()

    // --- Hotel ---
    suspend fun insertHotel(hotel: Hotel): Long = hotelDao.insert(hotel)
    suspend fun updateHotel(hotel: Hotel) = hotelDao.update(hotel)
    suspend fun deleteHotel(hotel: Hotel) = hotelDao.delete(hotel)

    fun getHotelsForOrganization(orgId: Long): Flow<List<Hotel>> = hotelDao.getHotelsForOrganization(orgId)
    suspend fun getHotelById(hotelId: Long): Result<Hotel> = try {
        val hotel = hotelDao.getHotelById(hotelId)
        if (hotel != null) Result.Success(hotel)
        else Result.Error(Exception("Hotel not found"))
    } catch (e: Exception) {
        Result.Error(e)
    }

    // Password recovery
    suspend fun getUserByEmail(email: String): User? =
        userDao.getUserByEmail(email)

    suspend fun updatePassword(email: String, newPassword: String): Result<Unit> = try {
        userDao.updatePassword(email, newPassword)
        Result.Success(Unit)
    } catch (e: Exception) {
        Result.Error(e)
    }

    // --- Helper Result ---
    sealed class Result<out T> {
        data class Success<out T>(val data: T) : Result<T>()
        data class Error(val exception: Exception) : Result<Nothing>()
    }
}
