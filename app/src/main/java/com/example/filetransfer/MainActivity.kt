package com.example.filetransfer

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.filetransfer.bluetoothManager.BluetoothClient
import com.example.filetransfer.bluetoothManager.BluetoothServer
import com.example.filetransfer.bluetoothManager.DeviceScanner
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requiredPermissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.RECORD_AUDIO
    )

    private val viewModel: MainViewModel by viewModels()

    private lateinit var deviceScanner: DeviceScanner
    private lateinit var bluetoothServer: BluetoothServer
    private lateinit var sttManager: SpeechToTextManager
    private lateinit var ttsManager: TextToSpeechManager
    private val bluetoothClient = BluetoothClient()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val allGranted = requiredPermissions.all { permissions[it] == true }
            if (allGranted) {
                checkBluetooth()
            } else {
                Toast.makeText(this, "Permissions required for Bluetooth and Voice features", Toast.LENGTH_LONG).show()
            }
        }

    private val enableBluetoothLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            checkBluetooth()
        }

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_OFF -> {
                        viewModel.onDisconnected()
                        viewModel.showError("Bluetooth turned off")
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        registerReceiver(bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))

        deviceScanner = DeviceScanner(this)
        bluetoothServer = BluetoothServer(this)
        sttManager = SpeechToTextManager(this)
        ttsManager = TextToSpeechManager(this)

        setupCallbacks()

        setContent {
            MaterialTheme {
                MainScreen(viewModel)
            }
        }

        requestPermissions()
    }

    private fun setupCallbacks() {
        // Bluetooth Discovery
        deviceScanner.onDeviceFound = { viewModel.addDevice(it) }
        deviceScanner.onDiscoveryStarted = { viewModel.updateScanning(true) }
        deviceScanner.onDiscoveryFinished = { viewModel.updateScanning(false) }

        // Bluetooth Connection
        bluetoothClient.onConnected = { viewModel.onConnected(it) }
        bluetoothClient.onError = { viewModel.showError("Connection Error: ${it.message}") }
        bluetoothServer.onClientConnected = { viewModel.onConnected(it) }
        bluetoothServer.onError = { viewModel.showError("Server Error: ${it.message}") }

        // Messages
        viewModel.onMessageReceived = { text ->
            ttsManager.speak(text)
        }

        // STT
        sttManager.onResult = { text ->
            viewModel.sendMessage(text)
        }
        sttManager.onPartialResult = { /* UI feedback if needed */ }
        sttManager.onError = { viewModel.showError(it) }
        sttManager.onStateChanged = { viewModel.isRecording = it }

        // TTS
        ttsManager.onSpeakingStateChanged = { viewModel.isSpeaking = it }
    }

    private fun requestPermissions() {
        permissionLauncher.launch(requiredPermissions)
    }

    private fun checkBluetooth() {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter

        if (adapter == null) {
            viewModel.showError("Bluetooth not supported")
            return
        }

        if (!adapter.isEnabled) {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            return
        }

        startBluetoothServer()
        makeDiscoverable()
        startDeviceDiscovery()
    }

    private fun makeDiscoverable() {
        val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        }
        startActivity(discoverableIntent)
    }

    private fun startBluetoothServer() {
        lifecycleScope.launch {
            bluetoothServer.start()
        }
    }

    private fun startDeviceDiscovery() {
        if (viewModel.isScanning) return
        viewModel.clearDevices()
        viewModel.devices.addAll(deviceScanner.getPairedDevices())
        deviceScanner.registerReceiver()
        deviceScanner.startDiscovery()
    }

    private fun connectToDevice(device: BluetoothDevice) {
        deviceScanner.stopDiscovery()
        viewModel.updateConnectionStatus("Connecting to ${device.name ?: device.address}...")
        lifecycleScope.launch {
            bluetoothClient.connect(device)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainScreen(viewModel: MainViewModel) {
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        // Handle error messages from ViewModel
        LaunchedEffect(viewModel.errorMessage) {
            viewModel.errorMessage?.let {
                scope.launch {
                    snackbarHostState.showSnackbar(it)
                    viewModel.clearError()
                }
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Professional File Transfer") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { paddingValues ->
            // Update Managers when language changes
            LaunchedEffect(viewModel.selectedLanguage) {
                sttManager.setLanguage(viewModel.selectedLanguage.tag)
                ttsManager.setLanguage(viewModel.selectedLanguage.locale)
            }

            Box(modifier = Modifier.padding(paddingValues)) {
                if (viewModel.connectedSocket != null) {
                    ChatInterface(viewModel)
                } else {
                    DeviceListInterface(viewModel) { device ->
                        connectToDevice(device)
                    }
                }
            }
        }
    }

    @Composable
    fun DeviceListInterface(viewModel: MainViewModel, onConnect: (BluetoothDevice) -> Unit) {
        var showLanguageMenu by remember { mutableStateOf(false) }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Status: ${viewModel.connectionStatus}", style = MaterialTheme.typography.bodyMedium)
                
                // Language Selector for home screen
                Box {
                    AssistChip(
                        onClick = { showLanguageMenu = true },
                        label = { Text(viewModel.selectedLanguage.name) },
                        leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false }
                    ) {
                        viewModel.supportedLanguages.forEach { language ->
                            DropdownMenuItem(
                                text = { Text(language.name) },
                                onClick = {
                                    viewModel.selectLanguage(language)
                                    showLanguageMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { startDeviceDiscovery() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !viewModel.isScanning
            ) {
                Text(if (viewModel.isScanning) "Scanning..." else "Scan for Devices")
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text("Available Devices", style = MaterialTheme.typography.titleMedium)

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(viewModel.devices) { device ->
                    DeviceItemCard(device) { onConnect(device) }
                }
            }
        }
    }

    @Composable
    fun DeviceItemCard(device: BluetoothDevice, onConnect: () -> Unit) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = device.name ?: "Unknown Device", fontWeight = FontWeight.Bold)
                    Text(text = device.address, style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = onConnect) {
                    Text("Connect")
                }
            }
        }
    }

    @Composable
    fun ChatInterface(viewModel: MainViewModel) {
        var textToSendMessage by remember { mutableStateOf("") }
        var showLanguageMenu by remember { mutableStateOf(false) }
        val listState = rememberLazyListState()

        // Auto-scroll to bottom on new message
        LaunchedEffect(viewModel.messages.size) {
            if (viewModel.messages.isNotEmpty()) {
                listState.animateScrollToItem(viewModel.messages.size - 1)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Status Header
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color.Blue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(viewModel.connectionStatus, style = MaterialTheme.typography.labelMedium)
                    
                    Spacer(modifier = Modifier.weight(1f))
                    
                    // Language Selector
                    Box {
                        TextButton(onClick = { showLanguageMenu = true }) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(viewModel.selectedLanguage.name, style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            viewModel.supportedLanguages.forEach { language ->
                                DropdownMenuItem(
                                    text = { Text(language.name) },
                                    onClick = {
                                        viewModel.selectLanguage(language)
                                        showLanguageMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Offline Setup Guide") },
                                onClick = {
                                    showLanguageMenu = false
                                    viewModel.showError("Go to: Google App -> Settings -> Voice -> Offline speech recognition to download packs.")
                                }
                            )
                        }
                    }

                    if (viewModel.isRecording) {
                        Text("Recording...", color = Color.Red, style = MaterialTheme.typography.labelSmall)
                    }
                    if (viewModel.isSpeaking) {
                        Text("Speaking...", color = Color.Green, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Message List
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(viewModel.messages) { message ->
                    MessageBubble(message)
                }
            }

            // Input Area
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = textToSendMessage,
                        onValueChange = { textToSendMessage = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Type a message...") },
                        maxLines = 3
                    )
                    IconButton(onClick = {
                        if (viewModel.isRecording) sttManager.stopListening()
                        else sttManager.startListening()
                    }) {
                        Icon(
                            imageVector = if (viewModel.isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Voice Input",
                            tint = if (viewModel.isRecording) Color.Red else MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = {
                        viewModel.sendMessage(textToSendMessage)
                        textToSendMessage = ""
                    }) {
                        Icon(Icons.Default.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    @Composable
    fun MessageBubble(message: ChatMessage) {
        val alignment = if (message.isFromMe) Alignment.End else Alignment.Start
        val bgColor = if (message.isFromMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
        val contentColor = if (message.isFromMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .padding(8.dp)
            ) {
                Text(text = message.text, color = contentColor, fontSize = 16.sp)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(bluetoothStateReceiver)
        deviceScanner.stopDiscovery()
        deviceScanner.unregisterReceiver()
        bluetoothClient.close()
        bluetoothServer.close()
        sttManager.destroy()
        ttsManager.shutdown()
        super.onDestroy()
    }
}
