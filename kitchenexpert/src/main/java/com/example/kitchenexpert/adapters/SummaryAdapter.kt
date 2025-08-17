package com.example.kitchenexpert.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.FoodItem
import com.example.kitchenexpert.R
import java.util.Locale

class SummaryAdapter : ListAdapter<Pair<FoodItem, Int>, SummaryAdapter.ItemViewHolder>(ItemDiffCallback()) {

    class ItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val itemName: TextView = itemView.findViewById(R.id.item_name)
        private val itemQuantity: TextView = itemView.findViewById(R.id.item_qty)
        private val itemCost: TextView = itemView.findViewById(R.id.item_cost)
        private val itemTotal: TextView = itemView.findViewById(R.id.item_total)

        fun bind(item: Pair<FoodItem, Int>) {
            val (foodItem, quantity) = item
            itemName.text = foodItem.name
            itemQuantity.text = quantity.toString()
            itemCost.text = String.format(Locale.US, "₹%.2f", foodItem.cost)
            itemTotal.text = String.format(Locale.US, "₹%.2f", foodItem.cost * quantity)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_order_summary, parent, false)
        return ItemViewHolder(view)
    }

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ItemDiffCallback : DiffUtil.ItemCallback<Pair<FoodItem, Int>>() {
        override fun areItemsTheSame(oldItem: Pair<FoodItem, Int>, newItem: Pair<FoodItem, Int>): Boolean {
            return oldItem.first.id == newItem.first.id
        }

        override fun areContentsTheSame(oldItem: Pair<FoodItem, Int>, newItem: Pair<FoodItem, Int>): Boolean {
            return oldItem == newItem
        }
    }
}