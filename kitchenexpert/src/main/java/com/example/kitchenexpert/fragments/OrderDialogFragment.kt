package com.example.kitchenexpert.fragments

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.PdfUtils
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.databinding.DialogOrderSummaryBinding
import com.example.kitchenexpert.adapters.EditOrderItemsAdapter
import com.example.kitchenexpert.adapters.SummaryAdapter
import com.example.kitchenexpert.viewmodel.MainViewModel
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

class OrderDialogFragment : DialogFragment() {

    private var _binding: DialogOrderSummaryBinding? = null
    private val binding get() = _binding!!

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId")
            ?: (activity as? MainActivity)?.organizationId
            ?: throw IllegalStateException("organizationId required")
    }

    private val hotelId: Long by lazy {
        arguments?.getLong("hotelId")
            ?: requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
                .takeIf { it != -1L }
            ?: throw IllegalStateException("hotelId required")
    }

    private val mainViewModel: MainViewModel by activityViewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    AppCommonDatabase.Companion.getDatabase(requireContext()),
                    organizationId, hotelId
                ) as T
            }
        }
    }

    private var bedroom: Bedroom? = null
    private var quantities: Map<Long, Int> = emptyMap()
    private var note: String = ""
    private var dialogType: String = TYPE_SUMMARY
    private var order: Order? = null
    private var bookingId: Int = 0
    private var orderPlacedCallback: (() -> Unit)? = null
    private var hotel: Hotel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            bedroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                it.getParcelable(BEDROOM_KEY, Bedroom::class.java)
            } else {
                @Suppress("DEPRECATION")
                it.getParcelable(BEDROOM_KEY)
            }
            @Suppress("UNCHECKED_CAST")
            quantities = it.getSerializable(QUANTITIES_KEY) as? Map<Long, Int> ?: emptyMap()
            note = it.getString(NOTE_KEY) ?: ""
            dialogType = it.getString(DIALOG_TYPE_KEY) ?: TYPE_SUMMARY
            order = it.getSerializable(ORDER_KEY) as? Order
            bookingId = it.getInt(BOOKING_ID_KEY, 0)
        }
    }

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
        when (dialogType) {
            TYPE_SUMMARY -> setupOrderSummary()
            TYPE_EDIT -> setupEditOrder()
        }
    }

    private fun buildSelectedOrderItemsAndQuantities(): Pair<List<OrderItem>, List<Int>> {
        val selectedOrderItems = mutableListOf<OrderItem>()
        val quantitiesList = mutableListOf<Int>()
        val categories = mainViewModel.categorizedFoodItems.value ?: emptyList()

        categories.forEach { category ->
            category.items?.forEach { foodItem ->
                val qty = quantities[foodItem.id] ?: 0
                if (qty > 0) {
                    selectedOrderItems.add(
                        OrderItem(
                            orderId = 0,
                            foodItemId = foodItem.id,
                            name = foodItem.name,
                            hsnCode = foodItem.hsnCode,
                            cost = foodItem.cost,
                            gst = foodItem.gst,
                            quantity = qty
                        )
                    )
                    quantitiesList.add(qty)
                }
            }
        }
        return selectedOrderItems to quantitiesList
    }

    private fun setupOrderSummary() {
        binding.summaryTitle.text = "Order Summary for Room ${bedroom?.roomName}"
        displayOrderDetails()
        binding.btnPlaceOrder.text = "Place Order"
        binding.btnPlaceOrder.setOnClickListener {
            note = binding.noteInput.text.toString()
            mainViewModel.placeOrder(
                bedroomId = bedroom!!.roomid,
                quantities = quantities,
                note = note,
                bookingId = bookingId,
                onSuccess = {
                    // === Generate/Print KOT after placing order ===
                    val (selectedOrderItems, quantitiesList) = buildSelectedOrderItemsAndQuantities()
                    PdfUtils.generateKot(
                        context = requireContext(),
                        bedroom = bedroom!!,
                        orderItems = selectedOrderItems,
                        quantities = quantitiesList,
                        note = note // Original note or leave blank
                    )
                    PdfUtils.sharePdf(requireContext(), "KOT.pdf")

                    Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show()
                    orderPlacedCallback?.invoke()
                    dismiss()
                },
                onError = {
                    Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show()
                }
            )
        }
        binding.cancelButton.text = "Cancel"
        binding.cancelButton.setOnClickListener { dismiss() }
    }

    private fun setupEditOrder() {
        binding.summaryTitle.text = "Edit Order for Room ${bedroom?.roomName ?: "Unknown"}"
        if (order == null) {
            Snackbar.make(binding.root, "Error: Order not found", Snackbar.LENGTH_SHORT).show()
            dismiss()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val orderItems = try {
                AppCommonDatabase.Companion.getDatabase(requireContext()).orderDao().getOrderItems(order!!.id).first()
            } catch (e: Exception) {
                Log.e("OrderDialogFragment", "Error fetching order items: ${e.message}")
                Snackbar.make(binding.root, "Failed to load order items", Snackbar.LENGTH_SHORT).show()
                dismiss()
                return@launch
            }

            if (orderItems.isEmpty()) {
                Snackbar.make(binding.root, "No items to edit", Snackbar.LENGTH_SHORT).show()
                dismiss()
                return@launch
            }

            val orderQuantities = orderItems.map { it.quantity }.toMutableList()
            binding.summaryRecyclerView.layoutManager = LinearLayoutManager(requireContext())
            val adapter = EditOrderItemsAdapter(
                items = orderItems,
                quantities = orderQuantities,
                repository = mainViewModel.repository,
                organizationId = mainViewModel.organizationId,
                hotelId = hotelId,
                onQuantityChanged = { position, newQty ->
                    orderQuantities[position] = newQty
                    updateEditTotals(orderItems, orderQuantities)
                }
            )
            binding.summaryRecyclerView.adapter = adapter

            binding.noteInput.setText(order?.note ?: "")
            updateEditTotals(orderItems, orderQuantities)

            binding.btnPlaceOrder.text = "Save Changes"
            binding.btnPlaceOrder.setOnClickListener {
                note = binding.noteInput.text.toString()
                val updatedQuantities = orderItems.mapIndexed { index, item ->
                    item.foodItemId to orderQuantities[index]
                }.toMap().filter { it.value > 0 }

                mainViewModel.updateOrder(order!!, updatedQuantities,
                    onSuccess = {
                        // === Generate AMENDED KOT ===
                        val amendedOrderItems = orderItems.mapIndexed { idx, item ->
                            item.copy(quantity = orderQuantities[idx])
                        }
                        PdfUtils.generateKot(
                            context = requireContext(),
                            bedroom = bedroom ?: getBedroomForOrder(order!!),
                            orderItems = amendedOrderItems,
                            quantities = orderQuantities,
                            note = note,
                            kotTitle = "AMENDED ORDER",
                            orderNumber = order?.orderNumber
                        )
                        PdfUtils.sharePdf(requireContext(), "KOT_${order?.orderNumber}.pdf")

                        Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show()
                        dismiss()
                    },
                    onError = {
                        Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show()
                    }
                )
            }

            binding.cancelButton.text = "Cancel"
            binding.cancelButton.setOnClickListener { dismiss() }

            // === Amended KOT button (Optional, can trigger separately if you want a manual button) ===
            // If you want a separate KOT button:
            /*
            binding.btnKot.visibility = View.VISIBLE
            binding.btnKot.setOnClickListener {
                val amendedOrderItems = orderItems.mapIndexed { idx, item ->
                    item.copy(quantity = orderQuantities[idx])
                }
                PdfUtils.generateKot(
                    context = requireContext(),
                    bedroom = bedroom ?: getBedroomForOrder(order!!),
                    orderItems = amendedOrderItems,
                    quantities = orderQuantities,
                    note = note,
                    kotTitle = "AMENDED ORDER",
                    orderNumber = order?.orderNumber
                )
                PdfUtils.sharePdf(requireContext(), "KOT_${order?.orderNumber}.pdf")
            }
            */
        }
    }

    private fun getBedroomForOrder(order: Order): Bedroom {
        // You may want to load bedroom details from DB if not available
        return bedroom ?: Bedroom(
            roomid = order.bedroomId,
            organizationId = organizationId,
            hotelId = hotelId,
            roomName = "Room M${order.bedroomId}"
        )
    }

    private fun displayOrderDetails() {
        binding.summaryRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        val adapter = SummaryAdapter()
        binding.summaryRecyclerView.adapter = adapter

        var totalItemCost = 0.0
        var totalGst = 0.0
        val selectedItems = mutableListOf<Pair<FoodItem, Int>>()

        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.categorizedFoodItems.collect { categories ->
                selectedItems.clear()
                totalItemCost = 0.0
                totalGst = 0.0
                categories.forEach { category ->
                    category.items?.forEach { item ->
                        val qty = quantities[item.id] ?: 0
                        if (qty > 0) {
                            selectedItems.add(item to qty)
                            val itemTotal = item.cost * qty
                            val gstAmount = itemTotal * (item.gst / 100.0)
                            totalItemCost += itemTotal
                            totalGst += gstAmount
                        }
                    }
                }

                adapter.submitList(selectedItems)

                val finalAmount = totalItemCost + totalGst
                binding.totalAmount.text = String.Companion.format(
                    Locale.US,
                    "Total Item Cost: ₹%.2f\nTotal GST: ₹%.2f\nFinal Amount: ₹%.2f",
                    totalItemCost,
                    totalGst,
                    finalAmount
                )
            }
        }
    }

    private fun updateEditTotals(items: List<OrderItem>, quantities: List<Int>) {
        var totalItemCost = 0.0
        var totalGst = 0.0
        items.forEachIndexed { index, item ->
            val qty = quantities.getOrElse(index) { 0 }
            val itemTotal = item.cost * qty
            val gstAmount = itemTotal * (item.gst / 100.0)
            totalItemCost += itemTotal
            totalGst += gstAmount
        }
        val finalAmount = totalItemCost + totalGst
        binding.totalAmount.text = String.Companion.format(
            Locale.US,
            "Total Item Cost: ₹%.2f\nTotal GST: ₹%.2f\nFinal Amount: ₹%.2f",
            totalItemCost,
            totalGst,
            finalAmount
        )
    }

    fun setOrderPlacedCallback(callback: () -> Unit) {
        orderPlacedCallback = callback
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val BEDROOM_KEY = "bedroom_key"
        const val QUANTITIES_KEY = "quantities_key"
        const val NOTE_KEY = "note_key"
        const val DIALOG_TYPE_KEY = "dialog_type_key"
        const val ORDER_KEY = "order_key"
        const val BOOKING_ID_KEY = "booking_id"

        const val TYPE_SUMMARY = "summary"
        const val TYPE_EDIT = "edit"

        fun newInstance(
            bedroom: Bedroom?,
            quantities: Map<Long, Int>,
            dialogType: String,
            bookingId: Int,
            note: String = "",
            order: Order? = null
        ) = OrderDialogFragment().apply {
            arguments = Bundle().apply {
                putParcelable(BEDROOM_KEY, bedroom)
                putSerializable(QUANTITIES_KEY, HashMap(quantities))
                putString(NOTE_KEY, note)
                putString(DIALOG_TYPE_KEY, dialogType)
                putInt(BOOKING_ID_KEY, bookingId)
                if (order != null) putSerializable(ORDER_KEY, order)
            }
        }
    }
}