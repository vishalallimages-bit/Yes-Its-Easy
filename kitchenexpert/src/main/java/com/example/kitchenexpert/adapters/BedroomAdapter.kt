package com.example.kitchenexpert.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.BedroomWithGuest
import com.example.kitchenexpert.R

class BedroomAdapter(
    private val onClick: (BedroomWithGuest) -> Unit
) : ListAdapter<BedroomWithGuest, BedroomAdapter.BedroomViewHolder>(DiffCallback()) {

    class BedroomViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val roomText: TextView = itemView.findViewById(R.id.textViewRoomName)
        val guestText: TextView = itemView.findViewById(R.id.textViewGuestName)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BedroomViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bedroom, parent, false)
        return BedroomViewHolder(view)
    }

    override fun onBindViewHolder(holder: BedroomViewHolder, position: Int) {
        val item = getItem(position)
        holder.roomText.text = item.bedroom.roomName
        holder.guestText.text = item.guestName ?: "No guest"
        holder.itemView.setOnClickListener { onClick(item) }
    }

    class DiffCallback : DiffUtil.ItemCallback<BedroomWithGuest>() {
        override fun areItemsTheSame(oldItem: BedroomWithGuest, newItem: BedroomWithGuest) =
            oldItem.bedroom.roomid == newItem.bedroom.roomid

        override fun areContentsTheSame(oldItem: BedroomWithGuest, newItem: BedroomWithGuest) =
            oldItem == newItem
    }
}
