package com.example.kitchenexpert.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderWithItems
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*

class ManageOrdersViewModel(
    private val database: AppCommonDatabase,
    private val organizationId: Long,
    private val hotelId: Long
) : ViewModel() {

    private val orderDao = database.orderDao()

    private val _orders = MutableStateFlow<List<OrderWithItems>>(emptyList())
    val orders: StateFlow<List<OrderWithItems>> = _orders.asStateFlow()

    private val _revenue = MutableStateFlow<Double?>(null)
    val revenue: StateFlow<Double?> = _revenue.asStateFlow()

    // -- Fix: Only one collector active at a time! --
    private var loadOrdersJob: Job? = null

    fun loadCurrentOrders() {
        loadOrdersJob?.cancel()
        loadOrdersJob = viewModelScope.launch {
            orderDao.getCurrentOrdersForHotel(organizationId, hotelId)
                .collect { orders ->
                    val ordersWithItems = orders.map { order ->
                        val items = orderDao.getOrderItemsList(order.id)
                        OrderWithItems(order, items)
                    }
                    _orders.value = ordersWithItems
                    _revenue.value = null
                }
        }
    }

    fun loadCanceledOrders() {
        loadOrdersJob?.cancel()
        loadOrdersJob = viewModelScope.launch {
            orderDao.getCanceledOrdersForHotel(organizationId, hotelId)
                .collect { orders ->
                    val ordersWithItems = orders.map { order ->
                        val items = orderDao.getOrderItemsList(order.id)
                        OrderWithItems(order, items)
                    }
                    _orders.value = ordersWithItems
                    _revenue.value = null
                }
        }
    }

    fun loadDeliveredOrders() {
        loadOrdersJob?.cancel()
        loadOrdersJob = viewModelScope.launch {
            orderDao.getDeliveredOrdersForHotel(organizationId, hotelId)
                .collect { orders ->
                    val ordersWithItems = orders.map { order ->
                        val items = orderDao.getOrderItemsList(order.id)
                        OrderWithItems(order, items)
                    }
                    _orders.value = ordersWithItems
                    _revenue.value = ordersWithItems.sumOf { it.order.totalAmount }
                }
        }
    }

    fun loadOrdersForToday() {
        loadOrdersJob?.cancel()
        loadOrdersJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = now
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val startOfDay = calendar.timeInMillis
            val endOfDay = startOfDay + (24 * 60 * 60 * 1000) - 1

            orderDao.getTodaysOrdersForHotel(startOfDay, endOfDay, organizationId, hotelId)
                .collect { orders ->
                    val ordersWithItems = orders.map { order ->
                        val items = orderDao.getOrderItemsList(order.id)
                        OrderWithItems(order, items)
                    }
                    _orders.value = ordersWithItems
                    _revenue.value = ordersWithItems.sumOf { it.order.totalAmount }
                }
        }
    }

    fun cancelOrder(order: Order) {
        viewModelScope.launch {
            val updatedOrder = order.copy(status = "CANCELED")
            orderDao.updateOrder(updatedOrder)
            loadCurrentOrders()
        }
    }
}
