package com.example.kitchenexpert.fragments

import android.R
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.entities.BedroomWithGuest
import com.example.kitchenexpert.MainActivity
import com.example.kitchenexpert.databinding.FragmentRoomSelectionBinding
import com.example.kitchenexpert.adapters.BedroomAdapter
import kotlinx.coroutines.launch

class RoomSelectionFragment : Fragment() {

    private val organizationId: Long by lazy {
        arguments?.getLong("organizationId")
            ?: (activity as? MainActivity)?.organizationId
            ?: throw IllegalStateException("organizationId required")
    }

    val hotelId: Long by lazy {
        requireArguments().getLong("hotelId")
            .takeIf { it != 0L }
            ?: requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
    }

    private var _binding: FragmentRoomSelectionBinding? = null
    private val binding get() = _binding!!
    private lateinit var repository: DataRepository

    private var source: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
        source = arguments?.getString("source")


    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoomSelectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup Toolbar as ActionBar
        val toolbar: Toolbar = binding.toolbar
        (requireActivity() as AppCompatActivity).setSupportActionBar(toolbar)
        (requireActivity() as AppCompatActivity).supportActionBar?.setDisplayHomeAsUpEnabled(true)
        (requireActivity() as AppCompatActivity).supportActionBar?.title = "Select Room"

        repository = DataRepository(
            bedroomDao = AppCommonDatabase.Companion.getDatabase(requireContext()).bedroomDao(),
            bookingDao = AppCommonDatabase.Companion.getDatabase(requireContext()).bookingDao(),
            foodMenuDao = AppCommonDatabase.Companion.getDatabase(requireContext()).foodMenuDao(),
            orderDao = AppCommonDatabase.Companion.getDatabase(requireContext()).orderDao(),
            foodCategoryDao = AppCommonDatabase.Companion.getDatabase(requireContext())
                .foodCategoryDao(),
            orderItemDao = AppCommonDatabase.Companion.getDatabase(requireContext()).orderItemDao(),
            billSettlementDao = AppCommonDatabase.Companion.getDatabase(requireContext())
                .billSettlementDao(),
            userDao = AppCommonDatabase.Companion.getDatabase(requireContext()).userDao(),
            organizationDao = AppCommonDatabase.Companion.getDatabase(requireContext())
                .organizationDao(),
            hotelDao = AppCommonDatabase.Companion.getDatabase(requireContext()).hotelDao(),
            roleDao = AppCommonDatabase.Companion.getDatabase(requireContext()).roleDao()
        )

        binding.recyclerViewRooms.layoutManager = GridLayoutManager(requireContext(), 3)

        val adapter = BedroomAdapter { bedroomWithGuest: BedroomWithGuest ->
            // Pass source to TakeOrderFragment via MainActivity
            (activity as? MainActivity)?.showTakeOrderFragment(bedroomWithGuest.bedroom)
        }
        binding.recyclerViewRooms.adapter = adapter
        binding.recyclerViewRooms.addItemDecoration(GridSpacingItemDecoration(3, 16, true))

        viewLifecycleOwner.lifecycleScope.launch {
            val roomsWithGuests: List<BedroomWithGuest> = repository.getBedroomsWithGuests(organizationId, hotelId)

            adapter.submitList(roomsWithGuests)
        }

    }

    // For toolbar back arrow
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.home -> {
                handleBackNavigation()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    // Handles both toolbar and physical back
    private fun handleBackNavigation() {
        // Try to pop back stack; if none left, finish activity
        if (!parentFragmentManager.popBackStackImmediate()) {
            requireActivity().finish()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // GridSpacingItemDecoration stays the same...
    private class GridSpacingItemDecoration(
        private val spanCount: Int,
        private val spacing: Int,
        private val includeEdge: Boolean
    ) : RecyclerView.ItemDecoration() {
        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State
        ) {
            val position = parent.getChildAdapterPosition(view)
            val column = position % spanCount

            if (includeEdge) {
                outRect.left = spacing - column * spacing / spanCount
                outRect.right = (column + 1) * spacing / spanCount
                if (position < spanCount) {
                    outRect.top = spacing
                }
                outRect.bottom = spacing
            } else {
                outRect.left = column * spacing / spanCount
                outRect.right = spacing - (column + 1) * spacing / spanCount
                if (position >= spanCount) {
                    outRect.top = spacing
                }
            }
        }
    }
    companion object {
        fun newInstance(organizationId: Long, hotelId: Long) = RoomSelectionFragment().apply {
            arguments = Bundle().apply {
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId)
            }
        }
    }

}