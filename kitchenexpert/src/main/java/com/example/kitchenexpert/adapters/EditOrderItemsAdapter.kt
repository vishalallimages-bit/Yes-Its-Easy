package com.example.kitchenexpert.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.DataRepository
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.OrderItem
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.databinding.ItemOrderSummaryBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class EditOrderItemsAdapter(
    private val items: List<OrderItem>,
    private val quantities: MutableList<Int>,
    private val repository: DataRepository,
    private val organizationId: Long, // <---- ADD THIS
    private val hotelId: Long,
    private val onQuantityChanged: (Int, Int) -> Unit
) : RecyclerView.Adapter<EditOrderItemsAdapter.ViewHolder>() {

    private val foodItemCache = mutableMapOf<Long, FoodItem?>()

    inner class ViewHolder(val binding: ItemOrderSummaryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemOrderSummaryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val orderItem = items[position]
        val quantity = quantities[position]
        with(holder.binding) {
            itemName.text = orderItem.name
            itemQty.text = quantity.toString()
            itemCost.text = String.format(Locale.US, "₹%.2f", orderItem.cost)
            itemTotal.text = String.format(Locale.US, "₹%.2f", orderItem.cost * quantity)

            root.setOnClickListener {
                CoroutineScope(Dispatchers.Main).launch {
                    val foodItem = getFoodItemForOrderItem(orderItem)
                    if (foodItem != null) {
                        (root.context as? MainActivity)?.showManualQuantityDialog(foodItem, quantity) { newQty ->
                            quantities[position] = newQty
                            onQuantityChanged(position, newQty)
                            notifyItemChanged(position)
                        }
                    } else {
                        // Fallback: Use OrderItemEntity data

                    }
                }
            }
        }
    }

    private suspend fun getFoodItemForOrderItem(orderItem: OrderItem): FoodItem? {
        return withContext(Dispatchers.IO) {
            if (foodItemCache.containsKey(orderItem.foodItemId)) {
                foodItemCache[orderItem.foodItemId]
            } else {
                val foodItem = repository.getFoodItemById(orderItem.foodItemId, organizationId, hotelId) // <--- FIXED
                foodItemCache[orderItem.foodItemId] = foodItem
                foodItem
            }
        }
    }


    override fun getItemCount(): Int = items.size
}