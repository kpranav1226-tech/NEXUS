package com.novapad.bthid.features.navigation

enum class NavPanelId(
    val title: String,
    val shortTitle: String,
    val subtitle: String
) {
    MOUSE("Touch Mouse", "Mouse", "Touchpad"),
    KEYBOARD("Keyboard", "Keys", "Mech & Gaming"),
    AIR_MOUSE("Air Mouse", "Air", "Motion"),
    GAMEPAD("PS5 Controller", "Pad", "DualSense")
}

enum class NavigationPlacement(val label: String) {
    BOTTOM("Bottom Bar"),
    TOP("Top Bar"),
    LEFT_RAIL("Left Rail"),
    RIGHT_RAIL("Right Rail"),
    FLOATING("Floating Pill")
}

data class NavigationLayoutSettings(
    val order: List<NavPanelId> = DEFAULT_ORDER,
    val placement: NavigationPlacement = NavigationPlacement.LEFT_RAIL
) {
    companion object {
        val DEFAULT_ORDER = listOf(
            NavPanelId.MOUSE,
            NavPanelId.KEYBOARD,
            NavPanelId.AIR_MOUSE,
            NavPanelId.GAMEPAD
        )
    }
}
