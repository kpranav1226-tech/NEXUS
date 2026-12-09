package com.novapad.bthid.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusNavigationBackStackTest {

    @Test
    fun childNavigationPopsToExactPreviousScreen() {
        val controller = NexusBackStackController(NexusRoute.HOME)

        controller.push(NexusRoute.MOUSE)
        controller.push(NexusRoute.MOUSE_SETTINGS)
        assertEquals(NexusRoute.MOUSE_SETTINGS, controller.currentRoute)
        assertTrue(controller.canPop)

        assertEquals(NexusRoute.MOUSE, controller.pop())
        assertEquals(NexusRoute.HOME, controller.pop())
        assertFalse(controller.canPop)
        assertNull(controller.pop())
    }

    @Test
    fun deepNavigationStackPreservesFullHistory() {
        val controller = NexusBackStackController(NexusRoute.HOME)
        controller.selectHubTab(NexusRoute.SETTINGS)
        controller.push(NexusRoute.CONNECTIONS)
        controller.push(NexusRoute.CONNECTION_DIAGNOSTICS)

        assertEquals(
            listOf(
                NexusRoute.HOME,
                NexusRoute.SETTINGS,
                NexusRoute.CONNECTIONS,
                NexusRoute.CONNECTION_DIAGNOSTICS
            ),
            controller.stack
        )

        assertEquals(NexusRoute.CONNECTIONS, controller.pop())
        assertEquals(NexusRoute.SETTINGS, controller.pop())
        assertEquals(NexusRoute.HOME, controller.pop())
        assertNull(controller.pop())
    }

    @Test
    fun hubTabSwitchingAvoidsDuplicateHubEntries() {
        val controller = NexusBackStackController(NexusRoute.HOME)
        controller.selectHubTab(NexusRoute.PC_MONITOR)
        controller.selectHubTab(NexusRoute.SETTINGS)
        controller.selectHubTab(NexusRoute.CONTROL_HUB)

        assertEquals(listOf(NexusRoute.HOME, NexusRoute.CONTROL_HUB), controller.stack)
        assertEquals(NexusRoute.HOME, controller.pop())

        controller.selectHubTab(NexusRoute.SETTINGS)
        controller.selectHubTab(NexusRoute.HOME)
        assertEquals(listOf(NexusRoute.HOME), controller.stack)
    }

    @Test
    fun onboardingToHomeClearsOnboardingFromStack() {
        val controller = NexusBackStackController(NexusRoute.ONBOARDING)
        controller.push(NexusRoute.HOME)
        assertEquals(listOf(NexusRoute.HOME), controller.stack)
        assertFalse(controller.canPop)
    }

    @Test
    fun doubleBackAtRootRequiresSecondPressWithinWindow() {
        val controller = NexusBackStackController(NexusRoute.HOME)

        assertEquals(RootBackAction.SHOW_EXIT_PROMPT, controller.handleRootBackPress(1000L))
        assertEquals(RootBackAction.EXIT_APP, controller.handleRootBackPress(2500L))

        // Expired window requires prompt again
        assertEquals(RootBackAction.SHOW_EXIT_PROMPT, controller.handleRootBackPress(5000L))
        assertEquals(RootBackAction.SHOW_EXIT_PROMPT, controller.handleRootBackPress(7501L))

        // Navigating resets exit timer
        controller.push(NexusRoute.AIR_MOUSE)
        controller.pop()
        assertEquals(RootBackAction.SHOW_EXIT_PROMPT, controller.handleRootBackPress(8000L))
    }
}
