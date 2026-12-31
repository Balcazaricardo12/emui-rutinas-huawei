package com.emui.rutinas

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.setGeolocationEnabled(true)
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }
        }

        webView.addJavascriptInterface(HuaweiEmuiBridge(this), "HuaweiEmuiBridge")
        webView.loadUrl("file:///android_asset/index.html")

        requestBasePermissions()
    }

    private fun requestBasePermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1001)
        }
    }

    override fun onBackPressed() {
        if (this::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    class HuaweiEmuiBridge(private val activity: AppCompatActivity) {

        @JavascriptInterface
        fun setBrightness(percent: Int): Boolean {
            return try {
                if (Settings.System.canWrite(activity)) {
                    val value = ((percent.coerceIn(5, 100) / 100.0) * 255).toInt()
                    Settings.System.putInt(
                        activity.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    )
                    Settings.System.putInt(
                        activity.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS,
                        value
                    )
                    true
                } else {
                    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    }
                    activity.startActivity(intent)
                    false
                }
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun setMediaVolume(percent: Int): Boolean {
            return try {
                val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val target = ((percent.coerceIn(0, 100) / 100.0) * max).toInt()
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun setSoundMode(mode: String): Boolean {
            return try {
                val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val nm = activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) {
                    activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    return false
                }
                audio.ringerMode = when (mode) {
                    "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                    "mute" -> AudioManager.RINGER_MODE_SILENT
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun getPairedBluetoothDevicesJson(): String {
            val arr = JSONArray()
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    return "[]"
                }
                val bm = activity.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
                val bonded = bm.adapter?.bondedDevices ?: emptySet()
                for (dev in bonded) {
                    val obj = JSONObject()
                    obj.put("name", dev.name ?: "Dispositivo Bluetooth")
                    obj.put("mac", dev.address ?: "")
                    arr.put(obj)
                }
            } catch (_: SecurityException) {
                return "[]"
            } catch (_: Exception) {
                return "[]"
            }
            return arr.toString()
        }

        @JavascriptInterface
        fun openBatteryOptimizationSettings() {
            try {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                activity.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }
}
