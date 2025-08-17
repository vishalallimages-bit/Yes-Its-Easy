package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.common.data.entities.BillSettlement

@Dao
interface BillSettlementDao {
    @Insert
    suspend fun insertBill(bill: BillSettlement): Long

    @Query("SELECT * FROM bill_settlements WHERE organizationId = :organizationId AND hotelId = :hotelId ORDER BY settledAt DESC")
    suspend fun getAllBillsForHotel(organizationId: Long, hotelId: Long): List<BillSettlement>

    @Query("SELECT * FROM bill_settlements WHERE billType = :billType AND organizationId = :organizationId AND hotelId = :hotelId ORDER BY settledAt DESC")
    suspend fun getBillsByTypeForHotel(billType: String, organizationId: Long, hotelId: Long): List<BillSettlement>

    @Query("SELECT * FROM bill_settlements WHERE guestName LIKE '%' || :guestName || '%' AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun findBillsByGuestForHotel(guestName: String, organizationId: Long, hotelId: Long): List<BillSettlement>



}