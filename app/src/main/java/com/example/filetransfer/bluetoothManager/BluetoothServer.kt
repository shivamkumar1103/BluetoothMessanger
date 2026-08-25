package com.example.filetransfer.bluetoothManager

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import androidx.annotation.RequiresPermission
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class BluetoothServer(
    context: Context
) {

    companion object {
        val SERVICE_UUID: UUID =
            UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")

        private const val SERVICE_NAME = "FileTransfer"
        private const val TAG = "BluetoothServer"
    }

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE)
                as BluetoothManager).adapter

    private var serverSocket: BluetoothServerSocket? = null

    var onClientConnected: ((BluetoothSocket) -> Unit)? = null

    var onError: ((Exception) -> Unit)? = null

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    suspend fun start() {

        withContext(Dispatchers.IO) {

            try {
                // Try insecure first (works without explicit pairing dialog)
                serverSocket = try {
                    Log.d(TAG, "Starting insecure RFCOMM server...")
                    bluetoothAdapter?.listenUsingInsecureRfcommWithServiceRecord(
                        SERVICE_NAME,
                        SERVICE_UUID
                    )
                } catch (e: IOException) {
                    Log.d(TAG, "Insecure failed, trying secure RFCOMM server...")
                    bluetoothAdapter?.listenUsingRfcommWithServiceRecord(
                        SERVICE_NAME,
                        SERVICE_UUID
                    )
                }

                Log.d(TAG, "Server socket created, waiting for connection...")

                while (isActive) {
                    val socket = try {
                        serverSocket?.accept()
                    } catch (e: IOException) {
                        if (isActive) {
                            Log.e(TAG, "Accept failed: ${e.message}")
                            withContext(Dispatchers.Main) {
                                onError?.invoke(e)
                            }
                        }
                        break
                    }

                    if (socket != null) {
                        Log.d(TAG, "Client connected: ${socket.remoteDevice.address}")
                        withContext(Dispatchers.Main) {
                            onClientConnected?.invoke(socket)
                        }
                        // Stop listening after one successful connection for this simple app
                        break
                    }
                }

            } catch (e: IOException) {
                Log.e(TAG, "Server error: ${e.message}")
                withContext(Dispatchers.Main) {
                    onError?.invoke(e)
                }
            } finally {
                // If we exit the loop (either success or failure), we don't necessarily want to close the SERVER socket
                // if we want to accept more connections, but for this app's logic (one connection at a time),
                // we might close it or keep it open. The user said "ensure sockets are closed properly".
                // Usually this refers to the BluetoothSocket, but the server socket also needs care.
            }
        }
    }

    fun close() {

        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }

        serverSocket = null
    }
}