package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object MediaUtils {

    private val imageCache = LruCache<Int, ImageBitmap>(40)

    /**
     * Client-side WebP compression from Android Photo Picker Uri.
     * Ensures image stays compact for fast offline sync and Firestore bounds.
     */
    suspend fun compressUriToWebPBase64(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 520,
        maxBase64Chars: Int = 95_000
    ): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return@withContext null

            var sampleSize = 1
            while (origW / sampleSize > maxDimensionPx * 2 || origH / sampleSize > maxDimensionPx * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val ratio = minOf(
                maxDimensionPx.toFloat() / decoded.width.toFloat(),
                maxDimensionPx.toFloat() / decoded.height.toFloat(),
                1f
            )
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            var quality = 76
            var encoded = ""
            while (quality >= 28) {
                val out = ByteArrayOutputStream()
                scaled.compress(format, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= maxBase64Chars) break
                quality -= 12
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            encoded.takeIf { it.length <= maxBase64Chars }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Image(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val key = base64.hashCode()
        imageCache.get(key)?.let { return it }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val imageBitmap = bmp.asImageBitmap()
            imageCache.put(key, imageBitmap)
            imageBitmap
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * On-device MediaRecorder / MediaPlayer controller for Oral History Voice Notes.
 */
class VoiceAudioManager(private val appContext: Context) {

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentRecordFile: File? = null
    private var recordStartMillis: Long = 0L

    fun startRecording(): Boolean {
        stopPlayback()
        stopRecordingInternal()
        return try {
            val outFile = File(appContext.cacheDir, "kinroot_voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(24000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentRecordFile = outFile
            recordStartMillis = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            stopRecordingInternal()
            false
        }
    }

    fun currentAmplitudeNormalized(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 22000f).coerceIn(0.08f, 1f)
        } catch (_: Exception) {
            0.1f
        }
    }

    /**
     * Stops recording and returns (base64Audio, durationSeconds).
     */
    fun stopRecording(): Pair<String, Long>? {
        val file = currentRecordFile ?: return null
        val elapsedSec = ((System.currentTimeMillis() - recordStartMillis) / 1000L).coerceAtLeast(1L)
        stopRecordingInternal()
        return try {
            if (!file.exists() || file.length() == 0L) return null
            val bytes = file.readBytes()
            file.delete()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > 340_000) {
                // Keep within Firestore document rule cap
                null
            } else {
                encoded to elapsedSec
            }
        } catch (_: Exception) {
            null
        }
    }

    fun cancelRecording() {
        val file = currentRecordFile
        stopRecordingInternal()
        file?.delete()
    }

    private fun stopRecordingInternal() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        currentRecordFile = null
    }

    fun playBase64Audio(base64: String, onCompleted: () -> Unit): Boolean {
        stopPlayback()
        if (base64.isBlank()) return false
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val tempFile = File(appContext.cacheDir, "kinroot_play_${base64.hashCode()}.m4a")
            FileOutputStream(tempFile).use { it.write(bytes) }
            val mp = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                prepare()
                start()
            }
            player = mp
            true
        } catch (_: Exception) {
            stopPlayback()
            false
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    fun release() {
        cancelRecording()
        stopPlayback()
    }
}
