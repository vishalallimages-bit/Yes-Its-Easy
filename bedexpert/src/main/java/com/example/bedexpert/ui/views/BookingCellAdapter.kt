package com.example.bedexpert.ui.views

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.bedexpert.R
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.common.data.PaymentStatus
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.*

class BookingCellAdapter(
    private val context: Context,
    private val bedroom: Bedroom,
    private val bookings: List<Booking>,
    private val days: List<Date>,
    private val onBookingClick: (Long, Date, Booking?) -> Unit,
    private val todayIndex: Int
) : RecyclerView.Adapter<BookingCellAdapter.CellViewHolder>() {

    private val sdf = SimpleDateFormat("yyyyMMdd", Locale.getDefault())

    init {
        setHasStableIds(true)
    }

    class CellViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cellLayout: FrameLayout = view.findViewById(R.id.cellLayout)
        val colorView: View = view.findViewById(R.id.colorView)
        val txtGuestName: TextView = view.findViewById(R.id.txtGuestName)
        val imgStatusBadge: ImageView? = view.findViewById(R.id.imgStatusBadge)
    }

    override fun getItemId(position: Int): Long {
        // Unique ID: roomid + day's epoch
        return (bedroom.roomid * 1_000_000_000L) + days[position].time
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CellViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.bedexpert_item_booking_cell, parent, false)
        val holder = CellViewHolder(view)

        holder.cellLayout.setOnClickListener {
            val position = holder.adapterPosition
            if (position != RecyclerView.NO_POSITION) {
                val date = days[position]
                val booking = bookings.find { booking ->
                    val checkIn = booking.checkInDate.time
                    val checkOut = booking.checkOutDate.time
                    val dateTime = date.time
                    val isRoomMatch = booking.roomid == bedroom.roomid || booking.roomids?.contains(bedroom.roomid) == true
                    isRoomMatch && dateTime >= checkIn && dateTime < checkOut
                }
                onBookingClick(bedroom.roomid, date, booking)
            }
        }
        return holder
    }

    override fun onBindViewHolder(holder: CellViewHolder, position: Int) {
        val date = days[position]
        val localDate = date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
        val dateStr = sdf.format(date)

        val booking = bookings.find { booking ->
            val checkInStr = sdf.format(booking.checkInDate)
            val checkOutStr = sdf.format(booking.checkOutDate)
            val isRoomMatch = booking.roomid == bedroom.roomid || booking.roomids?.contains(bedroom.roomid) == true
            isRoomMatch && dateStr >= checkInStr && dateStr < checkOutStr
        }

        when {
            booking != null -> {
                holder.txtGuestName.text = booking.guestName
                holder.colorView.setBackgroundColor(
                    ContextCompat.getColor(
                        context,
                        when (booking.paymentStatus) {
                            PaymentStatus.FULLY_PAID -> R.color.bedexpert_green
                            PaymentStatus.PARTIALLY_PAID -> R.color.bedexpert_yellow
                            PaymentStatus.NOT_PAID -> R.color.bedexpert_red
                        }
                    )
                )
                // Show a badge/icon for checked-in/checked-out
                holder.imgStatusBadge?.let {
                    it.visibility = View.VISIBLE
                    it.setImageResource(
                        if (booking.status.name == "CHECKED_IN") R.drawable.ic_check_circle_24
                        else R.drawable.ic_door_open_24
                    )
                }
            }
            position == todayIndex -> {
                holder.colorView.setBackgroundColor(ContextCompat.getColor(context, R.color.bedexpert_very_light_grey))
                holder.txtGuestName.text = "Available"
                holder.imgStatusBadge?.visibility = View.GONE
            }
            localDate.dayOfWeek.value == 5 || localDate.dayOfWeek.value == 6 -> {
                holder.colorView.setBackgroundColor(ContextCompat.getColor(context, R.color.bedexpert_very_light_grey))
                holder.txtGuestName.text = "Available"
                holder.imgStatusBadge?.visibility = View.GONE
            }
            else -> {
                holder.txtGuestName.text = "Available"
                holder.colorView.setBackgroundColor(ContextCompat.getColor(context, R.color.bedexpert_white))
                holder.imgStatusBadge?.visibility = View.GONE
            }
        }
        holder.itemView.invalidate()
    }

    override fun getItemCount(): Int = days.size
}
