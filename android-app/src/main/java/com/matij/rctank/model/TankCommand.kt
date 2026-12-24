package com.matij.rctank.model

/**
 * Data class representing a command for the tank
 * 
 * @param leftTrack Speed for left track (-100 to 100)
 * @param rightTrack Speed for right track (-100 to 100)
 * @param turret Rotation for turret (-100 to 100)
 */
data class TankCommand(
    val leftTrack: Int = 0,
    val rightTrack: Int = 0,
    val turret: Int = 0
) {
    companion object {
        const val MIN_VALUE = -100
        const val MAX_VALUE = 100
        const val NEUTRAL_VALUE = 0
        const val CENTER_SLIDER = 50
    }

    /**
     * Convert slider value (0-100) to command value (-100 to 100)
     */
    fun sliderToCommandValue(sliderValue: Int): Int {
        return (sliderValue - CENTER_SLIDER) * 2
    }

    /**
     * Convert command value (-100 to 100) to slider value (0-100)
     */
    fun commandToSliderValue(commandValue: Int): Int {
        return (commandValue / 2) + CENTER_SLIDER
    }

    /**
     * Clamp value to valid range
     */
    fun clamp(value: Int): Int {
        return value.coerceIn(MIN_VALUE, MAX_VALUE)
    }

    /**
     * Check if all values are neutral (stopped)
     */
    fun isNeutral(): Boolean {
        return leftTrack == NEUTRAL_VALUE && 
               rightTrack == NEUTRAL_VALUE && 
               turret == NEUTRAL_VALUE
    }

    /**
     * Check if tank will move forward (both tracks positive)
     */
    fun isMovingForward(): Boolean {
        return leftTrack > NEUTRAL_VALUE && rightTrack > NEUTRAL_VALUE
    }

    /**
     * Check if tank will move backward (both tracks negative)
     */
    fun isMovingBackward(): Boolean {
        return leftTrack < NEUTRAL_VALUE && rightTrack < NEUTRAL_VALUE
    }

    /**
     * Check if tank will turn (tracks have different directions)
     */
    fun isTurning(): Boolean {
        return (leftTrack > NEUTRAL_VALUE && rightTrack < NEUTRAL_VALUE) ||
               (leftTrack < NEUTRAL_VALUE && rightTrack > NEUTRAL_VALUE)
    }

    /**
     * Check if turret is rotating
     */
    fun isTurretMoving(): Boolean {
        return turret != NEUTRAL_VALUE
    }

    override fun toString(): String {
        return "TankCommand(L=${leftTrack}, R=${rightTrack}, T=${turret})"
    }
}
