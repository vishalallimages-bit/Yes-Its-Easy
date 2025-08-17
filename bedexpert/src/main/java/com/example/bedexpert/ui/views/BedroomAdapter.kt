package com.example.bedexpert.ui.views

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.bedexpert.R
import com.example.common.data.entities.Bedroom
import com.example.common.data.dao.BookingDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BedroomAdapter(
    private var rooms: List<Bedroom>,
    private val bookingDao: BookingDao,
    private val coroutineScope: CoroutineScope,
    private val organizationId: Long,
    private val hotelId: Long, // ✅ Added hotelId
    private val onRoomClick: (Bedroom) -> Unit
) : RecyclerView.Adapter<BedroomAdapter.RoomViewHolder>() {

    class RoomViewHolder(
        view: View,
        private val bookingDao: BookingDao,
        private val coroutineScope: CoroutineScope,
        private val organizationId: Long,
        private val hotelId: Long // ✅ Added hotelId here too
    ) : RecyclerView.ViewHolder(view) {

        private val txtRoomName: TextView = view.findViewById(R.id.txtRoomName)
        private val txtGuestName: TextView = view.findViewById(R.id.txtGuestName)

        fun bind(room: Bedroom, onRoomClick: (Bedroom) -> Unit) {
            txtRoomName.text = room.roomName
            txtGuestName.text = "Loading..."
            coroutineScope.launch {
                val guest = withContext(Dispatchers.IO) {
                    bookingDao.getActiveBookingForRoom(room.roomid, organizationId, hotelId)?.guestName ?: "Available"
                }
                txtGuestName.text = guest
            }
            itemView.setOnClickListener { onRoomClick(room) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.bedexpert_item_bed, parent, false)
        return RoomViewHolder(view, bookingDao, coroutineScope, organizationId, hotelId) // ✅ Pass hotelId
    }

    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        val room = rooms[position]
        holder.bind(room, onRoomClick)
    }

    override fun getItemCount(): Int = rooms.size
}
