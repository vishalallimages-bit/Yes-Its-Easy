package com.example.kitchenexpert.fragments

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.PdfUtils
import com.example.common.data.entities.Order
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.R
import com.example.kitchenexpert.databinding.FragmentManageOrdersBinding
import com.example.kitchenexpert.adapters.ManageOrdersAdapter
import com.example.common.data.entities.OrderWithItems
import com.example.kitchenexpert.viewmodel.MainViewModel
import com.example.kitchenexpert.viewmodel.ManageOrdersViewModel
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale

class ManageOrdersFragment : Fragment() {

    private var _binding: FragmentManageOrdersBinding? = null
    private val binding get() = _binding!!

    private val hotelId: Long by lazy {
        arguments?.getLong("hotelId")
            ?: requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
                .takeIf { it != -1L }
            ?: throw IllegalStateException("hotelId required")
    }

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId")
            ?: (activity as? MainActivity)?.organizationId
            ?: throw IllegalStateException("organizationId required")
    }

    private val viewModel: ManageOrdersViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ManageOrdersViewModel(
                    AppCommonDatabase.Companion.getDatabase(requireContext()),
                    organizationId,
                    hotelId
                ) as T
            }
        }
    }

    private val mainViewModel: MainViewModel by viewModels(ownerProducer = { requireActivity() }) {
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

    private var currentTab: String = "CURRENT"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentManageOrdersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val manageOrdersAdapter = ManageOrdersAdapter(
            currentTab = { currentTab },
            onActionClick = { orderWithItems, action ->
                when (action) {
                    "edit" -> showEditOrderDialog(orderWithItems.order)
                    "cancel" -> {
                        viewModel.cancelOrder(orderWithItems.order)
                        Snackbar.make(binding.root, "Order canceled", Snackbar.LENGTH_SHORT).show()
                    }
                    // Remove "print_bill" and "share_bill" actions from here!
                    // If you want a KOT action, add:
                    "kot" -> showKot(orderWithItems)
                }
            }
        )

        binding.recyclerViewOrders.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = manageOrdersAdapter
        }

        // Orders collector (always active, never canceled)
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.orders.collectLatest { orders ->
                manageOrdersAdapter.submitList(orders)
            }
        }

        // Revenue collector (always active, manages its own visibility)
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.revenue.collectLatest { revenue ->
                if (revenue == null) {
                    binding.revenueText.visibility = View.GONE
                } else {
                    binding.revenueText.visibility = View.VISIBLE
                    val formattedRevenue = String.Companion.format(Locale.US, "₹%.2f", revenue)
                    binding.revenueText.text = getString(R.string.total_revenue, formattedRevenue)
                }
            }
        }

        // Tabs: just switch state and call loader (no visibility set here)
        binding.cardCurrent.setOnClickListener {
            currentTab = "CURRENT"
            viewModel.loadCurrentOrders()
        }
        binding.cardCanceled.setOnClickListener {
            currentTab = "CANCELED"
            viewModel.loadCanceledOrders()
        }
        binding.cardDelivered.setOnClickListener {
            currentTab = "DELIVERED"
            viewModel.loadDeliveredOrders()
        }
        binding.cardToday.setOnClickListener {
            currentTab = "TODAY"
            viewModel.loadOrdersForToday()
        }
        binding.cardTakeOrder.setOnClickListener {
            val fragment = RoomSelectionFragment()
            fragment.arguments = Bundle().apply { putLong("organizationId", organizationId) }
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit()
        }

        // Default tab
        viewModel.loadCurrentOrders()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                requireActivity().onBackPressedDispatcher.onBackPressed()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showEditOrderDialog(order: Order) {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = AppCommonDatabase.Companion.getDatabase(requireContext())
            val orderItems = db.orderDao().getOrderItems(order.id).firstOrNull() ?: emptyList()
            val dialog = EditOrderDialogFragment.newInstance(order, orderItems, organizationId, hotelId)
            dialog.show(parentFragmentManager, "edit_order_dialog")
        }
    }

    // KOT action handler (optional; use if you want a KOT button in your ManageOrdersAdapter)
    private fun showKot(orderWithItems: OrderWithItems) {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = AppCommonDatabase.Companion.getDatabase(requireContext())
            val bedroomDao = db.bedroomDao()
            val bedroom = bedroomDao.getBedroomById(
                orderWithItems.order.bedroomId, organizationId, hotelId
            )
            if (bedroom == null) {
                Snackbar.make(binding.root, "Room not found for KOT", Snackbar.LENGTH_SHORT).show()
                return@launch
            }
            PdfUtils.generateKot(
                context = requireContext(),
                bedroom = bedroom,
                orderItems = orderWithItems.items,
                quantities = orderWithItems.items.map { it.quantity },
                note = orderWithItems.order.note ?: ""
            )
            Snackbar.make(binding.root, "KOT generated", Snackbar.LENGTH_SHORT).show()
        }
    }
}