package com.krisper.radio

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.krisper.radio.ui.RadioModel
import com.krisper.radio.ui.RadioScreen
import com.krisper.radio.ui.RadioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: RadioModel by viewModels()
    private val updater get() = (application as RadioApp).updater

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { RadioTheme { RadioScreen(model) } }
    }

    override fun onStart() {
        super.onStart()
        updater.foreground = true
        lifecycleScope.launch(Dispatchers.IO) { updater.check() }
    }

    override fun onResume() {
        super.onResume()
        // An update waits for permission, which only a visible app can ask for.
        updater.confirm?.let {
            updater.confirm = null
            try {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
                // the session has expired, the next check starts over
            }
        }
    }

    override fun onStop() {
        super.onStop()
        updater.foreground = false
        updater.installIfIdle()
    }
}
