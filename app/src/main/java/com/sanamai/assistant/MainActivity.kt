package com.sanamai.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var torchOn = false
    private var torchCameraId: String? = null

    private val audioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        }
        setContent { SanamScreen(
            onMic = { requestMicAndListen() },
            onSend = { command -> handleCommand(command) },
            onSpeak = { speak(it) }
        ) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("ur", "PK")
            // Android's installed TTS voice determines the actual voice/gender.
            val voices: Set<Voice> = tts?.voices ?: emptySet()
            val preferred = voices.firstOrNull {
                it.locale.language == "ur" && it.name.contains("female", true)
            }
            if (preferred != null) tts?.voice = preferred
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sanam_reply")
    }

    private fun requestMicAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) startListening()
        else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListening() {
        val r = recognizer ?: run {
            speak("آپ کے فون میں Speech Recognition دستیاب نہیں ہے۔")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Sanam سے بات کریں")
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) handleCommand(spoken)
            }
            override fun onError(error: Int) { speak("معاف کیجیے، دوبارہ بولیں۔") }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(intent)
    }

    private fun handleCommand(raw: String): String {
        val q = raw.lowercase(Locale.ROOT)
        val reply = when {
            q.contains("youtube") || q.contains("یوٹیوب") -> {
                launchPackage("com.google.android.youtube")
                "YouTube کھول رہی ہوں۔"
            }
            q.contains("whatsapp") || q.contains("واٹس ایپ") -> {
                if (!launchPackage("com.whatsapp")) launchPackage("com.whatsapp.w4b")
                "WhatsApp کھولنے کی کوشش کر رہی ہوں۔"
            }
            q.contains("camera") || q.contains("کیمرہ") -> {
                startActivity(Intent("android.media.action.IMAGE_CAPTURE"))
                "Camera کھول رہی ہوں۔"
            }
            q.contains("setting") || q.contains("سیٹنگ") -> {
                startActivity(Intent(Settings.ACTION_SETTINGS))
                "Settings کھول رہی ہوں۔"
            }
            q.contains("wi-fi") || q.contains("wifi") -> {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                "Wi-Fi Settings کھول رہی ہوں۔"
            }
            q.contains("bluetooth") -> {
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "Bluetooth Settings کھول رہی ہوں۔"
            }
            q.contains("flashlight on") || q.contains("torch on") ||
                q.contains("ٹارچ آن") || q.contains("فلیش لائٹ آن") -> {
                setFlashlight(true); "Flashlight آن کرنے کی کوشش کر رہی ہوں۔"
            }
            q.contains("flashlight off") || q.contains("torch off") ||
                q.contains("ٹارچ آف") || q.contains("فلیش لائٹ آف") -> {
                setFlashlight(false); "Flashlight آف کر رہی ہوں۔"
            }
            q.contains("time") || q.contains("وقت") -> {
                "اس وقت " + java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(java.util.Date()) + " ہیں۔"
            }
            q.contains("hello") || q.contains("hi") || q.contains("سلام") -> "وعلیکم السلام! میں Sanam ہوں۔ آپ کی کیا مدد کروں؟"
            else -> "میں نے آپ کی بات سنی: $raw۔ Gemini AI جواب کے لیے محفوظ Backend ابھی جوڑنا باقی ہے۔"
        }
        speak(reply)
        return reply
    }

    private fun launchPackage(packageName: String): Boolean {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        startActivity(launch)
        return true
    }

    private fun setFlashlight(enabled: Boolean) {
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            if (torchCameraId == null) {
                torchCameraId = manager.cameraIdList.firstOrNull { id ->
                    manager.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }
            torchCameraId?.let { manager.setTorchMode(it, enabled); torchOn = enabled }
        } catch (_: Exception) {
            speak("اس فون پر Flashlight کنٹرول دستیاب نہیں ہے۔")
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun SanamScreen(
    onMic: () -> Unit,
    onSend: (String) -> String,
    onSpeak: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf("Sanam: السلام علیکم! میں آپ کی مدد کے لیے تیار ہوں۔")) }
    var status by remember { mutableStateOf("Ready to talk") }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF62A8FF),
        background = Color(0xFF07152F),
        surface = Color(0xFF10264A)
    )) {
        Column(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF07152F), Color(0xFF102D5C)))
            ).padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sanam AI", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Your personal voice assistant", color = Color(0xFFB9D5FF))
                }
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().weight(1f).background(Color(0xFF10264A), RoundedCornerShape(24.dp)).padding(14.dp)
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(messages) { msg ->
                        Surface(color = Color(0xFF1B3B6D), shape = RoundedCornerShape(16.dp)) {
                            Text(msg, color = Color.White, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(status, color = Color(0xFFB9D5FF), modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { status = "Listening…"; onMic(); status = "Ready to talk" },
                modifier = Modifier.fillMaxWidth().height(62.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Speak")
                Spacer(Modifier.width(8.dp))
                Text("Tap to Speak", fontSize = 18.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message Sanam…", color = Color.LightGray) },
                    singleLine = true
                )
                IconButton(onClick = {
                    if (input.isNotBlank()) {
                        val question = input
                        messages = messages + "You: $question"
                        val answer = onSend(question)
                        messages = messages + "Sanam: $answer"
                        input = ""
                    }
                }) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.White) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Starter build: voice commands work locally. Gemini AI needs a secure backend.",
                color = Color(0xFF9CB6D9), fontSize = 11.sp
            )
        }
    }
}
