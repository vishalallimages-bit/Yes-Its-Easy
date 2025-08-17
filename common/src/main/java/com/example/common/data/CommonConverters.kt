package com.example.common.data


import androidx.room.TypeConverter
import java.util.Date

class CommonConverters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }

    @TypeConverter
    fun fromLongList(value: String?): List<Long>? {
        return value?.split(",")?.mapNotNull { it.toLongOrNull() }
    }

    @TypeConverter
    fun toLongList(list: List<Long>?): String? {
        return list?.joinToString(",")
    }
}