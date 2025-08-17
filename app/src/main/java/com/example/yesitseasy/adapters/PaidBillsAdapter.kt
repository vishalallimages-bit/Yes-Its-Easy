package com.example.yesitseasy.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.common.data.entities.BillSettlement
import com.example.yesitseasy.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PaidBillsAdapter(
    private val bills: List<BillSettlement>,
    private val onClick: (BillSettlement) -> Unit
) : RecyclerView.Adapter<PaidBillsAdapter.BillViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BillViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_paid_bill, parent, false)
        return BillViewHolder(view)
    }

    override fun onBindViewHolder(holder: BillViewHolder, position: Int) {
        holder.bind(bills[position])
    }

    override fun getItemCount() = bills.size

    // PaidBillsAdapter.kt
    inner class BillViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvBillNumber: TextView = view.findViewById(R.id.tvBillNumber)
        private val tvRoomGuest: TextView = view.findViewById(R.id.tvRoomGuest)
        private val tvAmount: TextView = view.findViewById(R.id.tvAmount)
        private val tvType: TextView = view.findViewById(R.id.tvBillType)
        private val tvDate: TextView = view.findViewById(R.id.tvDate)

        fun bind(bill: BillSettlement) {
            tvBillNumber.text = "Bill No: ${bill.billNumber ?: "N/A"}"
            tvRoomGuest.text = "Room ${bill.roomName} - ${bill.guestName}"
            tvAmount.text = "₹%.2f".format(bill.grandTotal)
            tvType.text = bill.billType
            tvDate.text = "Settled: " + SimpleDateFormat(
                "dd MMM yyyy, hh:mm a", Locale.getDefault()
            ).format(Date(bill.settledAt))

            itemView.setOnClickListener { onClick(bill) }
        }
    }
}