package com.matij.rctank

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Activity to display and select available Bluetooth devices
 */
class DeviceListActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "DeviceListActivity"
        private const val REQUEST_BLUETOOTH_PERMISSIONS = 100
    }

    private lateinit var deviceList: RecyclerView
    private lateinit var scanButton: androidx.appcompat.widget.AppCompatButton
    private lateinit var emptyState: View
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var isScanning = false
    private val discoveredDevices = mutableListOf<BluetoothDevice>()
    private val deviceAdapter = DeviceAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_device_list)

        deviceList = findViewById(R.id.deviceList)
        scanButton = findViewById(R.id.scanButton)
        emptyState = findViewById(R.id.emptyState)

        // Setup RecyclerView
        deviceList.layoutManager = LinearLayoutManager(this)
        deviceList.adapter = deviceAdapter

        // Initialize Bluetooth
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showToast("Bluetooth not supported")
            finish()
            return
        }

        // Setup scan button
        scanButton.setOnClickListener {
            if (isScanning) {
                stopScanning()
            } else {
                startScanning()
            }
        }

        // Setup device click listener
        deviceAdapter.setOnDeviceClickListener { device ->
            val resultIntent = Intent()
            resultIntent.putExtra("device", device)
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        // Check permissions and start scanning
        if (checkPermissions()) {
            startScanning()
        }
    }

    override fun onStart() {
        super.onStart()
        // Register for Bluetooth device discovery
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
        }
        registerReceiver(discoveryReceiver, filter)
    }

    override fun onStop() {
        super.onStop()
        stopScanning()
        try {
            unregisterReceiver(discoveryReceiver)
        } catch (e: IllegalArgumentException) {
            // Receiver not registered
        }
    }

    private fun checkPermissions(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED -> true
                else -> {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(
                            Manifest.permission.BLUETOOTH_SCAN,
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ),
                        REQUEST_BLUETOOTH_PERMISSIONS
                    )
                    false
                }
            }
        } else {
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED -> true
                else -> {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                        REQUEST_BLUETOOTH_PERMISSIONS
                    )
                    false
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BLUETOOTH_PERMISSIONS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startScanning()
            } else {
                showToast("Permissions required for scanning")
            }
        }
    }

    private fun startScanning() {
        if (!checkPermissions()) return

        discoveredDevices.clear()
        deviceAdapter.updateDevices(discoveredDevices)
        updateEmptyState()

        isScanning = true
        scanButton.text = "Stop Scanning"

        // Add already bonded devices
        val bondedDevices = bluetoothAdapter.bondedDevices
        discoveredDevices.addAll(bondedDevices)
        deviceAdapter.updateDevices(discoveredDevices)

        // Start discovery
        bluetoothAdapter.startDiscovery()
        showToast("Scanning for devices...")
    }

    private fun stopScanning() {
        isScanning = false
        scanButton.text = "Scan for Devices"
        bluetoothAdapter.cancelDiscovery()
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    device?.let { deviceFound(it) }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    Log.d(TAG, "Discovery started")
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    Log.d(TAG, "Discovery finished")
                    isScanning = false
                    scanButton.text = "Scan for Devices"
                }
            }
        }
    }

    private fun deviceFound(device: BluetoothDevice) {
        if (!discoveredDevices.contains(device)) {
            discoveredDevices.add(device)
            deviceAdapter.updateDevices(discoveredDevices)
            updateEmptyState()
        }
    }

    private fun updateEmptyState() {
        emptyState.visibility = if (discoveredDevices.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    /**
     * Adapter for displaying Bluetooth devices
     */
    inner class DeviceAdapter : RecyclerView.Adapter<DeviceAdapter.DeviceViewHolder>() {

        private var devices = listOf<BluetoothDevice>()
        private var onDeviceClickListener: ((BluetoothDevice) -> Unit)? = null

        inner class DeviceViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val deviceName: TextView = view.findViewById(android.R.id.text1)
            val deviceAddress: TextView = view.findViewById(android.R.id.text2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeviceViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(android.R.layout.simple_list_item_2, parent, false)
            return DeviceViewHolder(view)
        }

        override fun onBindViewHolder(holder: DeviceViewHolder, position: Int) {
            val device = devices[position]
            holder.deviceName.text = device.name ?: "Unknown Device"
            holder.deviceAddress.text = device.address
            holder.itemView.setOnClickListener { onDeviceClickListener?.invoke(device) }
        }

        override fun getItemCount() = devices.size

        fun updateDevices(newDevices: List<BluetoothDevice>) {
            devices = newDevices
            notifyDataSetChanged()
        }

        fun setOnDeviceClickListener(listener: (BluetoothDevice) -> Unit) {
            onDeviceClickListener = listener
        }
    }
}
