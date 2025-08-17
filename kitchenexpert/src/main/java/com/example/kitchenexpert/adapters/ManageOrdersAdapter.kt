package com.example.kitchenexpert.adapters

import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.OrderWithItems
import com.example.kitchenexpert.databinding.ItemManageOrderBinding
import java.text.SimpleDateFormat
import java.util.*

class ManageOrdersAdapter(
    private val currentTab: () -> String,
    private val onActionClick: (OrderWithItems, String) -> Unit
) : ListAdapter<OrderWithItems, ManageOrdersAdapter.OrderViewHolder>(OrderDiffCallback()) {

    inner class OrderViewHolder(private val binding: ItemManageOrderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(orderWithItems: OrderWithItems) {
            val order = orderWithItems.order
            binding.textOrderNumber.text = order.orderNumber
            val roomName = if (order.roomName.isNullOrBlank()) "Room M${order.bedroomId}" else order.roomName
            val dateFormat = SimpleDateFormat("d'th' MMMM yyyy, hh:mm a", Locale.US)
            binding.textRoomTime.text = "$roomName, ${dateFormat.format(Date(order.timestamp))}"
            binding.textGuestName.text = "Guest: ${order.guestName.ifBlank { "-" }}"
            binding.textItems.text = if (orderWithItems.items.isNotEmpty()) {
                orderWithItems.items
                    .filter { it.quantity > 0 }
                    .joinToString("\n") { item -> "${item.quantity} x ${item.name}" }
            } else {
                "No items available"
            }
            binding.textTotalAmount.text = String.format(Locale.US, "₹%.2f", order.totalAmount)
            binding.textStatus.text = order.status

            // Delivery time for DELIVERED orders
            binding.textDeliveryTime.visibility =
                if (order.status == "DELIVERED" && order.deliveredTimestamp != null) {
                    order.deliveredTimestamp?.let { delivered ->
                        val deliveryTimeMin = (delivered - order.timestamp) / (1000 * 60)
                        binding.textDeliveryTime.text = "Delivery Time: $deliveryTimeMin min"
                        View.VISIBLE
                    } ?: View.GONE
                } else {
                    View.GONE
                }

            // Only show action buttons for RECEIVED and TODAY tabs (and not delivered/canceled)
            if ((order.status == "RECEIVED" || currentTab() == "TODAY") && order.status != "DELIVERED" && order.status != "CANCELED") {
                binding.actionButtonsContainer.visibility = View.VISIBLE

                // Edit Order
                binding.buttonEdit.setOnClickListener { onActionClick(orderWithItems, "edit") }

                // Cancel Order (with confirmation)
                binding.buttonCancel.setOnClickListener {
                    AlertDialog.Builder(binding.root.context)
                        .setTitle("Cancel Order")
                        .setMessage("Are you sure you want to cancel this order?")
                        .setPositiveButton("Yes") { _, _ -> onActionClick(orderWithItems, "cancel") }
                        .setNegativeButton("No", null)
                        .show()
                }

                // Print/Share KOT
                binding.buttonKot.setOnClickListener { onActionClick(orderWithItems, "kot") }

            } else {
                binding.actionButtonsContainer.visibility = View.GONE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderViewHolder {
        val binding = ItemManageOrderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return OrderViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OrderViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class OrderDiffCallback : DiffUtil.ItemCallback<OrderWithItems>() {
        override fun areItemsTheSame(oldItem: OrderWithItems, newItem: OrderWithItems): Boolean {
            return oldItem.order.orderNumber == newItem.order.orderNumber
        }
        override fun areContentsTheSame(oldItem: OrderWithItems, newItem: OrderWithItems): Boolean {
            return oldItem == newItem
        }
    }
}
