package com.example.common.sync

import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.Ingredient
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem

/** Implemented by the app at runtime so common can call cloud sync without depending on app code. */
interface CloudSyncPort {
    // Hotels / Bedrooms
    fun pushHotel(hotel: Hotel)
    fun deleteHotel(remoteId: String)
    fun updateHotelRemoteContext(hotelRemoteId: String)

    fun pushBedroom(bedroom: Bedroom)
    fun deleteBedroom(remoteId: String)

    // Food categories
    fun pushCategory(category: FoodCategory)
    fun deleteCategoryByName(categoryName: String)

    // Food items
    fun pushFoodItem(item: FoodItem, categoryName: String)
    fun deleteFoodItem(remoteId: String)

    // Ingredients
    fun pushIngredient(ingredient: Ingredient, foodItemName: String, categoryName: String)
    fun deleteIngredient(remoteId: String)

    // Bookings
    fun pushBooking(booking: Booking)
    fun deleteBooking(remoteId: String)

    // Orders
    fun pushOrder(order: Order, items: List<OrderItem>)
    fun deleteOrder(remoteId: String)

    // Convenience overload: implementers don’t need to override this.
    fun pushOrder(order: Order) {
        pushOrder(order, emptyList())
    }
}

/** Global holder set by the app on dashboard start. */
object SyncBridge {
    @Volatile
    var port: CloudSyncPort? = null
}
