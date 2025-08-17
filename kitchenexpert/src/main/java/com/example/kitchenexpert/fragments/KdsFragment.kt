package com.example.kitchenexpert.fragments

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.databinding.FragmentKdsBinding
import com.example.kitchenexpert.adapters.KdsOrderAdapter
import com.example.kitchenexpert.viewmodel.KdsViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class KdsFragment : Fragment() {

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId")
            ?: (activity as? MainActivity)?.organizationId
            ?: throw IllegalStateException("organizationId required")
    }

    private val hotelId: Long by lazy {
        requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getLong("currentHotelId", -1L)
            .takeIf { it != -1L }
            ?: throw IllegalStateException("hotelId required")
    }

    private var _binding: FragmentKdsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: KdsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return KdsViewModel(
                    AppCommonDatabase.Companion.getDatabase(requireContext()),
                    organizationId,
                    hotelId // ✅ Added this
                ) as T
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentKdsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Set up Toolbar Title
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.title = "Kitchen Expert"

        val adapter = KdsOrderAdapter(requireContext()) { uiKdsOrder, newStatus ->
            viewModel.updateOrderStatus(uiKdsOrder.id, newStatus)
        }

        binding.recyclerViewKds.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerViewKds.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.activeOrders.collectLatest { orders ->
                adapter.submitList(orders)
                binding.emptyMessage.visibility = if (orders.isEmpty()) View.VISIBLE else View.GONE
                binding.recyclerViewKds.visibility = if (orders.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}