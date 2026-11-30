package com.spaceaudio.app.data.storage

import android.net.Uri
import com.spaceaudio.app.data.local.entity.TrackEntity
import com.spaceaudio.app.data.repository.AudioRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports all SpaceAudio tracks + metadata into a portable .zip archive
 * and restores tracks into Room + local storage from any .zip archive.
 */
object ZipBackupManager {

    private const val MANIFEST_NAME = "spaceaudio_manifest.json"
    private const val PROFILE_JSON_NAME = "profile.json"
    private const val PROFILE_AVATAR_NAME = "profile_avatar.jpg"
    private const val PROFILE_BANNER_NAME = "profile_banner.jpg"
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "flac", "wav")

    suspend fun exportToZip(
        outputStream: OutputStream,
        tracks: List<TrackEntity>,
        profileManager: ProfileManager? = null,
        onProgress: (current: Int, total: Int, currentName: String) -> Unit = { _, _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val validTracks = tracks.filter { track ->
                val f = File(track.filePath)
                f.isFile && f.length() > 0L
            }
            val total = validTracks.size
            val manifest = JSONArray()
            val usedEntryNames = HashSet<String>()
            val artworkEntryByTrack = mutableMapOf<Long, String>()
            var exportedCount = 0

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
                for ((index, track) in validTracks.withIndex()) {
                    val file = File(track.filePath)

                    var entryFileName = file.name
                    var suffix = 1
                    while (!usedEntryNames.add(entryFileName)) {
                        val base = file.nameWithoutExtension
                        val ext = file.extension.ifBlank { "mp3" }
                        entryFileName = "${base}_$suffix.$ext"
                        suffix++
                    }

                    onProgress(index + 1, total, track.title)

                    val entryPath = "audio/$entryFileName"
                    zos.putNextEntry(ZipEntry(entryPath))
                    file.inputStream().use { input ->
                        input.copyTo(zos, bufferSize = 16 * 1024)
                    }
                    zos.closeEntry()

                    val artworkUri = track.thumbnailUri?.let(Uri::parse)
                    val artworkFile = artworkUri?.let { uri ->
                        when (uri.scheme) {
                            "file" -> uri.path?.let(::File)
                            null -> File(track.thumbnailUri!!)
                            else -> null
                        }
                    }?.takeIf { it.isFile && it.length() > 0L }
                    if (artworkFile != null) {
                        val artworkEntry = "artwork/${track.id}_${artworkFile.name}"
                        zos.putNextEntry(ZipEntry(artworkEntry))
                        artworkFile.inputStream().use { it.copyTo(zos, bufferSize = 16 * 1024) }
                        zos.closeEntry()
                        artworkEntryByTrack[track.id] = artworkEntry
                    }

                    manifest.put(
                        JSONObject().apply {
                            put("entryPath", entryPath)
                            put("fileName", entryFileName)
                            put("title", track.title)
                            put("artist", track.artist)
                            put("album", track.album)
                            put("durationMs", track.durationMs)
                            put("mimeType", track.mimeType)
                            put("originalUrl", track.originalUrl ?: "")
                            put("sourceProvider", track.sourceProvider)
                            put("folderName", track.folderName)
                            put("addedTimestamp", track.addedTimestamp)
                            put("isFavorite", track.isFavorite)
                            put("playCount", track.playCount)
                            put("thumbnailUri", track.thumbnailUri ?: "")
                            put("artworkEntry", artworkEntryByTrack[track.id] ?: "")
                        }
                    )
                    exportedCount++
                }

                zos.putNextEntry(ZipEntry(MANIFEST_NAME))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                // Export local profile (name, theme color, avatar image)
                profileManager?.let { pm ->
                    zos.putNextEntry(ZipEntry(PROFILE_JSON_NAME))
                    zos.write(pm.toJson().toString(2).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    pm.getAvatarFile()?.let { avatar ->
                        zos.putNextEntry(ZipEntry(PROFILE_AVATAR_NAME))
                        avatar.inputStream().use { it.copyTo(zos, bufferSize = 16 * 1024) }
                        zos.closeEntry()
                    }
                    pm.getBannerFile()?.let { banner ->
                        zos.putNextEntry(ZipEntry(PROFILE_BANNER_NAME))
                        banner.inputStream().use { it.copyTo(zos, bufferSize = 16 * 1024) }
                        zos.closeEntry()
                    }
                }
            }

            exportedCount
        }
    }

    suspend fun importFromZip(
        inputStream: InputStream,
        audioRepository: AudioRepository,
        localStorageManager: LocalStorageManager,
        cacheDir: File,
        profileManager: ProfileManager? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        val tempDir = File(cacheDir, "zip_restore_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val extractedFiles = mutableMapOf<String, File>()
            val extractedArtwork = mutableMapOf<String, File>()
            var manifestJson: String? = null
            var profileJsonStr: String? = null
            var avatarBytes: ByteArray? = null
            var bannerBytes: ByteArray? = null

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = entry.name.replace("\\", "/")
                        if (safeName == MANIFEST_NAME) {
                            manifestJson = zis.readBytes().toString(Charsets.UTF_8)
                        } else if (safeName == PROFILE_JSON_NAME) {
                            profileJsonStr = zis.readBytes().toString(Charsets.UTF_8)
                        } else if (safeName == PROFILE_AVATAR_NAME) {
                            avatarBytes = zis.readBytes()
                        } else if (safeName == PROFILE_BANNER_NAME) {
                            bannerBytes = zis.readBytes()
                        } else if (safeName.startsWith("artwork/")) {
                            val imageName = File(safeName).name
                            val ext = imageName.substringAfterLast('.', "").lowercase()
                            if (ext in setOf("jpg", "jpeg", "png", "webp")) {
                                val outFile = uniqueFile(tempDir, imageName)
                                outFile.outputStream().use { zis.copyTo(it, bufferSize = 16 * 1024) }
                                extractedArtwork[safeName] = outFile
                            }
                        } else {
                            val baseName = File(safeName).name
                            val ext = baseName.substringAfterLast('.', "").lowercase()
                            if (ext in AUDIO_EXTENSIONS && baseName.isNotBlank()) {
                                val outFile = uniqueFile(tempDir, baseName)
                                outFile.outputStream().use { fos ->
                                    zis.copyTo(fos, bufferSize = 16 * 1024)
                                }
                                extractedFiles[safeName] = outFile
                                extractedFiles[baseName] = outFile
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val manifestByEntry = mutableMapOf<String, JSONObject>()
            manifestJson?.let { raw ->
                runCatching {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val ep = obj.optString("entryPath", "")
                        val fn = obj.optString("fileName", "")
                        if (ep.isNotBlank()) manifestByEntry[ep] = obj
                        if (fn.isNotBlank()) manifestByEntry[fn] = obj
                    }
                }
            }

            val processedTempFiles = HashSet<File>()
            var restoredCount = 0
            // Pre-load existing originalUrls for fast dedup
            val existingUrls = audioRepository.getExistingOriginalUrls().toMutableSet()

            // Restore manifest-backed tracks first, then any standalone audio files
            val orderedFiles = extractedFiles.values.distinct()
            for (tempFile in orderedFiles) {
                if (!processedTempFiles.add(tempFile)) continue
                val meta = manifestByEntry["audio/${tempFile.name}"] ?: manifestByEntry[tempFile.name]

                // ── Pre-flight dedup checks BEFORE touching the filesystem ──────────
                val originalUrl = meta?.optString("originalUrl", "")?.ifBlank { null }
                val metaTitle  = meta?.optString("title", "")?.ifBlank { null }
                val metaArtist = meta?.optString("artist", "")?.ifBlank { null }

                // 1. Already have this URL → skip entirely (don't copy, don't insert)
                if (originalUrl != null && originalUrl in existingUrls) {
                    continue
                }

                val folderName = meta?.optString("folderName", "Downloads")?.ifBlank { "Downloads" } ?: "Downloads"
                val destDir = if (folderName.equals("Downloads", ignoreCase = true)) {
                    localStorageManager.getDownloadsDirectory()
                } else {
                    audioRepository.createFolder(folderName)
                    localStorageManager.getOrCreateFolder(folderName)
                }

                // 2. File with same name already exists in destination → reuse it, skip copy
                val existingDestFile = File(destDir, tempFile.name)
                val destFile = if (existingDestFile.isFile && existingDestFile.length() > 0L) {
                    existingDestFile  // reuse existing file; insertRestoredTrack will dedup in DB
                } else {
                    // File doesn't exist yet — copy it
                    val newFile = uniqueFile(destDir, tempFile.name)
                    tempFile.copyTo(newFile, overwrite = true)
                    newFile
                }

                val mediaInfo = localStorageManager.extractMediaInfo(destFile)
                val artworkEntry = meta?.optString("artworkEntry", "")?.ifBlank { null }
                val artworkTemp = artworkEntry?.let(extractedArtwork::get)
                val artworkPath = if (artworkTemp != null) {
                    val artworkFile = uniqueFile(localStorageManager.getArtworkDirectory(), artworkTemp.name)
                    artworkTemp.copyTo(artworkFile, overwrite = true)
                    Uri.fromFile(artworkFile).toString()
                } else {
                    meta?.optString("thumbnailUri", "")?.ifBlank { null }?.takeUnless {
                        Uri.parse(it).scheme == "file"
                    }
                }
                val now = System.currentTimeMillis()
                val title = metaTitle
                    ?: mediaInfo.title
                    ?: destFile.nameWithoutExtension
                val artist = metaArtist
                    ?: mediaInfo.artist
                    ?: "SpaceAudio"
                val album = meta?.optString("album", "")?.ifBlank { null }
                    ?: mediaInfo.album
                    ?: "SpaceAudio"
                val durationMs = meta?.optLong("durationMs", 0L)?.takeIf { it > 0 } ?: mediaInfo.durationMs
                val sourceProvider = meta?.optString("sourceProvider", "zip_import")?.ifBlank { "zip_import" } ?: "zip_import"
                val isFavorite = meta?.optBoolean("isFavorite", false) ?: false
                val addedTs = meta?.optLong("addedTimestamp", now)?.takeIf { it > 0 } ?: now
                val playCount = meta?.optInt("playCount", 0) ?: 0

                val entity = TrackEntity(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    filePath = destFile.absolutePath,
                    fileSize = destFile.length(),
                    mimeType = meta?.optString("mimeType", "audio/mpeg") ?: "audio/mpeg",
                    originalUrl = originalUrl,
                    sourceProvider = sourceProvider,
                    thumbnailUri = artworkPath,
                    folderName = folderName,
                    addedTimestamp = addedTs,
                    isNewUntilTimestamp = now + (5 * 60 * 1000L),
                    isFavorite = isFavorite,
                    playCount = playCount
                )
                // insertRestoredTrack does a final 3-level dedup check (path → url → title+artist)
                val insertedId = audioRepository.insertRestoredTrack(entity)
                if (insertedId > 0) {
                    restoredCount++
                    if (originalUrl != null) existingUrls.add(originalUrl)
                }
            }

            // Restore local profile if included in the backup
            profileManager?.let { pm ->
                profileJsonStr?.let { raw ->
                    runCatching { pm.restoreFromJson(JSONObject(raw)) }
                }
                avatarBytes?.let { bytes ->
                    pm.updateAvatarBytes(bytes)
                }
                bannerBytes?.let { bytes ->
                    pm.updateBannerBytes(bytes)
                }
            }

            Result.success(restoredCount)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun uniqueFile(dir: File, filename: String): File {
        val candidate = File(dir, filename)
        if (!candidate.exists()) return candidate
        val base = filename.substringBeforeLast('.')
        val ext = filename.substringAfterLast('.', "")
        var idx = 1
        while (true) {
            val next = File(dir, if (ext.isNotBlank()) "${base}_$idx.$ext" else "${base}_$idx")
            if (!next.exists()) return next
            idx++
        }
    }
}
