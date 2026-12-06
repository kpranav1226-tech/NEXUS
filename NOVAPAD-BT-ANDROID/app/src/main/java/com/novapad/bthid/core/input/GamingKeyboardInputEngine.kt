package com.novapad.bthid.core.input

/**
 * Pure-Kotlin multi-touch input state machine for Gaming Keyboard Mode.
 *
 * Tracks independent pointer ownership (`pointerId -> KeyBinding`) so that:
 * - At least 6+ simultaneous touch contacts work independently.
 * - Releasing one finger never releases another finger's key.
 * - Holding a key never emits duplicate key-down HID reports.
 * - Touch cancellation, rotation, or BT disconnect can cleanly release all active keys.
 */
class GamingKeyboardInputEngine {

    data class KeyBinding(
        val id: String,
        val code: Byte,
        val isModifier: Boolean = false
    )

    data class HidKeyboardSnapshot(
        val modifiers: Byte,
        val keys: List<Byte>
    )

    private val pointerToBinding = mutableMapOf<Long, KeyBinding>()
    private val activeKeyCounts = LinkedHashMap<Byte, Int>()
    private val activeModifierCounts = mutableMapOf<Byte, Int>()

    private var lastEmittedSnapshot = HidKeyboardSnapshot(0x00, emptyList())

    /**
     * Registers a pointer down on [binding].
     * Returns a new [HidKeyboardSnapshot] only if the effective HID state changed.
     */
    @Synchronized
    fun onPointerDown(pointerId: Long, binding: KeyBinding): HidKeyboardSnapshot? {
        val existing = pointerToBinding[pointerId]
        if (existing != null) {
            if (existing.id == binding.id) {
                return null // Already owned by this pointer; never emit duplicate key-down
            }
            decrementBinding(existing)
        }
        pointerToBinding[pointerId] = binding
        incrementBinding(binding)
        return emitIfChanged()
    }

    /**
     * Registers a pointer up or cancellation for [pointerId].
     * Returns a new [HidKeyboardSnapshot] only if the effective HID state changed.
     */
    @Synchronized
    fun onPointerUpOrCancel(pointerId: Long): HidKeyboardSnapshot? {
        val removed = pointerToBinding.remove(pointerId) ?: return null
        decrementBinding(removed)
        return emitIfChanged()
    }

    /**
     * Global safety release for screen close, rotation, touch cancellation, or BT disconnect.
     * Returns an empty [HidKeyboardSnapshot] if any key/modifier was active or [force] is true.
     */
    @Synchronized
    fun releaseAll(force: Boolean = false): HidKeyboardSnapshot? {
        val hadState = pointerToBinding.isNotEmpty() ||
            activeKeyCounts.isNotEmpty() ||
            activeModifierCounts.isNotEmpty() ||
            lastEmittedSnapshot.modifiers != 0.toByte() ||
            lastEmittedSnapshot.keys.isNotEmpty()

        pointerToBinding.clear()
        activeKeyCounts.clear()
        activeModifierCounts.clear()

        if (!hadState && !force) return null
        val empty = HidKeyboardSnapshot(0x00, emptyList())
        lastEmittedSnapshot = empty
        return empty
    }

    @Synchronized
    fun pressedKeyIds(): Set<String> = pointerToBinding.values.mapTo(LinkedHashSet()) { it.id }

    @Synchronized
    fun activePointerCount(): Int = pointerToBinding.size

    @Synchronized
    fun hasPointer(pointerId: Long): Boolean = pointerToBinding.containsKey(pointerId)

    @Synchronized
    fun currentSnapshot(): HidKeyboardSnapshot = buildSnapshot()

    private fun incrementBinding(binding: KeyBinding) {
        if (binding.isModifier) {
            activeModifierCounts[binding.code] = (activeModifierCounts[binding.code] ?: 0) + 1
        } else {
            activeKeyCounts[binding.code] = (activeKeyCounts[binding.code] ?: 0) + 1
        }
    }

    private fun decrementBinding(binding: KeyBinding) {
        if (binding.isModifier) {
            val count = activeModifierCounts[binding.code] ?: 0
            if (count <= 1) activeModifierCounts.remove(binding.code)
            else activeModifierCounts[binding.code] = count - 1
        } else {
            val count = activeKeyCounts[binding.code] ?: 0
            if (count <= 1) activeKeyCounts.remove(binding.code)
            else activeKeyCounts[binding.code] = count - 1
        }
    }

    private fun buildSnapshot(): HidKeyboardSnapshot {
        var modMask = 0
        for ((bit, count) in activeModifierCounts) {
            if (count > 0) modMask = modMask or (bit.toInt() and 0xFF)
        }
        val keys = activeKeyCounts.entries
            .filter { it.value > 0 }
            .map { it.key }
            .take(6)
        return HidKeyboardSnapshot(modMask.toByte(), keys)
    }

    private fun emitIfChanged(): HidKeyboardSnapshot? {
        val next = buildSnapshot()
        if (next == lastEmittedSnapshot) return null
        lastEmittedSnapshot = next
        return next
    }
}
