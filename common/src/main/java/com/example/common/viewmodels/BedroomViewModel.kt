package com.example.common.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.common.data.entities.Bedroom
import com.example.common.data.DataRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
class BedroomViewModel(
    private val repository: DataRepository,
    private val organizationId: Long,
    private val hotelId: Long
) : ViewModel() {

    val allBedrooms: StateFlow<List<Bedroom>> =
        repository.getAllRoomsFlow(organizationId, hotelId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun insertBedroom(bedroom: Bedroom) = viewModelScope.launch {
        repository.insertBedroom(bedroom.copy(organizationId = organizationId, hotelId = hotelId))
    }
    fun updateBedroom(bedroom: Bedroom) = viewModelScope.launch {
        repository.updateBedroom(bedroom.copy(organizationId = organizationId, hotelId = hotelId))
    }
    fun deleteBedroom(bedroom: Bedroom) = viewModelScope.launch {
        repository.deleteBedroom(bedroom.copy(organizationId = organizationId, hotelId = hotelId))
    }
}
