package com.example.filetransfer.bluetoothManager

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context

class BluetoothController(
    context: Context
) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter? =
        bluetoothManager.adapter

    fun isSupported(): Boolean {
        return bluetoothAdapter != null
    }

    fun isEnabled(): Boolean {
        return bluetoothAdapter?.isEnabled == true
    }
}