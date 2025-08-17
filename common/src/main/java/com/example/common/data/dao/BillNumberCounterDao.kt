package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.common.data.entities.BillNumberCounter

@Dao
interface BillNumberCounterDao {
    @Query("SELECT lastBillNumber FROM bill_number_counter WHERE hotelId = :hotelId")
    suspend fun getLastBillNumber(hotelId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(counter: BillNumberCounter)
}