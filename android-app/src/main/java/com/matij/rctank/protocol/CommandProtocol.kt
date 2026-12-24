package com.matij.rctank.protocol

/**
 * Protocol for communicating with ESP32 tank controller
 * 
 * Binary Protocol:
 * - Header: 0xAA (1 byte)
 * - Left Track: signed byte (-127 to +127)
 * - Right Track: signed byte (-127 to +127)
 * - Turret: signed byte (-127 to +127)
 * - Footer: 0x55 (1 byte)
 * 
 * Total: 5 bytes per command
 */
class CommandProtocol {

    companion object {
        // Protocol constants
        const val HEADER: Byte = 0xAA.toByte()
        const val FOOTER: Byte = 0x55.toByte()
        const val COMMAND_LENGTH = 5
        
        // Value ranges
        const val MIN_COMMAND_VALUE = -100
        const val MAX_COMMAND_VALUE = 100
        const val MIN_BYTE_VALUE: Byte = -127
        const val MAX_BYTE_VALUE: Byte = 127
    }

    /**
     * Create command packet from track and turret values
     * 
     * @param leftTrack Left track speed (-100 to 100)
     * @param rightTrack Right track speed (-100 to 100)
     * @param turret Turret rotation (-100 to 100)
     * @return Byte array containing the command packet
     */
    fun createCommand(leftTrack: Int, rightTrack: Int, turret: Int): ByteArray {
        val leftByte = mapValueToByte(leftTrack)
        val rightByte = mapValueToByte(rightTrack)
        val turretByte = mapValueToByte(turret)
        
        return byteArrayOf(
            HEADER,
            leftByte,
            rightByte,
            turretByte,
            FOOTER
        )
    }

    /**
     * Map command value (-100 to 100) to byte (-127 to 127)
     * 
     * The mapping formula: byte = (input * 127) / 100
     * This preserves the sign and scales proportionally
     */
    fun mapValueToByte(value: Int): Byte {
        val clamped = value.coerceIn(MIN_COMMAND_VALUE, MAX_COMMAND_VALUE)
        return ((clamped * 127) / 100).toByte()
    }

    /**
     * Map byte value (-127 to 127) back to command value (-100 to 100)
     */
    fun mapByteToValue(byte: Byte): Int {
        return ((byte.toInt() * 100) / 127).coerceIn(MIN_COMMAND_VALUE, MAX_COMMAND_VALUE)
    }

    /**
     * Parse command packet from byte array
     * 
     * @param data Byte array containing the command
     * @return Triple of (leftTrack, rightTrack, turret) or null if invalid
     */
    fun parseCommand(data: ByteArray): Triple<Int, Int, Int>? {
        if (data.size != COMMAND_LENGTH) return null
        if (data[0] != HEADER || data[4] != FOOTER) return null
        
        val left = mapByteToValue(data[1])
        val right = mapByteToValue(data[2])
        val turret = mapByteToValue(data[3])
        
        return Triple(left, right, turret)
    }

    /**
     * Validate command packet
     * 
     * @param data Byte array to validate
     * @return true if valid command packet
     */
    fun isValidCommand(data: ByteArray): Boolean {
        if (data.size != COMMAND_LENGTH) return false
        if (data[0] != HEADER) return false
        if (data[4] != FOOTER) return false
        return true
    }

    /**
     * Create stop command (all values at 0)
     */
    fun createStopCommand(): ByteArray {
        return createCommand(0, 0, 0)
    }

    /**
     * Create forward command
     * 
     * @param speed Speed for both tracks (0-100)
     */
    fun createForwardCommand(speed: Int): ByteArray {
        val clampedSpeed = speed.coerceIn(0, MAX_COMMAND_VALUE)
        return createCommand(clampedSpeed, clampedSpeed, 0)
    }

    /**
     * Create backward command
     * 
     * @param speed Speed for both tracks (0-100)
     */
    fun createBackwardCommand(speed: Int): ByteArray {
        val clampedSpeed = speed.coerceIn(0, MAX_COMMAND_VALUE)
        return createCommand(-clampedSpeed, -clampedSpeed, 0)
    }

    /**
     * Create pivot turn command
     * 
     * @param direction true for right, false for left
     * @param speed Speed for tracks (0-100)
     */
    fun createPivotTurnCommand(direction: Boolean, speed: Int): ByteArray {
        val clampedSpeed = speed.coerceIn(0, MAX_COMMAND_VALUE)
        val left = if (direction) clampedSpeed else -clampedSpeed
        val right = if (direction) -clampedSpeed else clampedSpeed
        return createCommand(left, right, 0)
    }

    /**
     * Create turret rotation command
     * 
     * @param direction true for right, false for left
     * @param speed Rotation speed (0-100)
     */
    fun createTurretCommand(direction: Boolean, speed: Int): ByteArray {
        val clampedSpeed = speed.coerceIn(0, MAX_COMMAND_VALUE)
        val turretValue = if (direction) clampedSpeed else -clampedSpeed
        return createCommand(0, 0, turretValue)
    }

    /**
     * Print command as hex string for debugging
     */
    fun commandToHex(command: ByteArray): String {
        return command.joinToString(" ") { byte ->
            "0x" + (byte.toInt() and 0xFF).toString(16).uppercase()
        }
    }
}
