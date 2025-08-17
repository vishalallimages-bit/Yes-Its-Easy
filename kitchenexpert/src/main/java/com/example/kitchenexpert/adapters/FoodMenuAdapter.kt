package com.example.kitchenexpert.adapters

import android.annotation.SuppressLint
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.FoodItem
import com.example.common.data.dao.FoodMenuDao
import com.example.kitchenexpert.databinding.ItemCategoryHeaderBinding
import com.example.kitchenexpert.databinding.ItemFoodMenuBinding
import java.util.Locale

class FoodMenuAdapter(
    private val onQuantityChanged: (FoodItem, Int) -> Unit,
    private val onCategoryClick: (FoodMenuDao.CategorizedFoodItems) -> Unit,
    private val onFoodItemClick: (FoodItem) -> Unit,
    private val onManualQuantityInput: ((FoodItem, Int, (Int) -> Unit) -> Unit)? = null,
    private val onTotalAmountChanged: (() -> Unit)? = null,
    private val showQuantityPicker: Boolean,
    private val preSelectedQuantities: Map<Long, Int>? = null   // <--- ADDED
) : ListAdapter<Any, RecyclerView.ViewHolder>(ItemDiffCallback()) {

    companion object {
        private const val TYPE_CATEGORY = 0
        private const val TYPE_FOOD_ITEM = 1
    }

    class ItemDiffCallback : DiffUtil.ItemCallback<Any>() {
        override fun areItemsTheSame(oldItem: Any, newItem: Any): Boolean {
            return when {
                oldItem is FoodMenuDao.CategorizedFoodItems && newItem is FoodMenuDao.CategorizedFoodItems ->
                    oldItem.id == newItem.id
                oldItem is FoodItem && newItem is FoodItem ->
                    oldItem.id == newItem.id
                else -> false
            }
        }

        @SuppressLint("DiffUtilEquals")
        override fun areContentsTheSame(oldItem: Any, newItem: Any): Boolean {
            return oldItem == newItem
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when (val item = getItem(position)) {
            is FoodMenuDao.CategorizedFoodItems -> TYPE_CATEGORY
            is FoodItem -> TYPE_FOOD_ITEM
            else -> {
                Log.e("FoodMenuAdapter", "Invalid item type at position $position: ${item.javaClass}")
                throw IllegalArgumentException("Invalid item type at position $position")
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            TYPE_CATEGORY -> {
                val binding = ItemCategoryHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                CategoryViewHolder(binding)
            }
            TYPE_FOOD_ITEM -> {
                val binding = ItemFoodMenuBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                FoodItemViewHolder(binding)
            }
            else -> throw IllegalArgumentException("Invalid view type: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is CategoryViewHolder -> holder.bind(getItem(position) as FoodMenuDao.CategorizedFoodItems)
            is FoodItemViewHolder -> holder.bind(getItem(position) as FoodItem)
        }
    }

    inner class CategoryViewHolder(private val binding: ItemCategoryHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(category: FoodMenuDao.CategorizedFoodItems) {
            binding.categoryName.text = category.name
            binding.root.setOnClickListener { onCategoryClick(category) }
        }
    }

    inner class FoodItemViewHolder(private val binding: ItemFoodMenuBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(foodItem: FoodItem) {
            binding.itemName.text = foodItem.name
            binding.itemCost.text = String.format(Locale.US, "₹%.2f", foodItem.cost)
            val finalPrice = foodItem.cost * (1 + foodItem.gst / 100.0)
            binding.itemFinalPrice.text = String.format(Locale.US, "₹%.2f", finalPrice)
            binding.quantitySelector.visibility = if (showQuantityPicker) View.VISIBLE else View.GONE

            if (showQuantityPicker) {
                // === QUANTITY PREFILL LOGIC ===
                val prefilledQty = preSelectedQuantities?.get(foodItem.id) ?: 0
                binding.quantityText.text = Editable.Factory.getInstance().newEditable(prefilledQty.toString())

                binding.btnIncrement.setOnClickListener {
                    val currentQty = binding.quantityText.text.toString().toIntOrNull() ?: 0
                    val newQty = currentQty + 1
                    binding.quantityText.text = Editable.Factory.getInstance().newEditable(newQty.toString())
                    onQuantityChanged(foodItem, newQty)
                    onTotalAmountChanged?.invoke()
                }

                binding.btnDecrement.setOnClickListener {
                    val currentQty = binding.quantityText.text.toString().toIntOrNull() ?: 0
                    if (currentQty > 0) {
                        val newQty = currentQty - 1
                        binding.quantityText.text = Editable.Factory.getInstance().newEditable(newQty.toString())
                        onQuantityChanged(foodItem, newQty)
                        onTotalAmountChanged?.invoke()
                    }
                }

                binding.quantityText.setOnClickListener {
                    val currentQty = binding.quantityText.text.toString().toIntOrNull() ?: 0
                    onManualQuantityInput?.invoke(foodItem, currentQty) { newQty ->
                        binding.quantityText.text = Editable.Factory.getInstance().newEditable(newQty.toString())
                        onQuantityChanged(foodItem, newQty)
                        onTotalAmountChanged?.invoke()
                    }
                }

                binding.quantityText.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        val qty = s.toString().toIntOrNull() ?: 0
                        if (qty >= 0) {
                            onQuantityChanged(foodItem, qty)
                            onTotalAmountChanged?.invoke()
                        } else {
                            binding.quantityText.text = Editable.Factory.getInstance().newEditable("0")
                            onQuantityChanged(foodItem, 0)
                            onTotalAmountChanged?.invoke()
                        }
                    }
                })
            }

            binding.root.setOnClickListener { onFoodItemClick(foodItem) }
        }
    }
}
