package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.sharing.CircuitShareCodec
import com.example.ui.VoltLabApp

class MainActivity : ComponentActivity() {
  private val incomingShareUri = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      handleIncomingIntent(intent)
    }
    enableEdgeToEdge()
    setContent {
      VoltLabApp(
        incomingShareUri = incomingShareUri.value,
        onConsumeIncomingShareUri = {
          incomingShareUri.value = null
          intent?.data = null
          setIntent(intent?.apply { data = null })
        },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    val raw = intent?.dataString ?: return
    if (CircuitShareCodec.isVoltLabShareUri(raw)) {
      incomingShareUri.value = raw
    }
  }
}
