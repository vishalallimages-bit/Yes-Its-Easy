package com.example.bedexpert.ui.views

import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.*

class BookingGridSyncHelper(
    private val recyclerDays: RecyclerView,
    private val recyclerRoomRows: RecyclerView
) {
    private var lastScrollPosition = 0
    private var lastOffset = 0
    private var isProgrammaticScroll = false

    // Sync scroll position from days to grid
    fun syncScrollPosition() {
        val layoutManager = recyclerDays.layoutManager as? LinearLayoutManager ?: return
        val firstVisiblePosition = layoutManager.findFirstVisibleItemPosition()
        val firstVisibleView = layoutManager.findViewByPosition(firstVisiblePosition)
        val offset = firstVisibleView?.left ?: 0

        lastScrollPosition = firstVisiblePosition
        lastOffset = offset

        for (i in 0 until recyclerRoomRows.childCount) {
            val rowView = recyclerRoomRows.getChildAt(i)
            val recyclerCells = rowView?.findViewById<RecyclerView>(com.example.bedexpert.R.id.recyclerCells)
            val cellLayoutManager = recyclerCells?.layoutManager as? LinearLayoutManager
            cellLayoutManager?.scrollToPositionWithOffset(firstVisiblePosition, offset)
        }
    }

    // Listen for day row scroll and update grid
    fun getScrollListener(onUpdateMonth: () -> Unit): RecyclerView.OnScrollListener {
        return object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dx != 0 && !isProgrammaticScroll) {
                    syncScrollPosition()
                    onUpdateMonth()
                }
            }
        }
    }

    // If you need to scroll programmatically (e.g., jump to today)
    fun programmaticScrollTo(position: Int, offset: Int = 0) {
        isProgrammaticScroll = true
        (recyclerDays.layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(position, offset)
        syncScrollPosition()
        isProgrammaticScroll = false
    }
}
