package com.novapad.bthid.features.navigation

/**
 * Pure-Kotlin state controller for reordering navigation panels via drag-and-drop
 * or accessible Move Left/Right/Up/Down buttons.
 */
object NavigationDragDropController {

    fun validateOrder(order: List<NavPanelId>): List<NavPanelId> {
        val seen = LinkedHashSet<NavPanelId>()
        for (item in order) seen.add(item)
        for (required in NavigationLayoutSettings.DEFAULT_ORDER) {
            seen.add(required)
        }
        return seen.toList()
    }

    fun moveLeftOrUp(order: List<NavPanelId>, index: Int): List<NavPanelId> {
        if (index <= 0 || index >= order.size) return order
        return reorder(order, index, index - 1)
    }

    fun moveRightOrDown(order: List<NavPanelId>, index: Int): List<NavPanelId> {
        if (index < 0 || index >= order.size - 1) return order
        return reorder(order, index, index + 1)
    }

    fun reorder(order: List<NavPanelId>, fromIndex: Int, toIndex: Int): List<NavPanelId> {
        if (fromIndex == toIndex || fromIndex !in order.indices || toIndex !in order.indices) {
            return order
        }
        val mutable = order.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }
}
