package com.example.common.data.dao

import androidx.room.*
import com.example.common.data.entities.Booking
import com.example.common.data.entities.BookingStatus
import com.example.common.data.PaymentStatus
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Dao
interface BookingDao {

    // -------- Existing API (kept) --------
    @Query("SELECT * FROM bookings WHERE organizationId = :organizationId AND hotelId = :hotelId")
    fun getAllBookingsForHotel(organizationId: Long, hotelId: Long): Flow<List<Booking>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooking(booking: Booking): Long
    @Update
    suspend fun updateBooking(booking: Booking)

    @Delete
    suspend fun deleteBooking(booking: Booking)

    @Query("""
        SELECT * FROM bookings 
        WHERE roomid = :roomId AND status = 'CHECKED_IN' 
          AND organizationId = :organizationId AND hotelId = :hotelId 
        LIMIT 1
    """)
    suspend fun getActiveBookingForRoom(roomId: Long, organizationId: Long, hotelId: Long): Booking?

    @Query("""
        SELECT guestName FROM bookings 
        WHERE roomid = :roomId AND status = 'CHECKED_IN' 
          AND organizationId = :organizationId AND hotelId = :hotelId 
        LIMIT 1
    """)
    fun getCheckedInGuestName(roomId: Long, organizationId: Long, hotelId: Long): Flow<String?>

    @Query("""
        SELECT guestName FROM bookings 
        WHERE roomid = :roomId AND status = 'CHECKED_IN' 
          AND organizationId = :organizationId AND hotelId = :hotelId 
        LIMIT 1
    """)
    suspend fun getCheckedInGuestNameNow(roomId: Long, organizationId: Long, hotelId: Long): String?

    @Query("""
        SELECT * FROM bookings 
        WHERE status = 'CHECKED_IN' AND organizationId = :organizationId AND hotelId = :hotelId
    """)
    suspend fun getAllCheckedInBookingsForHotel(organizationId: Long, hotelId: Long): List<Booking>

    // (Kept for compatibility if used elsewhere)
    @Query("""
        SELECT * FROM bookings 
        WHERE organizationId = :organizationId AND hotelId = :hotelId AND status = 'CHECKED_IN'
    """)
    suspend fun getAllCheckedInBookingsForOrganizationAndHotel(organizationId: Long, hotelId: Long): List<Booking>

    @Query("""
        UPDATE bookings 
        SET status = 'CHECKED_OUT' 
        WHERE id = :bookingId AND organizationId = :organizationId AND hotelId = :hotelId
    """)
    suspend fun checkoutBooking(bookingId: Int, organizationId: Long, hotelId: Long)

    @Query("SELECT * FROM bookings WHERE id = :bookingId AND organizationId = :organizationId AND hotelId = :hotelId")
    suspend fun getBookingById(organizationId: Long, hotelId: Long, bookingId: Long): Booking?


    // -------- Cloud helpers (new) --------
    @Query("SELECT * FROM bookings WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): Booking?

    @Query("DELETE FROM bookings WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)

    // Natural key: (org, hotel, roomId, checkInDate) — adjust if you prefer a different key
    @Query("""
        SELECT * FROM bookings 
        WHERE organizationId = :orgId AND hotelId = :hotelId 
          AND roomid = :roomId AND checkInDate = :checkInDate
        LIMIT 1
    """)
    suspend fun findByNaturalKey(
        orgId: Long,
        hotelId: Long,
        roomId: Long,
        checkInDate: Date
    ): Booking?

    /**
     * True upsert from cloud:
     * 1) If remoteId exists -> UPDATE.
     * 2) Else if natural key exists -> UPDATE + attach remoteId.
     * 3) Else INSERT.
     *
     * NOTE: Requires TypeConverters for Date & BookingStatus/PaymentStatus if you compare/store them as shown.
     */
    @Transaction
    suspend fun upsertFromRemote(
        remoteId: String,
        orgRemoteId: String,
        hotelRemoteId: String,
        localOrgId: Long,
        localHotelId: Long,
        guestName: String,
        guestMobile: String?,
        checkInDate: Date,
        checkOutDate: Date,
        numAdults: Int,
        numKids: Int,
        roomId: Long,
        roomIds: List<Long>?,
        finalPrice: Double,
        advancePaid: Double,
        balance: Double,
        paymentStatus: PaymentStatus,
        notes: String?,
        status: BookingStatus,
        updatedAt: Long
    ) {
        // 1) Prefer remoteId (stable)
        getByRemoteId(remoteId)?.let { existing ->
            updateBooking(
                existing.copy(
                    guestName = guestName,
                    guestMobile = guestMobile,
                    checkInDate = checkInDate,
                    checkOutDate = checkOutDate,
                    numAdults = numAdults,
                    numKids = numKids,
                    roomid = roomId,
                    roomids = roomIds,
                    finalPrice = finalPrice,
                    advancePaid = advancePaid,
                    balance = balance,
                    paymentStatus = paymentStatus,
                    notes = notes,
                    status = status,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // Guard: valid local FKs
        if (localOrgId <= 0L || localHotelId <= 0L) return

        // 2) Try natural key
        val natural = findByNaturalKey(localOrgId, localHotelId, roomId, checkInDate)
        if (natural != null) {
            updateBooking(
                natural.copy(
                    guestName = guestName,
                    guestMobile = guestMobile,
                    checkOutDate = checkOutDate,
                    numAdults = numAdults,
                    numKids = numKids,
                    roomids = roomIds,
                    finalPrice = finalPrice,
                    advancePaid = advancePaid,
                    balance = balance,
                    paymentStatus = paymentStatus,
                    notes = notes,
                    status = status,
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = hotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )
            )
            return
        }

        // 3) Insert
        insertBooking(
            Booking(
                organizationId = localOrgId,
                hotelId = localHotelId,
                guestName = guestName,
                guestMobile = guestMobile,
                checkInDate = checkInDate,
                checkOutDate = checkOutDate,
                numAdults = numAdults,
                numKids = numKids,
                roomid = roomId,
                roomids = roomIds,
                finalPrice = finalPrice,
                advancePaid = advancePaid,
                balance = balance,
                paymentStatus = paymentStatus,
                notes = notes,
                status = status,
                remoteId = remoteId,
                orgRemoteId = orgRemoteId,
                hotelRemoteId = hotelRemoteId,
                updatedAt = updatedAt,
                isDeleted = false
            )
        )
    }
}
