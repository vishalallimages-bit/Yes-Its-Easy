package com.example.bedexpert.ui.views

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.bedexpert.R

import androidx.recyclerview.widget.DiffUtil
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import java.util.Date

class RoomRowAdapter(
    private val context: Context,
    private var rooms: List<Bedroom>,
    private val bookings: List<Booking>,
    private val days: List<Date>,
    private val onBookingClick: (Long, Date, Booking?) -> Unit,
    private val onRoomClick: (Bedroom) -> Unit,
    private val onScroll: () -> Unit,
    private val todayIndex: Int
) : RecyclerView.Adapter<RoomRowAdapter.RoomRowViewHolder>() {

    inner class RoomRowViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtRoomName: TextView = itemView.findViewById(R.id.txtRoomName)
        val recyclerCells: RecyclerView = itemView.findViewById(R.id.recyclerCells)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomRowViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.bedexpert_item_room_row, parent, false)
        Log.e("RoomRowAdapter", "Creating view holder for room row")
        return RoomRowViewHolder(view)
    }

    override fun onBindViewHolder(holder: RoomRowViewHolder, position: Int) {
        val room = rooms[position]
        holder.txtRoomName.text = room.roomName
        Log.e("RoomRowAdapter", "Binding room: ${room.roomName}, bookings: ${bookings.map { "${it.guestName}: roomid=${it.roomid}, roomIds=${it.roomids}" }}")

        val cellAdapter = BookingCellAdapter(context, room, bookings, days, onBookingClick, todayIndex)
        holder.recyclerCells.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = cellAdapter
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dx != 0) onScroll()
                }
            })
        }
        Log.e("RoomRowAdapter", "Bound BookingCellAdapter for room: ${room.roomName}")
    }

    override fun getItemCount(): Int = rooms.size

    fun notifyCellsInserted(startPosition: Int, count: Int) {
        for (i in 0 until itemCount) {
            val holder = recyclerView?.findViewHolderForAdapterPosition(i) as? RoomRowViewHolder
            holder?.recyclerCells?.adapter?.notifyItemRangeInserted(startPosition, count)
            holder?.recyclerCells?.adapter?.notifyDataSetChanged()
            holder?.recyclerCells?.invalidate()
            Log.e("RoomRowAdapter", "Notified cells inserted for room index $i, start: $startPosition, count: $count")
        }
    }

    fun notifyCellsChanged(roomIndex: Int, startPosition: Int, count: Int) {
        val holder = recyclerView?.findViewHolderForAdapterPosition(roomIndex) as? RoomRowViewHolder
        if (holder != null) {
            holder.recyclerCells.adapter?.notifyItemRangeChanged(startPosition, count)
            holder.recyclerCells.adapter?.notifyDataSetChanged()
            holder.recyclerCells.invalidate()
            holder.recyclerCells.requestLayout()
            Log.e("RoomRowAdapter", "Notified cells changed for room index $roomIndex (room: ${rooms[roomIndex].roomName}), start: $startPosition, count: $count")
        } else {
            Log.e("RoomRowAdapter", "Holder not found for room index $roomIndex, forcing full refresh")
            notifyDataSetChanged()
            recyclerView?.invalidate()
            recyclerView?.requestLayout()
        }
    }

    fun updateRooms(oldRooms: List<Bedroom>, newRooms: List<Bedroom>) {
        val diffCallback = object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldRooms.size
            override fun getNewListSize(): Int = newRooms.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                oldRooms[oldItemPosition].roomid == newRooms[newItemPosition].roomid
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                oldRooms[oldItemPosition] == newRooms[newItemPosition]
        }
        val diffResult = DiffUtil.calculateDiff(diffCallback)
        rooms = newRooms
        diffResult.dispatchUpdatesTo(this)
        Log.e("RoomRowAdapter", "Updated rooms: ${rooms.map { it.roomName }}")
    }

    private var recyclerView: RecyclerView? = null

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        this.recyclerView = recyclerView
        Log.e("RoomRowAdapter", "Attached to RecyclerView")
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        this.recyclerView = null
        Log.e("RoomRowAdapter", "Detached from RecyclerView")
    }
}