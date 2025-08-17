package com.example.yesitseasy.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.PdfUtils
import com.example.common.data.entities.Order
import com.example.yesitseasy.R
import com.example.yesitseasy.databinding.DialogFoodBillBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FoodBillDialogFragment : DialogFragment() {

    private var _binding: DialogFoodBillBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: DataRepository
    private var discount = 0.0
    private var isPercentDiscount = false

    private var organizationId = 0L
    private var hotelId = 0L
    private var roomId = 0L
    private var bookingId = 0L
    private lateinit var guestName: String
    private lateinit var roomName: String

    private lateinit var unpaidOrders: List<Order>
    private var billNumber: String? = null

    companion object {
        fun newInstance(
            organizationId: Long,
            hotelId: Long,
            roomId: Long,
            bookingId: Long,
            guestName: String,
            roomName: String
        ): FoodBillDialogFragment {
            val args = Bundle().apply {
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId)
                putLong("roomId", roomId)
                putLong("bookingId", bookingId)
                putString("guestName", guestName)
                putString("roomName", roomName)
            }
            return FoodBillDialogFragment().apply { arguments = args }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            organizationId = it.getLong("organizationId")
            hotelId        = it.getLong("hotelId")
            roomId         = it.getLong("roomId")
            bookingId      = it.getLong("bookingId")
            guestName      = it.getString("guestName") ?: ""
            roomName       = it.getString("roomName") ?: ""
        }
        val db = AppCommonDatabase.getDatabase(requireContext())
        repository = DataRepository(
            db.bedroomDao(),
            db.bookingDao(),
            db.foodMenuDao(),
            db.orderDao(),
            db.foodCategoryDao(),
            db.orderItemDao(),
            db.billSettlementDao(),
            db.userDao(),
            db.organizationDao(),
            db.hotelDao(),
            roleDao = db.roleDao()
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogFoodBillBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // Initial full-screen dialog sizing
        dialog?.window?.setBackgroundDrawableResource(android.R.color.white)

        // Initial button visibility
        binding.btnPrintBill.visibility = View.GONE
        binding.btnShareBill.visibility = View.GONE
        binding.btnMarkPaid.visibility  = View.VISIBLE

        // Listeners
        binding.etDiscount.doAfterTextChanged {
            discount = it?.toString()?.toDoubleOrNull() ?: 0.0
            updateTotals()
        }
        binding.rgDiscountType.setOnCheckedChangeListener { _, checkedId ->
            isPercentDiscount = (checkedId == R.id.rbPercent)
            updateTotals()
        }
        binding.btnPrintBill.setOnClickListener { printOrShare() }
        binding.btnShareBill.setOnClickListener { printOrShare() }
        binding.btnMarkPaid.setOnClickListener { confirmPayment() }

        fetchAndBindOrders()
    }

    override fun onStart() {
        super.onStart()
        // Restore full-screen
        dialog?.window?.setLayout(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT
        )
    }

    private fun fetchAndBindOrders() {
        lifecycleScope.launch(Dispatchers.IO) {
            val allOrders = repository.orderDao
                .getOrdersForRoomAndBooking(roomId, bookingId.toInt(), organizationId, hotelId)
            val delivered = allOrders.filter { it.status == "DELIVERED" }

            val paidIds = repository.billSettlementDao
                .getAllBillsForHotel(organizationId, hotelId)
                .filter { it.billType == "FOOD" }
                .flatMap { it.orderIds.split(",") }
                .mapNotNull { it.trim().toLongOrNull() }
                .toSet()

            unpaidOrders = delivered.filterNot { it.id in paidIds }

            withContext(Dispatchers.Main) {
                if (unpaidOrders.isEmpty()) {
                    Toast.makeText(requireContext(),
                        "No food delivered to this guest", Toast.LENGTH_SHORT).show()
                    dismiss()
                } else {
                    showOrderSummary(unpaidOrders)
                    updateTotals()
                }
            }
        }
    }

    private fun showOrderSummary(orders: List<Order>) {
        val inflater   = LayoutInflater.from(requireContext())
        val dateFormat = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault())
        binding.rvFoodOrders.removeAllViews()

        lifecycleScope.launch(Dispatchers.IO) {
            orders.forEach { order ->
                val itemView = inflater.inflate(
                    R.layout.item_food_bill_order_detail,
                    binding.rvFoodOrders,
                    false
                )
                val tvNum  = itemView.findViewById<TextView>(R.id.tvOrderNumber)
                val tvDate = itemView.findViewById<TextView>(R.id.tvOrderDate)
                val llItems= itemView.findViewById<LinearLayout>(R.id.llOrderItems)
                val tvTot  = itemView.findViewById<TextView>(R.id.tvOrderTotal)

                val items = repository.orderDao.getOrderItems(order.id).first()
                tvNum.text  = "Order: ${order.orderNumber}"
                tvDate.text = dateFormat.format(Date(order.timestamp))
                tvTot.text  = "Total: ₹%.2f".format(order.totalAmount)

                llItems.removeAllViews()
                items.forEach { itLine ->
                    val tv = TextView(requireContext())
                    tv.text = "${itLine.quantity} × ${itLine.name}   ₹%.2f".format(itLine.cost)
                    llItems.addView(tv)
                }
                withContext(Dispatchers.Main) {
                    binding.rvFoodOrders.addView(itemView)
                }
            }
        }
    }

    private fun updateTotals() {
        val subtotal    = unpaidOrders.sumOf { it.totalAmount }
        val discAmt     = if (isPercentDiscount) subtotal * (discount / 100) else discount
        val grandTotal  = (subtotal - discAmt).coerceAtLeast(0.0)

        binding.tvSubtotal.text       = "₹%.2f".format(subtotal)
        binding.tvDiscountAmount.text = "- ₹%.2f".format(discAmt)
        binding.tvGrandTotal.text     = "₹%.2f".format(grandTotal)
    }

    private fun confirmPayment() {
        AlertDialog.Builder(requireContext())
            .setTitle("Confirm Payment")
            .setMessage("Mark this guest’s food bill as paid?")
            .setPositiveButton("Yes") { _, _ -> settleBill() }
            .setNegativeButton("No", null)
            .show()
    }

    private fun settleBill() {
        lifecycleScope.launch(Dispatchers.IO) {
            val result = repository.settleFoodBill(
                guestName      = guestName,
                roomName       = roomName,
                roomId         = bookingId,
                selectedOrders = unpaidOrders,
                discount       = if (isPercentDiscount)
                    unpaidOrders.sumOf { it.totalAmount } * (discount / 100)
                else discount,
                organizationId = organizationId,
                hotelId        = hotelId,
                generatedBy    = "Manager"
            )
            withContext(Dispatchers.Main) {
                if (result is DataRepository.Result.Success) {
                    billNumber = result.data
                    Toast.makeText(requireContext(),
                        "Bill #$billNumber marked as paid!", Toast.LENGTH_SHORT).show()
                    binding.btnMarkPaid.visibility = View.GONE
                    binding.btnPrintBill.visibility = View.VISIBLE
                    binding.btnShareBill.visibility = View.VISIBLE
                } else {
                    Toast.makeText(requireContext(),
                        "Error marking bill paid", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun printOrShare() {
        if (billNumber == null) {
            Toast.makeText(requireContext(),
                "Please mark as paid first", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val items      = unpaidOrders.flatMap { repository.orderDao.getOrderItems(it.id).first() }
            val quantities = items.map { it.quantity }
            val bedroom    = (repository.getBedroomById(roomId, organizationId, hotelId) as? DataRepository.Result.Success)?.data
                ?: return@launch
            val hotel      = (repository.getHotelById(hotelId) as? DataRepository.Result.Success)?.data
                ?: return@launch

            PdfUtils.generateFoodBill(
                requireContext(),
                hotel,
                bedroom,
                orderItems = items,
                quantities  = quantities,
                guestName   = guestName,
                billNumber  = billNumber!!,
                billNote    = binding.etDiscount.text.toString(),
                discount    = if (isPercentDiscount) discount else -discount
            )
            PdfUtils.sharePdf(requireContext(), "FoodBill_$billNumber.pdf")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
