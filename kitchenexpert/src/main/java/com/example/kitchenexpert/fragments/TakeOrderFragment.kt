package com.example.kitchenexpert.fragments

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.dao.FoodMenuDao
import com.example.common.data.entities.Bedroom
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.R
import com.example.kitchenexpert.databinding.FragmentTakeOrderBinding
import com.example.kitchenexpert.adapters.FoodMenuAdapter
import com.example.kitchenexpert.viewmodel.MainViewModel
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class TakeOrderFragment : Fragment() {

    private var _binding: FragmentTakeOrderBinding? = null
    private val binding get() = _binding!!

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId")
            ?: (activity as? MainActivity)?.organizationId
            ?: throw IllegalStateException("organizationId required")
    }

    private val hotelId: Long by lazy {
        arguments?.getLong("hotelId")
            ?: (activity as? MainActivity)?.hotelId
            ?: requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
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

    private val quantities = mutableMapOf<Long, Int>()
    private var source: String? = null

    // Tracks categories and selection
    private var allCategories: List<FoodMenuDao.CategorizedFoodItems> = emptyList()
    private var currentCategoryId: Long? = null // null = All Items selected

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
        source = arguments?.getString("source")
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTakeOrderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Full-screen behavior
        activity?.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            val controller = WindowInsetsControllerCompat(this, view)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // Get Bedroom
        val bedroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arguments?.getParcelable("bedroom", Bedroom::class.java)
        } else {
            @Suppress("DEPRECATION")
            arguments?.getParcelable("bedroom")
        } ?: run {
            Snackbar.make(binding.root, "Error: Room not found", Snackbar.LENGTH_SHORT).show()
            parentFragmentManager.popBackStack()
            return
        }

        binding.roomName.text = "Take Order for ${bedroom.roomName}"

        // Set up Food Menu RecyclerView
        binding.foodMenuRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        val adapter = FoodMenuAdapter(
            onQuantityChanged = { foodItem, newQuantity ->
                quantities[foodItem.id] = newQuantity
                mainViewModel.updateOrderTotals(quantities)
            },
            onCategoryClick = {},
            onFoodItemClick = {},
            onManualQuantityInput = { foodItem, current, callback ->
                (activity as? MainActivity)?.showManualQuantityDialog(foodItem, current, callback)
            },
            onTotalAmountChanged = { mainViewModel.updateOrderTotals(quantities) },
            showQuantityPicker = true
        )
        binding.foodMenuRecyclerView.adapter = adapter

        // Collect menu categories and build bar
        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.categorizedFoodItems.collectLatest { categorizedItems ->
                if (categorizedItems == null) {
                    Snackbar.make(binding.root, "Error loading menu", Snackbar.LENGTH_SHORT).show()
                    return@collectLatest
                }
                allCategories = categorizedItems
                buildCategoryCardsUI()
                // Show All Items by default
                showAllItems(adapter)
                currentCategoryId = null
                highlightSelectedCategory(null)
            }
        }

        binding.btnAllItems.setOnClickListener {
            showAllItems(adapter)
            currentCategoryId = null
            highlightSelectedCategory(null)
        }

        // Totals
        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.orderTotals.collectLatest { totals ->
                binding.totalItemCost.text = String.Companion.format(Locale.US, "Total Item Cost: ₹%.2f", totals.first)
                binding.totalGst.text = String.Companion.format(Locale.US, "Total GST: ₹%.2f", totals.second)
                binding.finalAmount.text = String.Companion.format(Locale.US, "Final Amount: ₹%.2f", totals.first + totals.second)
            }
        }

        // Proceed button
        binding.btnProceedToSummary.setOnClickListener {
            val validQuantities = quantities.filter { it.value > 0 }
            if (validQuantities.isNotEmpty()) {
                viewLifecycleOwner.lifecycleScope.launch {
                    val booking = mainViewModel.repository.getActiveBookingForRoom(
                        bedroom.roomid, mainViewModel.organizationId, hotelId
                    )
                    if (booking == null) {
                        Snackbar.make(binding.root, "No active booking for this room!", Snackbar.LENGTH_SHORT).show()
                        return@launch
                    }
                    val bookingId = booking.id
                    val dialogFragment = OrderDialogFragment.newInstance(
                        bedroom,
                        validQuantities,
                        dialogType = OrderDialogFragment.TYPE_SUMMARY,
                        bookingId = bookingId
                    )
                    dialogFragment.setOrderPlacedCallback {
                        (activity as? MainActivity)?.showManageOrders()
                    }
                    dialogFragment.show(parentFragmentManager, OrderDialogFragment.TYPE_SUMMARY)
                }
            } else {
                Snackbar.make(binding.root, "Please select at least one item", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    /** Build the dynamic category cards as buttons */
    private fun buildCategoryCardsUI() {
        val container = binding.categoryCardContainer
        container.removeAllViews()
        for (category in allCategories) {
            val btn = Button(requireContext())
            btn.text = category.name
            btn.textSize = 15f
            btn.setTypeface(null, Typeface.BOLD)
            btn.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.colorPrimary)
            btn.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
            btn.setPadding(38, 12, 38, 12)
            btn.isAllCaps = false
            btn.setOnClickListener {
                showCategoryItems(category)
                currentCategoryId = category.id
                highlightSelectedCategory(category.id)
            }
            container.addView(btn)
        }
    }

    /** Highlight selected category or All Items button */
    private fun highlightSelectedCategory(selectedCategoryId: Long?) {
        // Highlight dynamic category buttons
        val container = binding.categoryCardContainer
        for (i in 0 until container.childCount) {
            val btn = container.getChildAt(i) as Button
            if (allCategories.getOrNull(i)?.id == selectedCategoryId) {
                btn.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.colorAccent)
            } else {
                btn.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.colorPrimary)
            }
        }
        // Highlight All Items button
        val btnAllItems = binding.btnAllItems
        if (selectedCategoryId == null) {
            btnAllItems.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.colorAccent)
        } else {
            btnAllItems.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.colorPrimary)
        }
    }

    /** Shows all items grouped by category headings */
    private fun showAllItems(adapter: FoodMenuAdapter) {
        val allItems: List<Any> = allCategories.flatMap { cat ->
            val items = cat.items ?: emptyList()
            listOf(cat as Any) + items.map { it as Any }
        }
        adapter.submitList(allItems)
    }

    /** Shows only items for the selected category */
    private fun showCategoryItems(category: FoodMenuDao.CategorizedFoodItems) {
        val items = category.items ?: emptyList()
        val list: List<Any> = listOf(category as Any) + items.map { it as Any }
        (binding.foodMenuRecyclerView.adapter as? FoodMenuAdapter)?.submitList(list)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        activity?.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, true)
            val controller = WindowInsetsControllerCompat(this, requireView())
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        fun newInstance(bedroom: Bedroom) = TakeOrderFragment().apply {
            arguments = Bundle().apply {
                putParcelable("bedroom", bedroom)
            }
        }
    }
}