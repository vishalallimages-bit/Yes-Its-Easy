package com.example.bedexpert.ui.views

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.bedexpert.R
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.*

class DaysAdapter(private val days: List<Date>) : RecyclerView.Adapter<DaysAdapter.DayViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())
    private val today = LocalDate.now()

    class DayViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtDate: TextView = view.findViewById(R.id.txtDate)
        val txtDay: TextView = view.findViewById(R.id.txtDay)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.bedexpert_item_day, parent, false)
        return DayViewHolder(view)
    }

    override fun onBindViewHolder(holder: DayViewHolder, position: Int) {
        val day = days[position]
        holder.txtDate.text = dateFormat.format(day)
        holder.txtDay.text = dayFormat.format(day)
        holder.itemView.contentDescription = "Day ${dateFormat.format(day)}, ${dayFormat.format(day)}"

        val localDate = day.toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
        when {
            localDate.isEqual(today) -> {
                holder.itemView.setBackgroundColor(ContextCompat.getColor(holder.itemView.context, R.color.bedexpert_very_light_grey))
            }
            localDate.dayOfWeek.value == 5 -> { // Friday
                holder.itemView.setBackgroundColor(ContextCompat.getColor(holder.itemView.context, R.color.bedexpert_very_light_grey))
            }
            localDate.dayOfWeek.value == 6 -> { // Saturday
                holder.itemView.setBackgroundColor(ContextCompat.getColor(holder.itemView.context, R.color.bedexpert_very_light_grey))
            }
            else -> {
                holder.itemView.setBackgroundColor(ContextCompat.getColor(holder.itemView.context, android.R.color.transparent))
            }
        }
    }

    override fun getItemCount(): Int = days.size
}