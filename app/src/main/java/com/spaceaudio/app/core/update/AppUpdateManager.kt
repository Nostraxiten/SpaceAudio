package com.spaceaudio.app.core.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.spaceaudio.app.BuildConfig
import com.spaceaudio.app.data.settings.AppSettingsRepository
import com.spaceaudio.app.data.settings.UpdateCheckFrequency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateRelease(
    val versionCode: Int,
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkUrl: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: UpdateRelease) : UpdateUiState
    data class Downloading(val release: UpdateRelease) : UpdateUiState
    data class InstallReady(val release: UpdateRelease, val apkFile: File) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

class AppUpdateManager(context: Context, private val settings: AppSettingsRepository) {
    private val appContext = context.applicationContext
    private val downloadManager = appContext.getSystemService(DownloadManager::class.java)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val mutableState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = mutableState.asStateFlow()

    fun dismissNotice() {
        mutableState.value = UpdateUiState.Idle
    }

    suspend fun clearPendingDownload() {
        settings.setPendingDownloadId(null)
    }

    suspend fun maybeCheckOnOpen() {
        try {
            val preferences = settings.currentUpdateSettings()
            if (!preferences.autoCheck) return
            val shouldCheck = preferences.frequency == UpdateCheckFrequency.EVERY_OPEN ||
                System.currentTimeMillis() - preferences.lastCheckEpochMs >= CHECK_INTERVAL_MS
            if (shouldCheck) checkForUpdates(manual = false)
        } catch (error: Exception) {
            Log.i(TAG, "Automatic update check skipped", error)
        }
    }

    suspend fun checkForUpdates(manual: Boolean = true) = withContext(Dispatchers.IO) {
        mutableState.value = UpdateUiState.Checking
        try {
            val request = Request.Builder()
                .url(RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "SpaceAudio-Android/${BuildConfig.VERSION_NAME}")
                .build()
            val latest = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("GitHub respondió HTTP ${response.code}")
                parseRelease(response.body?.string().orEmpty()) ?: error("La release no contiene una etiqueta de versión válida ni un APK")
            }
            settings.markUpdateCheck()
            mutableState.value = if (latest.versionCode > BuildConfig.VERSION_CODE) {
                UpdateUiState.Available(latest)
            } else if (manual) UpdateUiState.UpToDate else UpdateUiState.Idle
        } catch (error: Exception) {
            Log.i(TAG, "GitHub update check failed", error)
            mutableState.value = if (manual) UpdateUiState.Failed("No se pudo consultar GitHub. Comprueba tu conexión e inténtalo de nuevo.") else UpdateUiState.Idle
        }
    }

    suspend fun startDownload(release: UpdateRelease) {
        try {
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("Actualización de SpaceAudio")
                .setDescription("Descargando ${release.tagName}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, APK_FILE_NAME)
            val id = downloadManager.enqueue(request)
            settings.setPendingRelease(JSONObject().put("versionCode", release.versionCode).put("tagName", release.tagName).put("title", release.title).put("changelog", release.changelog).put("apkUrl", release.apkUrl).toString())
            settings.setPendingDownloadId(id)
            mutableState.value = UpdateUiState.Downloading(release)
        } catch (error: Exception) {
            Log.e(TAG, "Could not enqueue APK download", error)
            mutableState.value = UpdateUiState.Failed("No se pudo iniciar la descarga del APK.")
        }
    }

    suspend fun handleDownloadCompleted(downloadId: Long) {
        if (settings.pendingDownloadId() != downloadId) return
        val query = DownloadManager.Query().setFilterById(downloadId)
        downloadManager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                mutableState.value = UpdateUiState.Failed("No se encontró la descarga de la actualización.")
                return
            }
            when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                    val path = Uri.parse(localUri).path
                    val file = path?.let(::File)
                    val release = (mutableState.value as? UpdateUiState.Downloading)?.release ?: restoreRelease()
                    if (file != null && file.isFile && file.length() > 0L && release != null) {
                        mutableState.value = UpdateUiState.InstallReady(release, file)
                    } else mutableState.value = UpdateUiState.Failed("El APK descargado está vacío o no se pudo abrir.")
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    Log.w(TAG, "APK download failed with DownloadManager reason $reason")
                    settings.setPendingDownloadId(null)
                    mutableState.value = UpdateUiState.Failed("La descarga falló. Revisa la conexión y vuelve a intentarlo.")
                }
            }
        }
    }

    suspend fun restorePendingDownload() {
        val id = settings.pendingDownloadId() ?: return
        val release = restoreRelease() ?: run {
            settings.setPendingDownloadId(null)
            return
        }
        val query = DownloadManager.Query().setFilterById(id)
        downloadManager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                settings.setPendingDownloadId(null)
                return
            }
            when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val uri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                    val file = Uri.parse(uri).path?.let(::File)
                    if (file != null && file.isFile && file.length() > 0L) {
                        mutableState.value = UpdateUiState.InstallReady(release, file)
                    }
                }
                DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> mutableState.value = UpdateUiState.Downloading(release)
                DownloadManager.STATUS_FAILED -> {
                    settings.setPendingDownloadId(null)
                    mutableState.value = UpdateUiState.Failed("La descarga de la actualización falló. Puedes volver a intentarlo.")
                }
            }
        }
    }

    private suspend fun restoreRelease(): UpdateRelease? = runCatching {
        val json = settings.pendingReleaseJson() ?: return null
        val saved = JSONObject(json)
        UpdateRelease(saved.getInt("versionCode"), saved.getString("tagName"), saved.getString("title"), saved.optString("changelog"), saved.getString("apkUrl"))
    }.getOrNull()

    companion object {
        const val RELEASE_URL = "https://api.github.com/repos/Nostraxiten/SpaceAudio/releases/latest"
        const val APK_FILE_NAME = "SpaceAudio-update.apk"
        private const val TAG = "AppUpdateManager"
        private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private val VERSION_TAG = Regex("^[vV]?(\\d+)$")

        fun parseVersionCode(tagName: String): Int? = VERSION_TAG.matchEntire(tagName.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
        fun isNewerVersion(tagName: String, installedVersionCode: Int): Boolean =
            parseVersionCode(tagName)?.let { it > installedVersionCode } ?: false

        fun parseRelease(json: String): UpdateRelease? = runCatching {
            val root = JSONObject(json)
            if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
            val tag = root.optString("tag_name").trim()
            val code = parseVersionCode(tag) ?: return null
            val assets = root.optJSONArray("assets") ?: return null
            val apkUrl = (0 until assets.length()).asSequence()
                .mapNotNull { assets.optJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                ?.optString("browser_download_url")
                ?.takeIf { runCatching { Uri.parse(it).host == "github.com" && Uri.parse(it).scheme == "https" }.getOrDefault(false) }
                ?: return null
            UpdateRelease(code, tag, root.optString("name").ifBlank { tag }, root.optString("body"), apkUrl)
        }.getOrNull()
    }
}
