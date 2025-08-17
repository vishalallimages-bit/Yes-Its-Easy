package com.example.common.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.common.data.DataRepository
class BedroomViewModelFactory(
    private val repository: DataRepository,
    private val organizationId: Long,
    private val hotelId: Long
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BedroomViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BedroomViewModel(repository, organizationId, hotelId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

