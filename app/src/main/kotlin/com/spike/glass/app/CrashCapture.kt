package com.spike.glass.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Startup crash capture.
 *
 * A crash while drawing the **first** frame leaves nothing the user can send:
 * the process dies, the window never appears, and "tap the icon, it exits" is
 * all the report can contain. This installs a default uncaught-exception
 * handler that, before the process dies, writes the throwable somewhere that
 * survives it:
 *
 *  1. `Log.e(CRASH_TAG, …)` with the full stack — readable with
 *     `adb logcat -s GlassCrash` or any log viewer app;
 *  2. a file under the app's external files dir —
 *     `/sdcard/Android/data/<app>/files/crash/last-crash.txt`, visible to a file
 *     manager and to `adb pull`, no permission needed;
 *  3. the clipboard, so the user can long-press → paste into a message.
 *
 * It is deliberately tiny and dependency-free: it must be the first thing in
 * the process that can fail, so it runs at the top of `Application.onCreate`
 * and at the top of `Activity.onCreate` (whichever wins).
 *
 * It does **not** swallow the crash: the default handler still runs, so the app
 * still dies exactly as before. This only adds evidence.
 */
object CrashCapture {

    const val CRASH_TAG = "GlassCrash"

    @Volatile
    private var installed = false

    @Volatile
    var lastPhase: String = "init"
        private set

    fun recordPhase(phase: String) {
        lastPhase = phase
    }

    /** Installs the handler once per process. Safe to call twice. */
    fun install(context: Context) {
        if (installed) return
        installed = true

        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(appContext, thread, error) }
            // Always continue to the real handler: never hide a crash.
            previous?.uncaughtException(thread, error)
        }
    }

    private fun record(context: Context, thread: Thread, error: Throwable) {
        val stack = StringWriter().also { sw ->
            PrintWriter(sw).use { pw ->
                pw.println("time: ${timestamp()}")
                pw.println("thread: ${thread.name}")
                pw.println("phase: $lastPhase")
                pw.println("device: ${Build.MANUFACTURER} ${Build.MODEL} / API ${Build.VERSION.SDK_INT}")
                pw.println("app: ${BuildConfigFields.VERSION_NAME} (${BuildConfigFields.VERSION_CODE})")
                pw.println()
                error.printStackTrace(pw)
            }
        }.toString()

        Log.e(CRASH_TAG, stack)

        val file = File(context.getExternalFilesDir(null), "crash/last-crash.txt")
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(stack)
        }

        runCatching {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("last crash", stack))
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    /** Path the handler writes to; reported to the user so they can find it. */
    fun crashFile(context: Context): File =
        File(context.getExternalFilesDir(null), "crash/last-crash.txt")
}

/**
 * Build metadata without depending on generated `BuildConfig` fields (this
 * project does not enable `buildConfig`, and enabling it would be a build
 * change outside this fix).
 */
internal object BuildConfigFields {
    const val VERSION_NAME = "0.1"
    const val VERSION_CODE = 1
}
