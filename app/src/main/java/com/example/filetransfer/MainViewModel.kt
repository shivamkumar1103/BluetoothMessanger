package com.example.filetransfer

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

data class Language(
    val name: String,
    val tag: String,
    val locale: Locale
)

data class ChatMessage(
    val text: String,
    val isFromMe: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

class MainViewModel : ViewModel() {

    var connectionStatus by mutableStateOf("Not Connected")
        private set

    var isScanning by mutableStateOf(false)
        private set

    var isRecording by mutableStateOf(false)
    
    var isSpeaking by mutableStateOf(false)

    val devices = mutableStateListOf<BluetoothDevice>()

    val messages = mutableStateListOf<ChatMessage>()

    val supportedLanguages = listOf(
        Language("English", "en-US", Locale.US),
        Language("Hindi", "hi-IN", Locale("hi", "IN")),
        Language("Marathi", "mr-IN", Locale("mr", "IN")),
        Language("Urdu", "ur-IN", Locale("ur", "IN")),
        Language("Tamil", "ta-IN", Locale("ta", "IN")),
        Language("Telugu", "te-IN", Locale("te", "IN")),
        Language("Bengali", "bn-IN", Locale("bn", "IN")),
        Language("Kannada", "kn-IN", Locale("kn", "IN")),
        Language("Gujarati", "gu-IN", Locale("gu", "IN")),
        Language("Malayalam", "ml-IN", Locale("ml", "IN")),
        Language("Punjabi", "pa-IN", Locale("pa", "IN"))
    )

    var selectedLanguage by mutableStateOf(supportedLanguages[0])
        private set

    var connectedSocket by mutableStateOf<BluetoothSocket?>(null)
        private set

    var errorMessage by mutableStateOf<String?>(null)

    var onMessageReceived: ((String) -> Unit)? = null

    private var messageListenerJob: Job? = null

    fun updateConnectionStatus(status: String) {
        connectionStatus = status
    }

    fun updateScanning(scanning: Boolean) {
        isScanning = scanning
    }

    fun addDevice(device: BluetoothDevice) {
        if (devices.none { it.address == device.address }) {
            devices.add(device)
        }
    }

    fun clearDevices() {
        devices.clear()
    }

    fun onConnected(socket: BluetoothSocket) {
        connectedSocket = socket
        try {
            connectionStatus = "Connected to ${socket.remoteDevice.name ?: socket.remoteDevice.address}"
        } catch (e: SecurityException) {
            connectionStatus = "Connected to ${socket.remoteDevice.address}"
        }
        startListeningForMessages(socket)
    }

    fun onDisconnected() {
        try {
            connectedSocket?.close()
        } catch (_: IOException) {}
        connectedSocket = null
        connectionStatus = "Disconnected"
        messageListenerJob?.cancel()
    }

    fun addMessage(text: String, isFromMe: Boolean) {
        messages.add(ChatMessage(text, isFromMe))
    }

    fun showError(message: String) {
        errorMessage = message
    }

    fun clearError() {
        errorMessage = null
    }

    fun selectLanguage(language: Language) {
        selectedLanguage = language
    }

    private fun startListeningForMessages(socket: BluetoothSocket) {
        messageListenerJob?.cancel()
        messageListenerJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val inputStream = socket.inputStream
                val buffer = ByteArray(1024)
                while (true) {
                    val numBytes = inputStream.read(buffer)
                    if (numBytes == -1) {
                        throw IOException("Connection closed by remote device")
                    }
                    if (numBytes > 0) {
                        val text = String(buffer, 0, numBytes)
                        withContext(Dispatchers.Main) {
                            addMessage(text, false)
                            onMessageReceived?.invoke(text)
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showError("Connection lost: ${e.message}")
                    onDisconnected()
                }
            }
        }
    }

    fun sendMessage(text: String) {
        val socket = connectedSocket ?: return
        if (text.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                socket.outputStream.write(text.toByteArray())
                withContext(Dispatchers.Main) {
                    addMessage(text, true)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showError("Failed to send: ${e.message}")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        onDisconnected()
    }
}
