package com.example.common.data.entities

data class BedroomWithGuest(
    val bedroom: Bedroom,
    val guestName: String? // null if no one is checked in
)