package com.example.droidsample.crash

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Global uncaught exception and crash-log manager for DroidSample.
 *
 * Captures complete device, OS, app version, memory, thread, breadcrumb, and full
 * stack trace details synchronously on crash, persists them to app storage, and
 * launches [CrashReportActivity] in a dedicated `:crash` process so users can
 * immediately inspect, copy, or share the crash log.
 */
object CrashManager : Thread.UncaughtExceptionHandler {
    private const val TAG = "CrashManager"
    private const val CRASH_DIR_NAME = "crash_logs"
    private const val LATEST_CRASH_FILE = "latest_crash.txt"
    private const val PREFS_NAME = "droidsample_crash_prefs"
    private const val KEY_PENDING_CRASH = "pending_crash_alert"
    private const val MAX_HISTORY_FILES = 10
    private const val MAX_BREADCRUMBS = 25

    internal const val EXTRA_CRASH_REPORT = "extra_crash_report"
    internal const val EXTRA_CRASH_TITLE = "extra_crash_title"
    internal const val EXTRA_CRASH_SUMMARY = "extra_crash_summary"
    internal const val EXTRA_CRASH_FILE_PATH = "extra_crash_file_path"

    private val installed = AtomicBoolean(false)
    private val handlingCrash = AtomicBoolean(false)
    private val breadcrumbs = ArrayDeque<String>(MAX_BREADCRUMBS)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null

    @Volatile
    private var lastActivityName: String = "none"

    /**
     * Installs [CrashManager] as the default uncaught exception handler and registers
     * lightweight lifecycle breadcrumbs. Safe to call multiple times.
     */
    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        appContext = application.applicationContext
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(this)

        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                val name = activity::class.java.simpleName
                lastActivityName = name
                addBreadcrumb("Activity created: $name")
            }

            override fun onActivityStarted(activity: Activity) {
                addBreadcrumb("Activity started: ${activity::class.java.simpleName}")
            }

            override fun onActivityResumed(activity: Activity) {
                val name = activity::class.java.simpleName
                lastActivityName = name
                addBreadcrumb("Activity resumed: $name")
            }

            override fun onActivityPaused(activity: Activity) {
                addBreadcrumb("Activity paused: ${activity::class.java.simpleName}")
            }

            override fun onActivityStopped(activity: Activity) {
                addBreadcrumb("Activity stopped: ${activity::class.java.simpleName}")
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                addBreadcrumb("Activity destroyed: ${activity::class.java.simpleName}")
            }
        })

        addBreadcrumb("CrashManager installed")
    }

    /**
     * Records a timestamped breadcrumb kept in an in-memory ring buffer for crash diagnostics.
     */
    fun addBreadcrumb(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        synchronized(breadcrumbs) {
            if (breadcrumbs.size >= MAX_BREADCRUMBS) {
                breadcrumbs.removeFirst()
            }
            breadcrumbs.addLast("$stamp  $message")
        }
    }

    /**
     * Records a non-fatal exception into crash history without killing the app.
     *
     * @param context Android context used for app metadata and file storage.
     * @param throwable Caught exception to log.
     * @param tag Optional feature/screen label.
     * @return Saved crash report file, or `null` if writing failed.
     */
    fun recordNonFatal(context: Context, throwable: Throwable, tag: String = "NonFatal"): File? {
        val report = buildCrashReport(
            context = context.applicationContext,
            thread = Thread.currentThread(),
            throwable = throwable,
            kind = "NON-FATAL ($tag)"
        )
        return persistReport(context.applicationContext, report)
    }

    /**
     * Returns the full text of the most recent persisted crash report, if any.
     */
    fun getLatestCrashReport(context: Context): String? {
        val file = File(crashDir(context), LATEST_CRASH_FILE)
        return if (file.isFile) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    /**
     * Returns persisted crash log files ordered newest first.
     */
    fun getCrashHistory(context: Context): List<File> {
        val dir = crashDir(context)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".txt") && f.name != LATEST_CRASH_FILE }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Deletes all persisted crash logs from app storage and clears any pending crash alert.
     */
    fun clearCrashLogs(context: Context) {
        crashDir(context).listFiles()?.forEach { runCatching { it.delete() } }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PENDING_CRASH, false)
            .commit()
    }

    /**
     * Returns the latest crash report if a crash occurred since the user last dismissed
     * the alert, or `null` if there is no pending crash.
     */
    fun consumePendingCrashReport(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_PENDING_CRASH, false)) return null
        val report = getLatestCrashReport(context)
        prefs.edit().putBoolean(KEY_PENDING_CRASH, false).apply()
        return report
    }

    /**
     * Triggers a deliberate [IllegalStateException] to verify the crash screen end-to-end.
     */
    fun triggerTestCrash() {
        addBreadcrumb("Manual test crash requested")
        throw IllegalStateException("DroidSample manual test crash — CrashManager verification")
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (!handlingCrash.compareAndSet(false, true)) {
            defaultHandler?.uncaughtException(thread, throwable)
            return
        }

        val ctx = appContext
        if (ctx == null) {
            defaultHandler?.uncaughtException(thread, throwable)
            return
        }

        try {
            val report = buildCrashReport(
                context = ctx,
                thread = thread,
                throwable = throwable,
                kind = "FATAL UNCAUGHT EXCEPTION"
            )
            Log.e(TAG, report)
            val savedFile = persistReport(ctx, report, markPending = true)

            val launchIntent = Intent(ctx, CrashReportActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_CRASH_REPORT, report)
                putExtra(EXTRA_CRASH_TITLE, throwable::class.java.simpleName.ifBlank { "Exception" })
                putExtra(EXTRA_CRASH_SUMMARY, throwable.message ?: "No error message provided")
                savedFile?.absolutePath?.let { putExtra(EXTRA_CRASH_FILE_PATH, it) }
            }
            ctx.startActivity(launchIntent)
        } catch (secondary: Throwable) {
            Log.e(TAG, "Failed to display CrashReportActivity", secondary)
            defaultHandler?.uncaughtException(thread, throwable)
            return
        }

        Process.killProcess(Process.myPid())
        exitProcess(10)
    }

    private fun buildCrashReport(
        context: Context,
        thread: Thread,
        throwable: Throwable,
        kind: String
    ): String {
        val now = Date()
        val localFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
        val utcFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        }.getOrNull()

        val versionName = pkgInfo?.versionName ?: "unknown"
        val versionCode = pkgInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        } ?: -1L

        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val totalMb = rt.totalMemory() / (1024 * 1024)
        val maxMb = rt.maxMemory() / (1024 * 1024)

        val isMainThread = thread.id == Looper.getMainLooper().thread.id
        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH
        } else {
            "N/A"
        }

        val stackWriter = StringWriter()
        throwable.printStackTrace(PrintWriter(stackWriter))

        val recentBreadcrumbs = synchronized(breadcrumbs) { breadcrumbs.toList() }

        return buildString {
            appendLine("========================================")
            appendLine("DROIDSAMPLE CRASH REPORT")
            appendLine("========================================")
            appendLine("Type           : $kind")
            appendLine("Time (Local)   : ${localFmt.format(now)}")
            appendLine("Time (UTC)     : ${utcFmt.format(now)}")
            appendLine("Exception      : ${throwable::class.java.name}")
            appendLine("Message        : ${throwable.message ?: "(none)"}")
            appendLine()
            appendLine("--- APP INFO ---")
            appendLine("Package        : ${context.packageName}")
            appendLine("Version        : $versionName ($versionCode)")
            appendLine("Target SDK     : ${context.applicationInfo.targetSdkVersion}")
            appendLine("Last Activity  : $lastActivityName")
            appendLine()
            appendLine("--- DEVICE & OS ---")
            appendLine("Device         : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Brand/Hardware : ${Build.BRAND} / ${Build.HARDWARE}")
            appendLine("Android        : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Security Patch : $securityPatch")
            appendLine("Build Display  : ${Build.DISPLAY}")
            appendLine("ABIs           : ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine()
            appendLine("--- THREAD & MEMORY ---")
            appendLine("Thread         : ${thread.name} (id=${thread.id}, main=$isMainThread)")
            appendLine("Heap Used/Tot  : ${usedMb} MB / ${totalMb} MB (max ${maxMb} MB)")
            appendLine()
            appendLine("--- RECENT BREADCRUMBS ---")
            if (recentBreadcrumbs.isEmpty()) {
                appendLine("(none recorded)")
            } else {
                recentBreadcrumbs.forEach { appendLine(it) }
            }
            appendLine()
            appendLine("--- STACK TRACE ---")
            appendLine(stackWriter.toString().trimEnd())
            appendLine("========================================")
        }
    }

    private fun persistReport(
        context: Context,
        report: String,
        markPending: Boolean = false
    ): File? {
        return try {
            val dir = crashDir(context).apply { mkdirs() }
            File(dir, LATEST_CRASH_FILE).writeText(report, Charsets.UTF_8)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val historyFile = File(dir, "crash_$stamp.txt")
            historyFile.writeText(report, Charsets.UTF_8)

            if (markPending) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_PENDING_CRASH, true)
                    .commit()
            }

            // Prune older history files
            val history = dir.listFiles { f ->
                f.isFile && f.name.startsWith("crash_") && f.name.endsWith(".txt")
            }?.sortedByDescending { it.lastModified() }.orEmpty()
            history.drop(MAX_HISTORY_FILES).forEach { runCatching { it.delete() } }

            historyFile
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to persist crash report", e)
            null
        }
    }

    private fun crashDir(context: Context): File = File(context.filesDir, CRASH_DIR_NAME)
}
