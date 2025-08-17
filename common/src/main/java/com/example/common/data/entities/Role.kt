package com.example.common.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "roles",
    indices = [
        Index(
            value = ["organizationId", "name"],
            unique = true
        )
    ]
)
data class Role(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val organizationId: Long,
    val name: String // e.g. "Receptionist", "Waiter", etc
)
