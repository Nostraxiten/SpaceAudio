package com.spaceaudio.app.core

import android.content.Context
import android.util.Log
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Centralised Python/Chaquopy bootstrap.
 *
 * Problem solved here:
 *   Python.start(AndroidPlatform) MUST be called from the Main thread.
 *   All providers were calling it from Dispatchers.IO, which is what
 *   caused the first 2 downloads to fail whenever the warmup hadn't
 *   finished yet — the IO-thread call raced with or violated the
 *   Main-thread requirement and was silently dropped/crashed.
 *
 * Usage: replace every `if (!Python.isStarted()) Python.start(...)` call
 * with a single `PythonRuntime.ensureStarted(context)` call.
 */
object PythonRuntime {

    private const val TAG = "PythonRuntime"

    /**
     * Ensures Python is started, switching to the Main thread only if needed.
     * Safe to call from any coroutine dispatcher.
     */
    suspend fun ensureStarted(context: Context) {
        if (Python.isStarted()) return          // already running — fast path, no thread switch
        withContext(Dispatchers.Main) {         // Chaquopy requires Main thread for start()
            if (!Python.isStarted()) {          // double-check inside Main to avoid double init
                Python.start(AndroidPlatform(context.applicationContext))
                Log.d(TAG, "Python runtime started on Main thread")
            }
        }
    }

    /**
     * Pre-warms the Python runtime AND loads yt-dlp extractors into memory.
     * Call once from Application.onCreate() in a background coroutine.
     * By the time the user taps Download, Python is already hot.
     */
    suspend fun warmUp(context: Context) {
        try {
            ensureStarted(context)              // start on Main thread
            withContext(Dispatchers.IO) {       // heavy yt-dlp loading on IO thread
                val result = Python.getInstance()
                    .getModule("youtube_downloader")
                    .callAttr("warmup")
                    .toString()
                Log.d(TAG, "Python warmup: $result")
            }
        } catch (e: Exception) {
            // Non-fatal — first download will just pay the cold-start cost
            Log.w(TAG, "Python warmup failed (non-fatal): ${e.message}")
        }
    }
}
