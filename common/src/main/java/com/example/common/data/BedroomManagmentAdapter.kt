package com.example.common.data

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.common.R
import com.example.common.data.entities.Bedroom


class BedroomManagementAdapter(private val onBedroomClick: (Bedroom) -> Unit) :
    RecyclerView.Adapter<BedroomManagementAdapter.BedroomViewHolder>() {

    private var bedrooms: List<Bedroom> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BedroomViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bedroom_management, parent, false)
        return BedroomViewHolder(view)
    }

    override fun onBindViewHolder(holder: BedroomViewHolder, position: Int) {
        holder.bind(bedrooms[position])
    }

    override fun getItemCount(): Int = bedrooms.size

    fun submitList(newBedrooms: List<Bedroom>) {
        bedrooms = newBedrooms
        notifyDataSetChanged()
    }

    inner class BedroomViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val bedroomNameTextView: TextView = itemView.findViewById(R.id.bedroom_name_text_view)

        fun bind(bedroom: Bedroom) {
            bedroomNameTextView.text = bedroom.roomName
            itemView.setOnClickListener { onBedroomClick(bedroom) }
        }
    }
}