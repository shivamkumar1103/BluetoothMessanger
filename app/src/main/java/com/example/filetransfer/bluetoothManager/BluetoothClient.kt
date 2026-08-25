package com.example.filetransfer.bluetoothManager

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import androidx.annotation.RequiresPermission
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BluetoothClient {

    companion object {
        private const val TAG = "BluetoothClient"
    }

    private var socket: BluetoothSocket? = null

    var onConnected: ((BluetoothSocket) -> Unit)? = null

    var onError: ((Exception) -> Unit)? = null

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    suspend fun connect(
        device: BluetoothDevice
    ) {

        withContext(Dispatchers.IO) {

            try {

                // Attempt 1: Insecure RFCOMM (matches insecure server)
                var newSocket: BluetoothSocket? = null
                try {
                    Log.d(TAG, "Trying insecure RFCOMM to ${device.address}...")
                    newSocket = device.createInsecureRfcommSocketToServiceRecord(
                        BluetoothServer.SERVICE_UUID
                    )
                    socket = newSocket
                    newSocket.connect()
                    Log.d(TAG, "Insecure RFCOMM connected!")
                } catch (e: IOException) {
                    Log.e(TAG, "Insecure RFCOMM failed: ${e.message}")
                    try { newSocket?.close() } catch (_: IOException) {}

                    // Attempt 2: Secure RFCOMM
                    try {
                        Log.d(TAG, "Trying secure RFCOMM to ${device.address}...")
                        newSocket = device.createRfcommSocketToServiceRecord(
                            BluetoothServer.SERVICE_UUID
                        )
                        socket = newSocket
                        newSocket.connect()
                        Log.d(TAG, "Secure RFCOMM connected!")
                    } catch (e2: IOException) {
                        Log.e(TAG, "Secure RFCOMM failed: ${e2.message}")
                        try { newSocket?.close() } catch (_: IOException) {}

                        // Attempt 3: Reflection fallback on port 1
                        Log.d(TAG, "Trying reflection fallback to ${device.address}...")
                        val method = device.javaClass.getMethod(
                            "createRfcommSocket",
                            Int::class.javaPrimitiveType
                        )
                        newSocket = method.invoke(device, 1) as BluetoothSocket
                        socket = newSocket
                        newSocket.connect()
                        Log.d(TAG, "Reflection fallback connected!")
                    }
                }

                if (newSocket != null && newSocket.isConnected) {
                    withContext(Dispatchers.Main) {
                        onConnected?.invoke(newSocket)
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "All connection attempts failed: ${e.message}")
                socket?.close()
                socket = null

                withContext(Dispatchers.Main) {
                    onError?.invoke(e)
                }
            }
        }
    }

    fun close() {

        try {
            socket?.close()
        } catch (_: IOException) {
        }

        socket = null
    }
}