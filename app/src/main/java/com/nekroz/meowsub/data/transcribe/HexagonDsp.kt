package com.nekroz.meowsub.data.transcribe

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException

/**
 * The Hexagon NPU's side of whisper.cpp (libggml-htp-v*.so, built by scripts/build-hexagon.sh)
 * ships in the APK's assets. The DSP loader reads it from a real file, so it is copied out to
 * app storage once per app version, and the loader's search path pointed there.
 */
internal object HexagonDsp {
    private const val TAG = "HexagonDsp"
    private const val ASSET_DIR = "dsp"

    @Volatile
    private var prepared = false

    /** Makes the DSP libraries loadable. Call before the first [WhisperNative.load]. */
    fun prepare(context: Context) {
        if (prepared) return
        synchronized(this) {
            if (prepared) return
            try {
                val dir = extract(context.applicationContext)
                if (dir != null) WhisperNative.setDspLibraryPath(dir.absolutePath)
            } catch (e: IOException) {
                // The NPU won't start and whisper.cpp falls back to the CPU.
                Log.w(TAG, "Could not extract the DSP libraries", e)
            }
            prepared = true
        }
    }

    /** Copies the assets to app storage if this app version hasn't yet; null = none bundled. */
    private fun extract(context: Context): File? {
        val names = context.assets.list(ASSET_DIR).orEmpty().filter { it.endsWith(".so") }
        if (names.isEmpty()) return null
        val dir = File(context.noBackupFilesDir, ASSET_DIR)
        val stamp = File(dir, ".version")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
        if (stamp.isFile && stamp.readText() == version && names.all { File(dir, it).isFile }) return dir

        dir.deleteRecursively()
        dir.mkdirs()
        for (name in names) {
            context.assets.open("$ASSET_DIR/$name").use { input ->
                File(dir, name).outputStream().use { input.copyTo(it) }
            }
        }
        stamp.writeText(version)
        Log.i(TAG, "Extracted ${names.joinToString()} to $dir")
        return dir
    }
}
