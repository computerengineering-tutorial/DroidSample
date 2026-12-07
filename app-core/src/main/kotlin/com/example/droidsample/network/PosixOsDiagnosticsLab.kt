package com.example.droidsample.network

import android.content.Context
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.FileDescriptor

/**
 * Diagnostic snapshot produced by exercising POSIX system calls in [android.system.Os].
 *
 * @property uid Effective user ID returned by [Os.getuid].
 * @property pid Process ID returned by [Os.getpid].
 * @property sysname Kernel/OS name from [Os.uname] (`StructUtsname.sysname`).
 * @property nodename Network node hostname from [Os.uname] (`StructUtsname.nodename`).
 * @property release Kernel release string from [Os.uname] (`StructUtsname.release`).
 * @property version Kernel version string from [Os.uname] (`StructUtsname.version`).
 * @property machine Hardware architecture string from [Os.uname] (`StructUtsname.machine`).
 * @property statTargetPath Filesystem path passed to [Os.stat].
 * @property statSizeBytes File/directory byte size from [android.system.StructStat.st_size].
 * @property statModeOctal Octal representation of [android.system.StructStat.st_mode].
 * @property statInode Inode number from [android.system.StructStat.st_ino].
 * @property statUidGid Owner UID:GID pair from [android.system.StructStat.st_uid] and `st_gid`.
 * @property pipeLoopbackResult Summary of [Os.pipe] and [Os.poll] readiness probe.
 * @property pollRevents Bitmask of returned poll events (`StructPollfd.revents`).
 * @property error Optional error message if any syscall failed.
 */
data class PosixOsSnapshot(
    val uid: Int = -1,
    val pid: Int = -1,
    val sysname: String = "",
    val nodename: String = "",
    val release: String = "",
    val version: String = "",
    val machine: String = "",
    val statTargetPath: String = "",
    val statSizeBytes: Long = 0L,
    val statModeOctal: String = "",
    val statInode: Long = 0L,
    val statUidGid: String = "",
    val pipeLoopbackResult: String = "",
    val pollRevents: Int = 0,
    val error: String? = null,
)

/**
 * Exercises low-level POSIX syscalls exposed by [android.system.Os] (`uname`, `getuid`, `getpid`,
 * `stat`, `pipe`, and `poll`) for network/socket-layer system diagnostics.
 *
 * @property context Application or activity [Context] used to resolve a safe internal path for [Os.stat].
 */
class PosixOsDiagnosticsLab(private val context: Context) {
    private val appContext = context.applicationContext

    /**
     * Runs [Os.getuid], [Os.getpid], [Os.uname], [Os.stat], [Os.pipe], and [Os.poll] and returns
     * a structured [PosixOsSnapshot].
     *
     * @param targetPath Optional filesystem path to inspect with [Os.stat]; defaults to `filesDir`.
     */
    fun runPosixDiagnostics(targetPath: String? = null): PosixOsSnapshot {
        val path = targetPath?.takeIf { it.isNotBlank() } ?: appContext.filesDir.absolutePath
        var pipeFds: Array<FileDescriptor>? = null
        return try {
            val uid = Os.getuid()
            val pid = Os.getpid()
            val uts = Os.uname()
            val st = Os.stat(path)

            pipeFds = Os.pipe()
            val readFd = pipeFds[0]
            val writeFd = pipeFds[1]

            val pollRead = StructPollfd().apply {
                fd = readFd
                events = OsConstants.POLLIN.toShort()
            }
            val pollWrite = StructPollfd().apply {
                fd = writeFd
                events = OsConstants.POLLOUT.toShort()
            }
            val readyCount = Os.poll(arrayOf(pollRead, pollWrite), 50)
            val writeRevents = pollWrite.revents.toInt()
            val isWritable = (writeRevents and OsConstants.POLLOUT) != 0

            PosixOsSnapshot(
                uid = uid,
                pid = pid,
                sysname = uts.sysname.orEmpty(),
                nodename = uts.nodename.orEmpty(),
                release = uts.release.orEmpty(),
                version = uts.version.orEmpty(),
                machine = uts.machine.orEmpty(),
                statTargetPath = path,
                statSizeBytes = st.st_size,
                statModeOctal = "0${st.st_mode.toString(8)}",
                statInode = st.st_ino,
                statUidGid = "${st.st_uid}:${st.st_gid}",
                pipeLoopbackResult = "Os.pipe() -> 2 FDs; Os.poll() ready=$readyCount, writeReady=$isWritable",
                pollRevents = writeRevents,
            )
        } catch (t: Throwable) {
            PosixOsSnapshot(
                statTargetPath = path,
                error = "${t::class.simpleName}: ${t.message}",
            )
        } finally {
            pipeFds?.forEach { fd ->
                try {
                    Os.close(fd)
                } catch (_: Throwable) {
                }
            }
        }
    }
}
