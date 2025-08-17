package com.example.yesitseasy.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.example.yesitseasy.R
import java.text.SimpleDateFormat
import java.util.Locale

class BillingGuestAdapter(
    private val onFoodBill: (BillingGuestData) -> Unit,
    private val onRoomBill: (BillingGuestData) -> Unit,
    private val onCheckOut: (BillingGuestData) -> Unit
) : RecyclerView.Adapter<BillingGuestAdapter.VH>() {

    private var items: List<BillingGuestData> = emptyList()
    private val dateFormat = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

    fun submitList(newList: List<BillingGuestData>) {
        items = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_billing_guest, parent, false)
        return VH(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val data = items[position]
        val booking = data.booking

        // Name & Room
        holder.tvGuestName.text = booking.guestName
        holder.tvRoomName.text  = data.roomName

        // Stay dates
        val checkIn  = dateFormat.format(booking.checkInDate)
        val checkOut = dateFormat.format(booking.checkOutDate)
        holder.tvStay.text = "Stay: $checkIn to $checkOut"

        // Buttons
        holder.btnFoodBill.isEnabled     = true
        holder.btnRoomBill.isEnabled     = true
        holder.btnMarkCheckOut.isVisible = data.canCheckOut

        holder.btnFoodBill.setOnClickListener   { onFoodBill(data) }
        holder.btnRoomBill.setOnClickListener   { onRoomBill(data) }
        holder.btnMarkCheckOut.setOnClickListener { onCheckOut(data) }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvGuestName     = view.findViewById<TextView>(R.id.tvGuestName)
        val tvRoomName      = view.findViewById<TextView>(R.id.tvRoomName)
        val tvStay          = view.findViewById<TextView>(R.id.tvStay)
        val btnFoodBill     = view.findViewById<Button>(R.id.btnFoodBill)
        val btnRoomBill     = view.findViewById<Button>(R.id.btnRoomBill)
        val btnMarkCheckOut = view.findViewById<Button>(R.id.btnMarkCheckOut)
    }
}
