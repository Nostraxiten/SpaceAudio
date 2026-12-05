package com.spaceaudio.app

import android.Manifest
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.IntentFilter
import android.app.DownloadManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.spaceaudio.app.ui.MainAppScreen
import com.spaceaudio.app.ui.theme.SpaceAudioTheme
import com.spaceaudio.app.core.update.AppUpdateManager
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private var sharedUrl: String? = null
    private var appUpdateManager: AppUpdateManager? = null
    private var pendingInstallFile: File? = null
    private var receiverRegistered = false

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            if (id > 0) lifecycleScope.launch { appUpdateManager?.handleDownloadCompleted(id) }
        }
    }

    private val installPermissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val apk = pendingInstallFile
        pendingInstallFile = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.canRequestPackageInstalls() && apk != null) {
            openApkInstaller(apk)
        } else if (apk != null) {
            Toast.makeText(this, "Activa el permiso para instalar SpaceAudio desde esta fuente y vuelve a intentarlo.", Toast.LENGTH_LONG).show()
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Permissions handled
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleIntent(intent)
        checkAndRequestPermissions()

        val app = application as SpaceAudioApplication
        appUpdateManager = app.appContainer.updateManager

        setContent {
            SpaceAudioTheme {
                MainAppScreen(
                    appContainer = app.appContainer,
                    initialSharedUrl = sharedUrl,
                    onInstallUpdate = ::installUpdate
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(downloadCompleteReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(downloadCompleteReceiver, filter)
            }
            receiverRegistered = true
        }
        lifecycleScope.launch { appUpdateManager?.restorePendingDownload() }
    }

    override fun onStop() {
        (application as? SpaceAudioApplication)?.appContainer?.playerController?.persistPlaybackState(force = true)
        if (receiverRegistered) {
            unregisterReceiver(downloadCompleteReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    private fun installUpdate(apk: File) {
        if (!apk.isFile || apk.length() <= 0L) {
            Toast.makeText(this, "El APK descargado ya no está disponible. Vuelve a descargarlo.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingInstallFile = apk
            installPermissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        openApkInstaller(apk)
    }

    private fun openApkInstaller(apk: File) {
        try {
            val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            val installer = Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            installer.clipData = ClipData.newRawUri("SpaceAudio APK", apkUri)
            lifecycleScope.launch {
                appUpdateManager?.clearPendingDownload()
                startActivity(installer)
            }
        } catch (error: Exception) {
            Toast.makeText(this, "Android no pudo abrir el instalador: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                sharedUrl = text
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }
}
