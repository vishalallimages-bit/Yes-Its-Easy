package com.example.common.data

import android.content.Context
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.BillNumberCounter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BillNumberManager {
    suspend fun getNextBillNumber(context: Context, hotelId: Long): String = withContext(Dispatchers.IO) {
        val db = AppCommonDatabase.getDatabase(context)
        val dao = db.billNumberCounterDao()

        val lastBillNumber = dao.getLastBillNumber(hotelId) ?: 0
        val nextBillNumber = lastBillNumber + 1

        dao.insertOrUpdate(BillNumberCounter(hotelId, nextBillNumber))

        "RB-${nextBillNumber.toString().padStart(4, '0')}"
    }
}