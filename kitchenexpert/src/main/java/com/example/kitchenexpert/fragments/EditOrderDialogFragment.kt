package com.example.kitchenexpert.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.PdfUtils
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import com.example.kitchenexpert.databinding.DialogOrderSummaryBinding
import com.example.kitchenexpert.adapters.FoodMenuAdapter
import com.example.kitchenexpert.viewmodel.MainViewModel
import com.google.android.material.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.collections.iterator

class EditOrderDialogFragment : DialogFragment() {

    private var _binding: DialogOrderSummaryBinding? = null
    private val binding get() = _binding!!

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId") ?: throw IllegalStateException("organizationId required")
    }
    private val hotelId: Long by lazy {
        arguments?.getLong("hotelId") ?: throw IllegalStateException("hotelId required")
    }
    private val order: Order by lazy {
        requireArguments().getSerializable("order") as Order
    }
    private var orderItems: List<OrderItem> = emptyList()

    // Keeps track of updated quantities for all menu items (foodItemId to qty)
    private val quantities: MutableMap<Long, Int> = mutableMapOf()

    private val mainViewModel: MainViewModel by activityViewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    AppCommonDatabase.Companion.getDatabase(requireContext()),
                    organizationId,
                    hotelId
                ) as T
            }
        }
    }

    // --- MODERN FULL-SCREEN DIALOG: THE FUTURE-PROOF WAY ---
    override fun onCreate(savedInstanceState: Bundle?) {
        setStyle(STYLE_NORMAL, R.style.Theme_Material3_Light_NoActionBar)
        super.onCreate(savedInstanceState)
        @Suppress("UNCHECKED_CAST")
        orderItems = requireArguments().getSerializable("order_items") as? ArrayList<OrderItem> ?: emptyList()
        // Pre-fill quantity map
        orderItems.forEach { orderItem -> quantities[orderItem.foodItemId] = orderItem.quantity }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        dialog?.window?.setBackgroundDrawableResource(android.R.color.white)
    }
    // -------------------------------------------------------

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogOrderSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.summaryTitle.text = "Edit Order #${order.orderNumber}"

        // Set up RecyclerView with FoodMenuAdapter (with pre-selected quantities)
        binding.summaryRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        val adapter = FoodMenuAdapter(
            onQuantityChanged = { foodItem, qty ->
                quantities[foodItem.id] = qty
                updateTotals()
            },
            onCategoryClick = {},
            onFoodItemClick = {},
            onManualQuantityInput = null,
            onTotalAmountChanged = { updateTotals() },
            showQuantityPicker = true,
            preSelectedQuantities = quantities   // <<--- THIS DOES THE TRICK!
        )
        binding.summaryRecyclerView.adapter = adapter

        // Load all food menu items (by category) and submit to adapter
        viewLifecycleOwner.lifecycleScope.launch {
            val foodMenuDao = AppCommonDatabase.Companion.getDatabase(requireContext()).foodMenuDao()
            val categories = withContext(Dispatchers.IO) {
                foodMenuDao.getCategorizedFoodItemsForHotel(organizationId, hotelId)
                    .let { it.firstOrNull() ?: emptyList() }
            }
            // Flat list for category headers and items (if needed)
            val flatList: List<Any> = categories.flatMap { cat ->
                val items = cat.items ?: emptyList()
                listOf(cat as Any) + items.map { it as Any }
            }
            adapter.submitList(flatList)
            updateTotals()
        }

        binding.noteInput.setText(order.note ?: "")

        // Save button: updates order and generates amended KOT
        binding.btnPlaceOrder.text = "Save Changes"
        binding.btnPlaceOrder.setOnClickListener {
            saveEditedOrder()
        }
        binding.cancelButton.text = "Cancel"
        binding.cancelButton.setOnClickListener { dismiss() }
    }

    private fun updateTotals() {
        // Optional: sum up totals and update the UI
        viewLifecycleOwner.lifecycleScope.launch {
            val db = AppCommonDatabase.Companion.getDatabase(requireContext())
            val foodMenuDao = db.foodMenuDao()
            var totalItemCost = 0.0
            var totalGst = 0.0
            for ((foodItemId, qty) in quantities) {
                if (qty > 0) {
                    val foodItem = withContext(Dispatchers.IO) {
                        foodMenuDao.getFoodItemById(foodItemId, organizationId, hotelId)
                    }
                    if (foodItem != null) {
                        val itemTotal = foodItem.cost * qty
                        val gstAmount = itemTotal * (foodItem.gst / 100.0)
                        totalItemCost += itemTotal
                        totalGst += gstAmount
                    }
                }
            }
            val finalAmount = totalItemCost + totalGst
            binding.totalAmount.text = String.Companion.format(
                Locale.US,
                "Total Item Cost: ₹%.2f\nTotal GST: ₹%.2f\nFinal Amount: ₹%.2f",
                totalItemCost, totalGst, finalAmount
            )
        }
    }

    private fun saveEditedOrder() {
        val updatedQuantities = quantities.filter { it.value > 0 }
        if (updatedQuantities.isEmpty()) {
            Toast.makeText(requireContext(), "Please select at least one item", Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val db = AppCommonDatabase.Companion.getDatabase(requireContext())
            val orderDao = db.orderDao()
            val foodMenuDao = db.foodMenuDao()
            // Build new OrderItem list from updated quantities
            val newOrderItems = updatedQuantities.map { (foodItemId, qty) ->
                val foodItem = withContext(Dispatchers.IO) {
                    foodMenuDao.getFoodItemById(foodItemId, organizationId, hotelId)
                } ?: return@launch
                OrderItem(
                    orderId = order.id,
                    foodItemId = foodItemId,
                    name = foodItem.name,
                    hsnCode = foodItem.hsnCode,
                    cost = foodItem.cost,
                    gst = foodItem.gst,
                    quantity = qty
                )
            }

            withContext(Dispatchers.IO) {
                // -- DELETE previous order items, insert new ones --
                orderDao.deleteOrderItemsForOrder(order.id)
                newOrderItems.forEach { orderDao.insertOrderItem(it) }
                // Optionally update the note
                orderDao.updateOrder(order.copy(note = binding.noteInput.text.toString()))
            }

            // Generate Amended KOT with the same order number
            val bedroom = withContext(Dispatchers.IO) {
                db.bedroomDao().getBedroomById(order.bedroomId, organizationId, hotelId)
            }
            if (bedroom != null) {
                PdfUtils.generateKot(
                    context = requireContext(),
                    bedroom = bedroom,
                    orderItems = newOrderItems,
                    quantities = newOrderItems.map { it.quantity },
                    note = "Amended Order"
                )
            }
            Toast.makeText(requireContext(), "Order updated and KOT generated.", Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(
            order: Order,
            orderItems: List<OrderItem>,
            organizationId: Long,
            hotelId: Long
        ): EditOrderDialogFragment {
            val fragment = EditOrderDialogFragment()
            val args = Bundle()
            args.putSerializable("order", order)
            args.putSerializable("order_items", ArrayList(orderItems))
            args.putLong("organizationId", organizationId)
            args.putLong("hotelId", hotelId)
            fragment.arguments = args
            return fragment
        }
    }
}