package com.novapad.bthid

import com.novapad.bthid.features.navigation.NavPanelId
import com.novapad.bthid.features.navigation.NavigationDragDropController
import com.novapad.bthid.features.navigation.NavigationLayoutSettings
import com.novapad.bthid.features.navigation.NavigationPlacement
import org.junit.Assert.*
import org.junit.Test

class NavigationLayoutControllerTest {

    @Test
    fun `moveLeftOrUp and moveRightOrDown reorder panels accurately with boundary safety`() {
        val initial = NavigationLayoutSettings.DEFAULT_ORDER
        // [MOUSE, KEYBOARD, AIR_MOUSE, GAMEPAD]
        val movedRight = NavigationDragDropController.moveRightOrDown(initial, 0)
        assertEquals(listOf(NavPanelId.KEYBOARD, NavPanelId.MOUSE, NavPanelId.AIR_MOUSE, NavPanelId.GAMEPAD), movedRight)

        val movedLeft = NavigationDragDropController.moveLeftOrUp(movedRight, 2)
        assertEquals(listOf(NavPanelId.KEYBOARD, NavPanelId.AIR_MOUSE, NavPanelId.MOUSE, NavPanelId.GAMEPAD), movedLeft)

        // Boundary no-ops
        assertEquals(initial, NavigationDragDropController.moveLeftOrUp(initial, 0))
        assertEquals(initial, NavigationDragDropController.moveRightOrDown(initial, initial.lastIndex))
    }

    @Test
    fun `drag reorder and validateOrder preserve all required panels without duplicates`() {
        val reordered = NavigationDragDropController.reorder(NavigationLayoutSettings.DEFAULT_ORDER, 2, 0)
        assertEquals(listOf(NavPanelId.AIR_MOUSE, NavPanelId.MOUSE, NavPanelId.KEYBOARD, NavPanelId.GAMEPAD), reordered)

        val validated = NavigationDragDropController.validateOrder(listOf(NavPanelId.KEYBOARD, NavPanelId.KEYBOARD))
        assertEquals(4, validated.size)
        assertEquals(NavPanelId.KEYBOARD, validated.first())
    }

    @Test
    fun `default settings and placement enum cover all supported positions`() {
        val def = NavigationLayoutSettings()
        assertEquals(NavigationPlacement.LEFT_RAIL, def.placement)
        assertEquals(5, NavigationPlacement.entries.size)
        assertTrue(NavigationPlacement.RIGHT_RAIL in NavigationPlacement.entries)
    }
}
