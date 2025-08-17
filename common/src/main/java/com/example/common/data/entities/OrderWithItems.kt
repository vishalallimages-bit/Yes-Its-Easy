package com.example.common.data.entities

data class OrderWithItems(
    val order: Order,
    val items: List<OrderItem>
)