package com.example.bedexpert.ui.views

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.example.bedexpert.R
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.common.data.entities.BookingStatus
import com.example.common.data.PaymentStatus
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.*

class BookingDialog(
    context: Context,
    private val organizationId: Long,
    private val hotelId: Long,
    private val roomId: Long,
    private val checkInDate: Date,
    private val existingBooking: Booking?,
    private val onBookingSaved: (Booking) -> Unit,
    private val onBookingDeleted: (() -> Unit)? = null,
    private val onRetryFetch: (() -> List<Bedroom>)? = null
) {

    private val dialogView: View = LayoutInflater.from(context).inflate(R.layout.bedexpert_dialog_booking, null)
    private val dialog: AlertDialog

    private val checkInCheckbox: CheckBox = dialogView.findViewById(R.id.checkbox_checkin)
    private val etGuestName: TextInputEditText = dialogView.findViewById(R.id.etGuestName)
    private val etGuestMobile: TextInputEditText = dialogView.findViewById(R.id.etGuestMobile)
    private val etNumAdults: TextInputEditText = dialogView.findViewById(R.id.etNumAdults)
    private val etNumKids: TextInputEditText = dialogView.findViewById(R.id.etNumKids)
    private val etCheckInDate: TextInputEditText = dialogView.findViewById(R.id.etCheckInDate)
    private val etCheckOutDate: TextInputEditText = dialogView.findViewById(R.id.etCheckOutDate)
    private val tvSelectedRooms: TextView = dialogView.findViewById(R.id.tvSelectedRooms)
    private val btnSelectRooms: Button = dialogView.findViewById(R.id.btnSelectRooms)
    private val btnRetryFetch: Button = dialogView.findViewById(R.id.btnRetryFetch)
    private val rgPaymentStatus: RadioGroup = dialogView.findViewById(R.id.rgPaymentStatus)
    private val rbFullyPaid: RadioButton = dialogView.findViewById(R.id.rbFullyPaid)
    private val rbPartiallyPaid: RadioButton = dialogView.findViewById(R.id.rbPartiallyPaid)
    private val rbNotPaid: RadioButton = dialogView.findViewById(R.id.rbNotPaid)
    private val etFinalPrice: TextInputEditText = dialogView.findViewById(R.id.etFinalPrice)
    private val etAdvancePaid: TextInputEditText = dialogView.findViewById(R.id.etAdvancePaid)
    private val etBalance: TextInputEditText = dialogView.findViewById(R.id.etBalance)
    private val etNotes: TextInputEditText = dialogView.findViewById(R.id.etNotes)
    private val btnSave: Button = dialogView.findViewById(R.id.btnSave)
    private val btnDelete: Button = dialogView.findViewById(R.id.btnDelete)
    private val btnClose: ImageButton = dialogView.findViewById(R.id.btnClose)
    private val btnCall: ImageButton = dialogView.findViewById(R.id.btnCall)
    private val btnShare: Button = dialogView.findViewById(R.id.btnShare)

    private val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private var selectedRoomIds: MutableList<Long> = mutableListOf(roomId)
    private var rooms: List<Bedroom> = emptyList()

    init {
        dialog = AlertDialog.Builder(context, R.style.FullScreenDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        setupFields(context)
        setupRoomSelection(context)
        setupDatePickers(context)
        setupPaymentStatus()
        setupButtons(context)
        setupCallButton(context)
        setupNotesScroll()
    }

    private fun setupFields(context: Context) {
        val db = AppCommonDatabase.getDatabase(context)
        if (existingBooking != null) {
            etGuestName.setText(existingBooking.guestName)
            etGuestMobile.setText(existingBooking.guestMobile)
            etNumAdults.setText(existingBooking.numAdults.toString())
            etNumKids.setText(existingBooking.numKids.toString())
            etCheckInDate.setText(sdf.format(existingBooking.checkInDate))
            etCheckOutDate.setText(sdf.format(existingBooking.checkOutDate))
            etFinalPrice.setText(existingBooking.finalPrice.toString())
            etAdvancePaid.setText(existingBooking.advancePaid.toString())
            etBalance.setText(existingBooking.balance.toString())
            etNotes.setText(existingBooking.notes)
            selectedRoomIds = existingBooking.roomids?.toMutableList() ?: mutableListOf(existingBooking.roomid)
            when (existingBooking.paymentStatus) {
                PaymentStatus.FULLY_PAID -> rbFullyPaid.isChecked = true
                PaymentStatus.PARTIALLY_PAID -> rbPartiallyPaid.isChecked = true
                PaymentStatus.NOT_PAID -> rbNotPaid.isChecked = true
            }
            // Check for existing bills to disable check-in
            val hasBills = runBlocking(Dispatchers.IO) {
                db.billSettlementDao().getAllBillsForHotel(organizationId, hotelId)
                    .any { it.roomId == existingBooking.id.toLong() && it.billType in listOf("ROOM", "FOOD") }
            }
            checkInCheckbox.isChecked = existingBooking.status == BookingStatus.CHECKED_IN && !hasBills
            checkInCheckbox.isEnabled = !hasBills
            if (hasBills) {
                Toast.makeText(context, "Cannot check-in: Bills exist for this booking", Toast.LENGTH_SHORT).show()
            }
            btnDelete.visibility = View.VISIBLE
        } else {
            etCheckInDate.setText(sdf.format(checkInDate))
            checkInCheckbox.isChecked = false
            checkInCheckbox.isEnabled = true
            btnDelete.visibility = View.GONE
        }
        updateSelectedRoomsText()
        updateBalance()
        updateCallButtonState()
    }

    private fun setupNotesScroll() {
        val scrollView: ScrollView? = dialogView.findViewById(R.id.bookingScrollView)
        etNotes.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus && scrollView != null) {
                scrollView.postDelayed({
                    val location = IntArray(2)
                    v.getLocationOnScreen(location)
                    val scrollY = v.top - 100
                    scrollView.smoothScrollTo(0, if (scrollY > 0) scrollY else 0)
                }, 300)
            }
        }
    }

    private fun setupRoomSelection(context: Context) {
        btnSelectRooms.setOnClickListener {
            if (rooms.isEmpty()) {
                Toast.makeText(context, "No rooms available to select!", Toast.LENGTH_SHORT).show()
                btnRetryFetch.visibility = View.VISIBLE
                return@setOnClickListener
            }
            val roomNames = rooms.map { it.roomName }.toTypedArray()
            val checkedItems = BooleanArray(rooms.size) { i -> selectedRoomIds.contains(rooms[i].roomid) }
            AlertDialog.Builder(context)
                .setTitle("Select Rooms")
                .setMultiChoiceItems(roomNames, checkedItems) { _, which, isChecked ->
                    val roomId = rooms[which].roomid
                    if (isChecked) {
                        if (!selectedRoomIds.contains(roomId)) selectedRoomIds.add(roomId)
                    } else {
                        selectedRoomIds.remove(roomId)
                    }
                }
                .setPositiveButton("OK") { _, _ -> updateSelectedRoomsText() }
                .setNegativeButton("Cancel", null)
                .show()
        }
        btnRetryFetch.setOnClickListener {
            val newRooms = onRetryFetch?.invoke() ?: emptyList()
            setRooms(newRooms)
            btnRetryFetch.visibility = if (newRooms.isEmpty()) View.VISIBLE else View.GONE
            Toast.makeText(context, if (newRooms.isEmpty()) "No rooms fetched" else "Rooms updated", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSelectedRoomsText() {
        val selectedRoomNames = rooms.filter { selectedRoomIds.contains(it.roomid) }.joinToString(", ") { it.roomName }
        tvSelectedRooms.text = if (selectedRoomNames.isEmpty()) "No rooms selected" else selectedRoomNames
    }

    private fun setupDatePickers(context: Context) {
        fun showDatePicker(editText: TextInputEditText, minDate: Long? = null) {
            val cal = Calendar.getInstance()
            try {
                cal.time = sdf.parse(editText.text.toString()) ?: Date()
            } catch (_: Exception) {}
            val datePicker = DatePickerDialog(
                context,
                { _, year, month, day ->
                    cal.set(year, month, day)
                    editText.setText(sdf.format(cal.time))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            minDate?.let { datePicker.datePicker.minDate = it }
            datePicker.show()
        }
        etCheckInDate.setOnClickListener { showDatePicker(etCheckInDate) }
        etCheckOutDate.setOnClickListener {
            val checkInCal = Calendar.getInstance().apply {
                try { time = sdf.parse(etCheckInDate.text.toString())!! } catch (_: Exception) {}
            }
            showDatePicker(etCheckOutDate, checkInCal.timeInMillis)
        }
    }

    private fun setupPaymentStatus() {
        etAdvancePaid.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                updateBalance()
            }
        })
        etFinalPrice.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                updateBalance()
            }
        })
        rgPaymentStatus.setOnCheckedChangeListener { _, checkedId ->
            val paymentStatus = when (checkedId) {
                R.id.rbFullyPaid -> PaymentStatus.FULLY_PAID
                R.id.rbPartiallyPaid -> PaymentStatus.PARTIALLY_PAID
                R.id.rbNotPaid -> PaymentStatus.NOT_PAID
                else -> PaymentStatus.NOT_PAID
            }
            updatePaymentFields(paymentStatus)
        }
    }

    private fun updateBalance() {
        try {
            val finalPrice = etFinalPrice.text.toString().toDoubleOrNull() ?: 0.0
            val advancePaid = etAdvancePaid.text.toString().toDoubleOrNull() ?: 0.0
            val balance = finalPrice - advancePaid
            etBalance.setText(balance.toString())
        } catch (_: Exception) {
            etBalance.setText("0")
        }
    }

    private fun updatePaymentFields(paymentStatus: PaymentStatus) {
        when (paymentStatus) {
            PaymentStatus.FULLY_PAID -> {
                etAdvancePaid.setText(etFinalPrice.text.toString())
                etAdvancePaid.isEnabled = false
                etBalance.setText("0")
                etBalance.isEnabled = false
            }
            PaymentStatus.PARTIALLY_PAID -> {
                etAdvancePaid.isEnabled = true
                etBalance.isEnabled = false
                updateBalance()
            }
            PaymentStatus.NOT_PAID -> {
                etAdvancePaid.setText("0")
                etAdvancePaid.isEnabled = false
                etBalance.setText(etFinalPrice.text.toString())
                etBalance.isEnabled = false
            }
        }
    }

    private fun setupCallButton(context: Context) {
        etGuestMobile.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                updateCallButtonState()
            }
        })
        btnCall.setOnClickListener {
            val mobile = etGuestMobile.text.toString().trim()
            if (mobile.isEmpty() || !mobile.matches(Regex("^[0-9]{10,15}$"))) {
                Toast.makeText(context, "Invalid or empty mobile number!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            try {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$mobile"))
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No dialer app found on device!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateCallButtonState() {
        val mobile = etGuestMobile.text.toString().trim()
        btnCall.isEnabled = mobile.isNotEmpty() && mobile.matches(Regex("^[0-9]{10,15}$"))
    }

    private fun setupButtons(context: Context) {
        btnClose.setOnClickListener { dialog.dismiss() }
        btnSave.setOnClickListener {
            val guestName = etGuestName.text.toString().trim()
            val guestMobile = etGuestMobile.text.toString().trim()
            val numAdultsStr = etNumAdults.text.toString()
            val numKidsStr = etNumKids.text.toString()
            val checkInDateStr = etCheckInDate.text.toString()
            val checkOutDateStr = etCheckOutDate.text.toString()
            val finalPriceStr = etFinalPrice.text.toString()
            val advancePaidStr = etAdvancePaid.text.toString()
            val notes = etNotes.text.toString().trim()

            if (guestName.isEmpty() || guestMobile.isEmpty() || numAdultsStr.isEmpty() || finalPriceStr.isEmpty() || checkInDateStr.isEmpty() || checkOutDateStr.isEmpty()) {
                Toast.makeText(context, "Please fill in all required fields!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!guestMobile.matches(Regex("^[0-9]{10,15}$"))) {
                Toast.makeText(context, "Invalid mobile number format!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            try {
                val numAdults = numAdultsStr.toInt()
                val numKids = numKidsStr.toIntOrNull() ?: 0
                val checkInDate = sdf.parse(checkInDateStr) ?: throw IllegalArgumentException("Invalid check-in date")
                val checkOutDate = sdf.parse(checkOutDateStr) ?: throw IllegalArgumentException("Invalid check-out date")
                val finalPrice = finalPriceStr.toDouble()
                val advancePaid = advancePaidStr.toDoubleOrNull() ?: 0.0
                val balance = etBalance.text.toString().toDouble()
                val paymentStatus = when (rgPaymentStatus.checkedRadioButtonId) {
                    R.id.rbFullyPaid -> PaymentStatus.FULLY_PAID
                    R.id.rbPartiallyPaid -> PaymentStatus.PARTIALLY_PAID
                    R.id.rbNotPaid -> PaymentStatus.NOT_PAID
                    else -> throw IllegalArgumentException("No payment status selected")
                }
                if (numAdults < 1) {
                    Toast.makeText(context, "At least one adult is required!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (checkOutDate <= checkInDate) {
                    Toast.makeText(context, "Check-out date must be after check-in date!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (selectedRoomIds.isEmpty()) {
                    Toast.makeText(context, "Please select at least one room!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (advancePaid > finalPrice) {
                    Toast.makeText(context, "Advance paid cannot exceed final price!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val bookingStatus = if (checkInCheckbox.isChecked) BookingStatus.CHECKED_IN else BookingStatus.CHECKED_OUT
                val db = AppCommonDatabase.getDatabase(context)
                if (existingBooking != null && checkInCheckbox.isChecked) {
                    val hasBills = runBlocking(Dispatchers.IO) {
                        db.billSettlementDao().getAllBillsForHotel(organizationId, hotelId)
                            .any { it.roomId == existingBooking.id.toLong() && it.billType in listOf("ROOM", "FOOD") }
                    }
                    if (hasBills) {
                        Toast.makeText(context, "Cannot check-in: Bills exist for this booking", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                }
                val booking = Booking(
                    id = existingBooking?.id ?: 0,
                    roomid = roomId,
                    roomids = selectedRoomIds.toList(),
                    guestName = guestName,
                    guestMobile = guestMobile,
                    checkInDate = checkInDate,
                    checkOutDate = checkOutDate,
                    finalPrice = finalPrice,
                    paymentStatus = paymentStatus,
                    advancePaid = advancePaid,
                    balance = balance,
                    numAdults = numAdults,
                    numKids = numKids,
                    notes = notes.ifEmpty { null },
                    status = bookingStatus,
                    organizationId = organizationId,
                    hotelId = hotelId
                )
                onBookingSaved(booking)
                Toast.makeText(context, "Booking saved successfully", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            } catch (e: Exception) {
                Toast.makeText(context, "Invalid input: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        btnShare.setOnClickListener {
            val shareText = getBookingDetailsAsString()
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                    setPackage("com.whatsapp")
                }
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "WhatsApp not installed! Trying other apps...", Toast.LENGTH_SHORT).show()
                val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(fallbackIntent, "Share Booking Details"))
            }
        }
        btnDelete.setOnClickListener {
            AlertDialog.Builder(context)
                .setTitle("Confirm Deletion")
                .setMessage("Are you sure you want to delete this booking?")
                .setPositiveButton("Delete") { _, _ ->
                    onBookingDeleted?.invoke()
                    Toast.makeText(context, "Booking deleted successfully", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun getBookingDetailsAsString(): String {
        val guestName = etGuestName.text.toString().trim()
        val guestMobile = etGuestMobile.text.toString().trim()
        val numAdults = etNumAdults.text.toString()
        val numKids = etNumKids.text.toString().ifEmpty { "0" }
        val checkInDate = etCheckInDate.text.toString()
        val checkOutDate = etCheckOutDate.text.toString()
        val selectedRoomNames = rooms.filter { selectedRoomIds.contains(it.roomid) }.joinToString(", ") { it.roomName }
        val paymentStatus = when (rgPaymentStatus.checkedRadioButtonId) {
            R.id.rbFullyPaid -> "Fully Paid"
            R.id.rbPartiallyPaid -> "Partially Paid"
            R.id.rbNotPaid -> "Not Paid"
            else -> "Not Paid"
        }
        val finalPrice = etFinalPrice.text.toString().ifEmpty { "0.0" }
        val advancePaid = etAdvancePaid.text.toString().ifEmpty { "0.0" }
        val balance = etBalance.text.toString().ifEmpty { "0.0" }
        val notes = etNotes.text.toString().trim().ifEmpty { "None" }
        return """Booking Details
Guest Name: $guestName
Guest Mobile: $guestMobile
Adults: $numAdults
Kids: $numKids
Check-In: $checkInDate
Check-Out: $checkOutDate
Rooms: ${if (selectedRoomNames.isEmpty()) "None" else selectedRoomNames}
Payment Status: $paymentStatus
Final Price: Rs$finalPrice
Advance Paid: Rs$advancePaid
Balance: Rs$balance
Notes: $notes
""".trimIndent()
    }

    fun setRooms(rooms: List<Bedroom>) {
        this.rooms = rooms
        btnRetryFetch.visibility = if (rooms.isEmpty()) View.VISIBLE else View.GONE
        updateSelectedRoomsText()
    }

    fun show() {
        dialog.show()
    }
}