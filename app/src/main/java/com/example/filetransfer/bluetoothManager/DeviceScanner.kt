package com.example.filetransfer.bluetoothManager

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.annotation.RequiresPermission

class DeviceScanner(
    private val context: Context
) {

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
            .adapter

    private val receiver = object : BroadcastReceiver() {

        override fun onReceive(
            context: Context,
            intent: Intent
        ) {

            when (intent.action) {

                BluetoothDevice.ACTION_FOUND -> {

                    val device =
                        intent.getParcelableExtra<BluetoothDevice>(
                            BluetoothDevice.EXTRA_DEVICE
                        )

                    println(
                        "DEVICE FOUND: ${device?.name} - ${device?.address}"
                    )

                    device?.let {
                        onDeviceFound?.invoke(it)
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {

                    println("DISCOVERY STARTED")
                    onDiscoveryStarted?.invoke()
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {

                    println("DISCOVERY FINISHED")

                    onDiscoveryFinished?.invoke()
                }
            }
        }
    }

    var onDiscoveryStarted: (() -> Unit)? = null

    var onDeviceFound: ((BluetoothDevice) -> Unit)? = null

    var onDiscoveryFinished: (() -> Unit)? = null

    fun registerReceiver() {

        val filter = IntentFilter().apply {

            addAction(BluetoothDevice.ACTION_FOUND)

            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)

            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }

        context.registerReceiver(
            receiver,
            filter,
            Context.RECEIVER_EXPORTED
        )

        println("Bluetooth receiver registered")
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    fun startDiscovery() {

        if (bluetoothAdapter == null) {
            println("Bluetooth adapter is null")
            return
        }

        if (bluetoothAdapter.isDiscovering) {
            bluetoothAdapter.cancelDiscovery()
        }

        val started = bluetoothAdapter.startDiscovery()

        println("Discovery start result: $started")
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    fun stopDiscovery() {

        bluetoothAdapter?.let {

            if (it.isDiscovering) {
                it.cancelDiscovery()
                println("Discovery stopped")
            }
        }
    }

    fun unregisterReceiver() {

        try {

            context.unregisterReceiver(receiver)

            println("Bluetooth receiver unregistered")

        } catch (_: IllegalArgumentException) {

            // Receiver was not registered
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    fun getPairedDevices(): Set<BluetoothDevice> {
        return bluetoothAdapter?.bondedDevices ?: emptySet()
    }
}