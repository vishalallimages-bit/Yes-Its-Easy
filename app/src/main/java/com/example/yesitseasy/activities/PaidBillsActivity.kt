package com.example.yesitseasy.activities

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.BillSettlement
import com.example.yesitseasy.fragments.PaidBillDetailDialogFragment
import com.example.yesitseasy.adapters.PaidBillsAdapter
import com.example.yesitseasy.databinding.ActivityPaidBillsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PaidBillsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPaidBillsBinding

    private val organizationId: Long by lazy {
        intent.getLongExtra("organizationId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE)
                .getLong("organizationId", 1L)
    }

    private val hotelId: Long by lazy {
        intent.getLongExtra("hotelId", 0L)
            .takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE)
                .getLong("currentHotelId", -1L)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPaidBillsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
    }

    private fun setupRecyclerView() {
        binding.recyclerViewPaidBills.layoutManager = LinearLayoutManager(this)

        lifecycleScope.launch {
            val bills = withContext(Dispatchers.IO) {
                AppCommonDatabase.Companion.getDatabase(this@PaidBillsActivity)
                    .billSettlementDao()
                    .getAllBillsForHotel(organizationId, hotelId)
            }

            val adapter = PaidBillsAdapter(bills) { bill ->
                showBillDetail(bill)
            }

            binding.recyclerViewPaidBills.adapter = adapter
        }
    }

    private fun showBillDetail(bill: BillSettlement) {
        val dialog = PaidBillDetailDialogFragment.Companion.newInstance(bill)
        dialog.show(supportFragmentManager, "paid_bill_detail")
    }
}