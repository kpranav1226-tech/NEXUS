package com.novapad.bthid.features.mouse.gestures

import com.novapad.bthid.bluetooth.BluetoothHidController
import kotlinx.coroutines.delay

/**
 * Translates recognized [GestureAction] items into actual Bluetooth HID mouse/keyboard reports,
 * guaranteeing clean button and modifier release.
 */
object GestureActionMapper {

    suspend fun executeAction(
        action: GestureAction,
        hidController: BluetoothHidController,
        primaryBtnIndex: Int,
        secondaryBtnIndex: Int
    ) {
        when (action.type) {
            GestureActionType.LEFT_CLICK -> {
                hidController.setMouseButton(primaryBtnIndex, true)
                delay(35L)
                hidController.setMouseButton(primaryBtnIndex, false)
            }
            GestureActionType.RIGHT_CLICK -> {
                hidController.setMouseButton(secondaryBtnIndex, true)
                delay(35L)
                hidController.setMouseButton(secondaryBtnIndex, false)
            }
            GestureActionType.MIDDLE_CLICK -> {
                hidController.setMouseButton(2, true)
                delay(35L)
                hidController.setMouseButton(2, false)
            }
            GestureActionType.DOUBLE_CLICK -> {
                repeat(2) { idx ->
                    hidController.setMouseButton(primaryBtnIndex, true)
                    delay(30L)
                    hidController.setMouseButton(primaryBtnIndex, false)
                    if (idx == 0) delay(55L)
                }
            }
            GestureActionType.KEY_SHORTCUT -> {
                if (action.keyCode != 0x00.toByte()) {
                    hidController.sendKeyTap(action.keyCode, action.modifierMask)
                }
            }
            GestureActionType.NONE -> Unit
        }
    }
}
