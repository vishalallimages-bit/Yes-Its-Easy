package com.example.kitchenexpert.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.OrderItem
import com.example.kitchenexpert.databinding.ItemKdsOrderBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class KdsOrder(
    val id: Long,
    val orderNumber: String,
    val bedroomId: Long, // Changed from bedroomName
    val items: List<Pair<OrderItem, Int>>,
    val note: String,
    val status: String,
    val timestamp: Long,
    val deliveredTimestamp: Long?,
    val guestName: String,
    val roomName: String
)

class KdsOrderAdapter(
    private val context: Context,
    private val onStatusUpdate: (KdsOrder, String) -> Unit
) : ListAdapter<KdsOrder, KdsOrderAdapter.OrderViewHolder>(OrderDiffCallback()) {

    private val timeFormat = SimpleDateFormat("d'th' MMMM yyyy", Locale.US)

    class OrderViewHolder(
        private val binding: ItemKdsOrderBinding,
        private val context: Context,
        private val timeFormat: SimpleDateFormat,
        private val onStatusUpdate: (KdsOrder, String) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(order: KdsOrder) {
            binding.textOrderNumber.text = "Order ${order.orderNumber}        ${timeFormat.format(Date(order.timestamp))}"

            binding.textRoomTime.text = "Room: ${order.roomName}        ${SimpleDateFormat("h:mm a", Locale.US).format(Date(order.timestamp))}"//replaced line to display room name

            binding.textItems.text = order.items.joinToString("\n") { (item, qty) ->
                if (qty > 0) "$qty ${item.name}" else ""
            }.trim().ifEmpty { "No items available" }
            binding.textNote.text = order.note.ifEmpty { "" }

            // ✅ Set guest name if present
            binding.textGuestName.text = "Guest: ${order.guestName ?: "-"}"

            // Set button states based on order status
            binding.buttonReceived.isEnabled = order.status != "RECEIVED"
            binding.buttonPreparing.isEnabled = order.status == "RECEIVED"
            binding.buttonDelivered.isEnabled = order.status == "PREPARING"

            // Apply colors to buttons
            listOf(binding.buttonReceived, binding.buttonPreparing, binding.buttonDelivered).forEach { button ->
                if (button.isEnabled) {
                    button.backgroundTintList = ContextCompat.getColorStateList(context, android.R.color.holo_blue_light)
                } else {
                    button.backgroundTintList = ContextCompat.getColorStateList(context, android.R.color.darker_gray)
                }
            }

            // Set button click listeners
            binding.buttonReceived.setOnClickListener {
                onStatusUpdate(order, "RECEIVED")
            }
            binding.buttonPreparing.setOnClickListener {
                onStatusUpdate(order, "PREPARING")
            }
            binding.buttonDelivered.setOnClickListener {
                onStatusUpdate(order, "DELIVERED")
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderViewHolder {
        val binding = ItemKdsOrderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return OrderViewHolder(binding, context, timeFormat, onStatusUpdate)
    }

    override fun onBindViewHolder(holder: OrderViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class OrderDiffCallback : DiffUtil.ItemCallback<KdsOrder>() {
        override fun areItemsTheSame(oldItem: KdsOrder, newItem: KdsOrder): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: KdsOrder, newItem: KdsOrder): Boolean {
            return oldItem == newItem
        }
    }
}
