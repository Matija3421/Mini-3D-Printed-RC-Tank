package com.matij.rctank.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.io.IOException
import java.io.OutputStream
import java.util.*

/**
 * Manager for Bluetooth operations
 * Handles connection, disconnection, and data sending
 */
class BluetoothManager(private val context: Context) {

    companion object {
        private const val TAG = "BluetoothManager"
        private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var connectedDevice: BluetoothDevice? = null
    private var connectionCallback: ConnectionCallback? = null
    private var dataCallback: DataCallback? = null

    interface ConnectionCallback {
        fun onConnected(device: BluetoothDevice)
        fun onDisconnected()
        fun onConnectionFailed(error: String)
    }

    interface DataCallback {
        fun onDataSent(bytes: ByteArray)
        fun onDataReceived(data: ByteArray)
        fun onError(error: String)
    }

    fun init() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    }

    fun isBluetoothAvailable(): Boolean {
        return bluetoothAdapter != null
    }

    fun isBluetoothEnabled(): Boolean {
        return bluetoothAdapter?.isEnabled ?: false
    }

    fun isConnected(): Boolean {
        return bluetoothSocket != null && bluetoothSocket?.isConnected == true
    }

    fun getConnectedDevice(): BluetoothDevice? {
        return connectedDevice
    }

    fun getBondedDevices(): Set<BluetoothDevice>? {
        return bluetoothAdapter?.bondedDevices
    }

    fun connect(device: BluetoothDevice, callback: ConnectionCallback) {
        connectionCallback = callback
        disconnect()

        connectedDevice = device

        Thread {
            try {
                @SuppressLint("MissingPermission")
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                bluetoothSocket = socket
                socket.connect()
                outputStream = socket.outputStream

                // Notify on UI thread
                android.os.Handler(context.mainLooper).post {
                    callback.onConnected(device)
                }
            } catch (e: Exception) {
                android.os.Handler(context.mainLooper).post {
                    callback.onConnectionFailed(e.message ?: "Unknown error")
                }
                disconnect()
            }
        }.start()
    }

    fun disconnect() {
        try { outputStream?.close() } catch (e: IOException) {}
        try { bluetoothSocket?.close() } catch (e: IOException) {}
        outputStream = null
        bluetoothSocket = null
        connectedDevice = null
        connectionCallback?.onDisconnected()
    }

    fun sendData(data: ByteArray): Boolean {
        if (outputStream == null || !isConnected()) {
            dataCallback?.onError("Not connected")
            return false
        }

        return try {
            outputStream?.write(data)
            outputStream?.flush()
            dataCallback?.onDataSent(data)
            true
        } catch (e: IOException) {
            dataCallback?.onError(e.message ?: "Send failed")
            disconnect()
            false
        }
    }

    fun setConnectionCallback(callback: ConnectionCallback) {
        connectionCallback = callback
    }

    fun setDataCallback(callback: DataCallback) {
        dataCallback = callback
    }

    fun cleanup() {
        disconnect()
        connectionCallback = null
        dataCallback = null
    }

    /**
     * Check if Bluetooth permissions are granted
     */
    fun hasPermissions(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }
}
