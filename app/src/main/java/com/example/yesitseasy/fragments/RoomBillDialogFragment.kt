package com.example.yesitseasy.fragments

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.*
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.BillNumberManager
import com.example.common.data.PdfUtils
import com.example.common.data.entities.BillSettlement
import com.example.common.data.entities.Booking
import com.example.common.data.entities.BookingStatus
import com.example.yesitseasy.databinding.DialogRoomBillBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.*

class RoomBillDialogFragment : DialogFragment() {

    companion object {
        fun newInstance(
            booking: Booking,
            roomName: String,
            organizationId: Long,
            hotelId: Long
        ): RoomBillDialogFragment {
            val fragment = RoomBillDialogFragment()
            fragment.arguments = Bundle().apply {
                putParcelable("booking", booking)
                putString("roomName", roomName)
                putLong("organizationId", organizationId)
                putLong("hotelId", hotelId)
            }
            return fragment
        }
    }

    private lateinit var binding: DialogRoomBillBinding
    private var billNumber: String? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = DialogRoomBillBinding.inflate(LayoutInflater.from(context))
        val dialog = Dialog(requireContext())
        dialog.setContentView(binding.root)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        dialog.window?.setBackgroundDrawableResource(android.R.color.white)

        // INITIAL BUTTON VISIBILITY
        binding.btnPrint.visibility = View.GONE
        binding.btnShare.visibility = View.GONE
        binding.btnMarkAsPaid.visibility = View.VISIBLE

        setupUI()
        checkExistingBill()
        return dialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    private fun setupUI() {
        val booking       = requireArguments().getParcelable<Booking>("booking")!!
        val organizationId= requireArguments().getLong("organizationId")
        val hotelId       = requireArguments().getLong("hotelId")
        val roomName      = requireArguments().getString("roomName")!!
        val db            = AppCommonDatabase.getDatabase(requireContext())

        binding.tvBillPreview.typeface = Typeface.MONOSPACE

        lifecycleScope.launch(Dispatchers.IO) {
            val hotel    = db.hotelDao().getHotelById(hotelId)
            val bedrooms = db.bedroomDao().getBedroomsByIds(
                booking.roomids ?: listOf(booking.roomid), organizationId, hotelId
            )

            // Build preview text...
            val hotelName  = hotel?.name ?: "Hotel"
            val gstNumber  = hotel?.gstNumber ?: "N/A"
            val hsnCode    = "996311"
            val guestName  = booking.guestName
            val sdfDate    = SimpleDateFormat("dd-MMM-yyyy", Locale.getDefault())
            val sdfShort   = SimpleDateFormat("dd-MMM-yy", Locale.getDefault())
            val checkIn    = booking.checkInDate
            val checkOut   = booking.checkOutDate
            val nights     = ((checkOut.time - checkIn.time) / (1000 * 60 * 60 * 24)).toInt()
            val roomNames  = bedrooms.map { it.roomName }
            val totalAmount= booking.finalPrice
            val perNight   = totalAmount / (nights * roomNames.size)
            val (gstRate, gstPct) = when {
                perNight < 1000  -> "0%"  to 0.0
                perNight <= 7500 -> "12%" to 0.12
                else             -> "18%" to 0.18
            }

            val df         = DecimalFormat("#,##0.00")
            val billRows   = StringBuilder()
            var totalSum   = 0.0
            val cal        = Calendar.getInstance().apply { time = checkIn }

            repeat(nights) {
                val dateStr = sdfShort.format(cal.time)
                roomNames.forEach { room ->
                    val total    = perNight
                    val base     = total / (1 + gstPct)
                    val gstAmt   = total - base
                    totalSum    += total
                    billRows.append(
                        "| ${dateStr.padEnd(9)} | ${room.padEnd(8)} | ₹${df.format(base).padStart(8)} | " +
                                "${gstRate.padEnd(6)} | ₹${df.format(gstAmt).padStart(9)} | ₹${df.format(total).padStart(11)} |\n"
                    )
                }
                cal.add(Calendar.DATE, 1)
            }

            val preview = """
                Room Bill Preview

                Hotel Name: $hotelName
                GSTIN: $gstNumber
                Bill No: ${billNumber ?: "Pending"}
                Guest Name: $guestName
                Room No(s): ${roomNames.joinToString(", ")}
                Stay: ${sdfDate.format(checkIn)} to ${sdfDate.format(checkOut)}
                HSN Code: $hsnCode

                | Date      | Room No  | Base Rent | GST Rate | GST Amount | Total Amount |
                |-----------|----------|-----------|----------|------------|--------------|
                $billRows
                | **Total** |          |           |          |            | **₹${df.format(totalSum)}** |
            """.trimIndent()

            withContext(Dispatchers.Main) {
                binding.tvBillPreview.text = preview

                // MARK AS PAID
                binding.btnMarkAsPaid.setOnClickListener {
                    if (booking.status == BookingStatus.CHECKED_IN) {
                        AlertDialog.Builder(requireContext())
                            .setTitle("Confirm Payment")
                            .setMessage("Mark room bill for $guestName as paid?")
                            .setPositiveButton("Yes") { _, _ -> markAsPaid(preview) }
                            .setNegativeButton("No", null)
                            .show()
                    } else {
                        Toast.makeText(requireContext(), "Guest already checked out", Toast.LENGTH_SHORT).show()
                    }
                }

                // PRINT
                binding.btnPrint.setOnClickListener {
                    if (billNumber != null) {
                        PdfUtils.generateRoomBill(
                            context    = requireContext(),
                            booking    = booking,
                            hotel      = hotel,
                            bedrooms   = bedrooms,
                            billNumber = billNumber!!
                        )
                    } else {
                        Toast.makeText(requireContext(), "Mark bill as paid first", Toast.LENGTH_SHORT).show()
                    }
                }

                // SHARE
                binding.btnShare.setOnClickListener {
                    if (billNumber != null) {
                        PdfUtils.generateRoomBill(
                            context    = requireContext(),
                            booking    = booking,
                            hotel      = hotel,
                            bedrooms   = bedrooms,
                            billNumber = billNumber!!,
                            share      = true
                        )
                    } else {
                        Toast.makeText(requireContext(), "Mark bill as paid first", Toast.LENGTH_SHORT).show()
                    }
                }

                // CLOSE
                binding.btnClose.setOnClickListener { dismiss() }
            }
        }
    }

    private fun checkExistingBill() {
        val booking       = requireArguments().getParcelable<Booking>("booking")!!
        val organizationId= requireArguments().getLong("organizationId")
        val hotelId       = requireArguments().getLong("hotelId")
        val db            = AppCommonDatabase.getDatabase(requireContext())

        lifecycleScope.launch(Dispatchers.IO) {
            val existing = db.billSettlementDao()
                .getAllBillsForHotel(organizationId, hotelId)
                .find { it.billType == "ROOM" && it.roomId == booking.id.toLong() }

            withContext(Dispatchers.Main) {
                if (existing != null) {
                    Toast.makeText(requireContext(), "Room bill already paid!", Toast.LENGTH_SHORT).show()
                    billNumber = existing.billNumber
                    binding.btnMarkAsPaid.visibility = View.GONE
                    binding.btnPrint.visibility       = View.VISIBLE
                    binding.btnShare.visibility      = View.VISIBLE
                    binding.tvBillPreview.text = binding.tvBillPreview.text
                        .toString()
                        .replace("Bill No: Pending", "Bill No: $billNumber")
                }
            }
        }
    }

    private fun markAsPaid(previewText: String) {
        val booking       = requireArguments().getParcelable<Booking>("booking")!!
        val organizationId= requireArguments().getLong("organizationId")
        val hotelId       = requireArguments().getLong("hotelId")
        val roomName      = requireArguments().getString("roomName")!!
        val db            = AppCommonDatabase.getDatabase(requireContext())

        lifecycleScope.launch(Dispatchers.IO) {
            val already = db.billSettlementDao()
                .getAllBillsForHotel(organizationId, hotelId)
                .any { it.billType == "ROOM" && it.roomId == booking.id.toLong() }

            if (already) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Room bill already paid!", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            billNumber = BillNumberManager.getNextBillNumber(requireContext(), hotelId)
            val settlement = BillSettlement(
                organizationId = organizationId,
                hotelId        = hotelId,
                guestName      = booking.guestName,
                roomName       = roomName,
                roomId         = booking.id.toLong(),
                billType       = "ROOM",
                orderIds       = "",
                subtotal       = booking.finalPrice,
                discount       = 0.0,
                grandTotal     = booking.finalPrice,
                settledAt      = System.currentTimeMillis(),
                generatedBy    = requireContext()
                    .getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    .getString("staffName", "Staff") ?: "Staff",
                billNumber     = billNumber!!,
                billDetails    = previewText
            )
            db.billSettlementDao().insertBill(settlement)

            withContext(Dispatchers.Main) {
                binding.tvBillPreview.text = previewText.replace("Bill No: Pending", "Bill No: $billNumber")
                binding.btnMarkAsPaid.visibility = View.GONE
                binding.btnPrint.visibility       = View.VISIBLE
                binding.btnShare.visibility      = View.VISIBLE
                Toast.makeText(requireContext(), "Bill marked as paid", Toast.LENGTH_SHORT).show()
                setFragmentResult("room_bill_dialog", Bundle())
                // keep dialog open so user can Print/Share
            }
        }
    }
}
