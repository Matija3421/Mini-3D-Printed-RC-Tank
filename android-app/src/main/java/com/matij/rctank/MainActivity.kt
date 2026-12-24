package com.matij.rctank

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.UUID

/**
 * Main Activity for Excavator RC Remote Control
 * 
 * Features:
 * - Left Track: Vertical slider (returns to center when released)
 * - Right Track: Vertical slider (returns to center when released)
 * - Turret: Horizontal slider (returns to center when released)
 * - Landscape orientation for comfortable use
 * 
 * Communicates with ESP32 via Bluetooth
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "ExcavatorRC"
        private const val REQUEST_ENABLE_BT = 1
        private const val REQUEST_BLUETOOTH_PERMISSIONS = 2
        private const val REQUEST_LOCATION_PERMISSION = 3
        
        // BLE GATT service/characteristic exposed by the ESP32 firmware
        // (arduino/program_RC_tank_esp32_ble/program_RC_tank_esp32_ble.ino)
        private val SERVICE_UUID = UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b")
        private val CHARACTERISTIC_UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
        private const val SCAN_PERIOD_MS = 3_000L
        // Re-send the current command while connected so a held slider keeps
        // the motors running (the ESP32 failsafe stops them after 250 ms of
        // silence). 100 ms heartbeat < 250 ms failsafe.
        private const val HEARTBEAT_MS = 100L
    }

    // Activity Result Launchers
    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            showToast("Bluetooth enabled")
            initBluetooth()
        } else {
            showToast("Bluetooth is required for this app")
        }
    }

    private val bluetoothPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            showDeviceList()
        } else {
            showToast("Permissions are required to connect to Bluetooth devices")
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showDeviceList()
        } else {
            showToast("Permissions are required to connect to Bluetooth devices")
        }
    }

    private val bluetoothConnectPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            initBluetooth()
        } else {
            showToast("Bluetooth permission is required for this app")
        }
    }

    // UI Elements
    private lateinit var connectButton: Button
    private lateinit var leftTrackSlider: SeekBar
    private lateinit var rightTrackSlider: SeekBar
    private lateinit var turretSlider: SeekBar
    private lateinit var turretValue: TextView
    private lateinit var statusText: TextView
    private lateinit var connectionIndicator: View

    // Bluetooth (BLE GATT)
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var commandCharacteristic: BluetoothGattCharacteristic? = null
    private var connectedDevice: BluetoothDevice? = null
    private var isConnected = false

    // Track state
    private var leftTrackSpeed = 0
    private var rightTrackSpeed = 0
    private var turretPosition = 0

    // Command sending with throttling
    private var lastCommandTime = 0L
    private val COMMAND_THROTTLE_MS = 50L

    // Heartbeat: sliders only send on change, so holding one still would let the
    // ESP32 failsafe stop the motors. Re-send the current command periodically.
    private val heartbeatHandler = Handler(Looper.getMainLooper())
    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (isConnected) sendCommand()
            heartbeatHandler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize UI
        initViews()
        setupSliderListeners()
        setupConnectionButton()

        // Initialize Bluetooth
        initBluetooth()

        // Start the command heartbeat (no-op until connected)
        heartbeatHandler.postDelayed(heartbeatRunnable, HEARTBEAT_MS)
    }

    private fun initViews() {
        connectButton = findViewById(R.id.connectButton)
        leftTrackSlider = findViewById(R.id.leftSlider)
        rightTrackSlider = findViewById(R.id.rightSlider)
        turretSlider = findViewById(R.id.turretSlider)
        turretValue = findViewById(R.id.turretValueText)
        statusText = findViewById(R.id.statusText)
        connectionIndicator = findViewById(R.id.connectionIndicator)

        updateConnectionStatus()
    }

    private fun setupSliderListeners() {
        // Left Track Slider - Vertical
        leftTrackSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                leftTrackSpeed = (progress - 50) * 2
                if (fromUser && isConnected) sendCommand()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                // Stop the motor immediately, then spring the thumb back to center
                leftTrackSpeed = 0
                if (isConnected) sendCommand()
                Handler(Looper.getMainLooper()).postDelayed({ leftTrackSlider.progress = 50 }, 100)
            }
        })

        // Right Track Slider - Vertical
        rightTrackSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                rightTrackSpeed = (progress - 50) * 2
                if (fromUser && isConnected) sendCommand()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                // Stop the motor immediately, then spring the thumb back to center
                rightTrackSpeed = 0
                if (isConnected) sendCommand()
                Handler(Looper.getMainLooper()).postDelayed({ rightTrackSlider.progress = 50 }, 100)
            }
        })

        // Turret Slider - Horizontal
        turretSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                turretPosition = (progress - 50) * 2
                updateTurretValueDisplay()
                if (fromUser && isConnected) sendCommand()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                // Stop the motor immediately, then spring the thumb back to center
                turretPosition = 0
                updateTurretValueDisplay()
                if (isConnected) sendCommand()
                Handler(Looper.getMainLooper()).postDelayed({ turretSlider.progress = 50 }, 100)
            }
        })
    }

    private fun updateTurretValueDisplay() {
        turretValue.text = when {
            turretPosition > 30 -> "Right →"
            turretPosition < -30 -> "← Left"
            else -> "Center"
        }
        turretValue.setTextColor(getSpeedColor(turretPosition))
    }

    private fun getSpeedColor(value: Int): Int {
        return when {
            value > 0 -> Color.GREEN
            value < 0 -> Color.RED
            else -> Color.BLACK
        }
    }

    private fun setupConnectionButton() {
        connectButton.setOnClickListener {
            if (isConnected) {
                disconnectDevice()
            } else {
                if (checkBluetoothPermissions()) {
                    showDeviceList()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun initBluetooth() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showToast("Bluetooth not supported on this device")
            return
        }
        // On Android 12+ (API 31+) BluetoothAdapter calls such as isEnabled() and the
        // ACTION_REQUEST_ENABLE intent require the runtime permission BLUETOOTH_CONNECT.
        // Request it first - launching the enable dialog without it throws SecurityException.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            bluetoothConnectPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        if (!bluetoothAdapter!!.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            enableBluetoothLauncher.launch(enableBtIntent)
        } else {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            registerReceiver(bluetoothStateReceiver, filter)
        }
    }

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    when (state) {
                        BluetoothAdapter.STATE_OFF -> {
                            showToast("Bluetooth turned off")
                            disconnectDevice()
                        }
                        BluetoothAdapter.STATE_ON -> {
                            showToast("Bluetooth turned on")
                        }
                    }
                }
            }
        }
    }

    private fun checkBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when {
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED -> true
                else -> {
                    bluetoothPermissionsLauncher.launch(
                        arrayOf(
                            Manifest.permission.BLUETOOTH_SCAN,
                            Manifest.permission.BLUETOOTH_CONNECT
                        )
                    )
                    false
                }
            }
        } else {
            when {
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED -> true
                else -> {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    false
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showDeviceList() {
        val adapter = bluetoothAdapter ?: run {
            showToast("Bluetooth not available")
            return
        }
        val scanner = adapter.bluetoothLeScanner
        val found = LinkedHashMap<String, BluetoothDevice>()
        // Include already-bonded devices so a previously paired tank is listed instantly
        adapter.bondedDevices.forEach { found[it.address] = it }

        if (scanner == null) {
            showDeviceDialog(found.values.toList())
            return
        }

        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                result.device?.let { found[it.address] = it }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "BLE scan failed: $errorCode")
            }
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        showToast("Scanning for the tank controller...")
        try {
            scanner.startScan(null, settings, scanCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Could not start BLE scan", e)
            showDeviceDialog(found.values.toList())
            return
        }
        Handler(Looper.getMainLooper()).postDelayed({
            try { scanner.stopScan(scanCallback) } catch (e: Exception) { Log.e(TAG, "stopScan", e) }
            showDeviceDialog(found.values.toList())
        }, SCAN_PERIOD_MS)
    }

    private fun showDeviceDialog(devices: List<BluetoothDevice>) {
        if (devices.isEmpty()) {
            showToast("No devices found - make sure the ESP32 is powered and advertising")
            return
        }
        val deviceNames = devices.map { "${it.name ?: "Unknown"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Bluetooth Device")
            .setItems(deviceNames) { _, which ->
                connectToDevice(devices[which])
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    showStatus("Connected, discovering services...")
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    runOnUiThread {
                        isConnected = false
                        updateConnectionStatus()
                        showStatus("Disconnected")
                    }
                    try { gatt.close() } catch (e: Exception) { Log.e(TAG, "gatt close", e) }
                    if (bluetoothGatt === gatt) bluetoothGatt = null
                    commandCharacteristic = null
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val characteristic = gatt.getService(SERVICE_UUID)?.getCharacteristic(CHARACTERISTIC_UUID)
            runOnUiThread {
                if (characteristic != null) {
                    commandCharacteristic = characteristic
                    isConnected = true
                    updateConnectionStatus()
                    showStatus("Connected to ${connectedDevice?.name}")
                    sendCommand() // Send initial stop command
                } else {
                    showStatus("Tank service not found on device")
                    disconnectDevice()
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "Characteristic write failed: $status")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice) {
        disconnectDevice()
        connectedDevice = device
        showStatus("Connecting to ${device.name}...")
        bluetoothGatt = device.connectGatt(this, false, gattCallback)
    }

    @SuppressLint("MissingPermission")
    private fun disconnectDevice() {
        try { bluetoothGatt?.disconnect() } catch (e: Exception) { Log.e(TAG, "disconnect", e) }
        try { bluetoothGatt?.close() } catch (e: Exception) { Log.e(TAG, "close", e) }
        bluetoothGatt = null
        commandCharacteristic = null
        isConnected = false
        connectedDevice = null
        updateConnectionStatus()
        showStatus("Disconnected")
    }

    private fun updateConnectionStatus() {
        runOnUiThread {
            if (isConnected) {
                statusText.text = "Connected: ${connectedDevice?.name}"
                connectionIndicator.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_green_light))
                connectButton.text = "Disconnect"
            } else {
                statusText.text = "Disconnected"
                connectionIndicator.setBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_red_light))
                connectButton.text = "Connect"
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendCommand() {
        val currentTime = System.currentTimeMillis()
        // Never throttle a full-stop command - it must go out immediately
        val isStop = leftTrackSpeed == 0 && rightTrackSpeed == 0 && turretPosition == 0
        if (!isStop && currentTime - lastCommandTime < COMMAND_THROTTLE_MS) return
        lastCommandTime = currentTime
        val gatt = bluetoothGatt
        val characteristic = commandCharacteristic
        if (!isConnected || gatt == null || characteristic == null) return
        try {
            val leftByte = ((leftTrackSpeed * 127) / 100).toByte()
            val rightByte = ((rightTrackSpeed * 127) / 100).toByte()
            val turretByte = ((turretPosition * 127) / 100).toByte()
            val command = byteArrayOf(0xAA.toByte(), leftByte, rightByte, turretByte, 0x55.toByte())
            if (Build.VERSION.SDK_INT >= 33) {
                gatt.writeCharacteristic(characteristic, command, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = command
                gatt.writeCharacteristic(characteristic)
            }
            showStatus("L=${leftTrackSpeed} R=${rightTrackSpeed} T=${turretPosition}")
        } catch (e: Exception) {
            Log.e(TAG, "Error sending command", e)
            runOnUiThread { showStatus("Error: ${e.message}"); disconnectDevice() }
        }
    }

    private fun showStatus(message: String) {
        runOnUiThread { statusText.text = message; Log.d(TAG, message) }
    }

    private fun showToast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    }

    override fun onDestroy() {
        super.onDestroy()
        heartbeatHandler.removeCallbacks(heartbeatRunnable)
        disconnectDevice()
        try { unregisterReceiver(bluetoothStateReceiver) } catch (e: IllegalArgumentException) {}
    }

    override fun onStop() { super.onStop() }
    override fun onRestart() { super.onRestart(); updateConnectionStatus() }
}
