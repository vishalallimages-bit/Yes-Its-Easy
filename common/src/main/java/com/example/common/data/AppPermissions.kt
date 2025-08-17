package com.example.common.data

import com.example.common.data.entities.Permission

object AppPermissions {
    const val CAN_VIEW_BOOKINGS = "CAN_VIEW_BOOKINGS"
    const val CAN_TAKE_ORDER = "CAN_TAKE_ORDER"
    const val CAN_MANAGER_ORDERS = "CAN_MANAGE_ORDERS"
    const val CAN_VIEW_KDS = "CAN_VIEW_KDS"
    const val CAN_DO_BILLING = "CAN_VIEW_BILLING"
    const val CAN_CREATE_USER = "CAN_CREATE_USER"

    fun all(): List<Permission> = listOf(
        Permission(CAN_VIEW_BOOKINGS, "Bookings", "View Bookings"),
        Permission(CAN_TAKE_ORDER, "Take Order", "Take Order"),
        Permission(CAN_MANAGER_ORDERS, "Manage Order", "Manage Order"),
        Permission(CAN_VIEW_KDS, "KDS", "View KDS"),
        Permission(CAN_DO_BILLING, "Billing", "Do Billing"),
        Permission(CAN_CREATE_USER, "User", "Create User")
    )
}
