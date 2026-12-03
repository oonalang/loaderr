package astral.loader

import android.os.Handler
import android.os.Looper
import java.util.concurrent.TimeUnit
import java.io.ByteArrayOutputStream

class CommandRunner {
    data class ExecutionResult(val exitCode: Int?, val timedOut: Boolean, val error: String?, val diagnostic: String? = null) {
        val exitedSuccessfully: Boolean get() = !timedOut && error == null && exitCode == 0
    }

    fun hasRootAccess(): Boolean {
        var process: Process? = null
        return try {
            process = ProcessBuilder("su", "-c", "id -u")
                .redirectErrorStream(true)
                .start()
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0 &&
                    process.inputStream.bufferedReader().use { it.readLine()?.trim() } == "0"
            }
        } catch (_: Exception) {
            false
        } finally {
            process?.destroy()
        }
    }

    private fun classifyOutput(raw: String): String? = when {
        raw.contains("permission denied", ignoreCase = true) ->
            "Android denied native-loader execution"
        raw.contains("operation not permitted", ignoreCase = true) ->
            "Process access was denied by Android"
        raw.contains("no such file", ignoreCase = true) ->
            "Native loader or dependency was not found"
        raw.contains("exec format error", ignoreCase = true) ->
            "Native loader architecture is not supported"
        raw.contains("not found", ignoreCase = true) ->
            "Native loader or target was not found"
        else -> null
    }

    fun run(command: String, onComplete: (ExecutionResult) -> Unit = {}) {
        val mainHandler = Handler(Looper.getMainLooper())
        Thread {
            var process: Process? = null
            var result = ExecutionResult(null, false, "Native loader could not be started")
            try {
                val shell = if (hasRootAccess()) "su" else "sh"
                process = ProcessBuilder(shell, "-c", command)
                    .redirectErrorStream(true)
                    .start()
                val runningProcess = process
                val output = ByteArrayOutputStream(4096)
                val reader = Thread {
                    try {
                        runningProcess.inputStream.use { stream ->
                            val buffer = ByteArray(1024)
                            while (true) {
                                val length = stream.read(buffer)
                                if (length < 0) break
                                val available = 4096 - output.size()
                                if (available > 0) output.write(buffer, 0, minOf(length, available))
                            }
                        }
                    } catch (_: Exception) { }
                }
                reader.isDaemon = true
                reader.start()
                val finished = runningProcess.waitFor(20, TimeUnit.SECONDS)
                if (!finished) runningProcess.destroyForcibly()
                reader.join(500)
                val diagnostic = classifyOutput(output.toString("UTF-8"))
                result = if (finished) {
                    ExecutionResult(runningProcess.exitValue(), false, null, diagnostic)
                } else {
                    ExecutionResult(null, true, "Native loader timed out", diagnostic)
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                result = ExecutionResult(null, false, "Native loader execution interrupted")
            } catch (error: Exception) {
                result = ExecutionResult(null, false, error.javaClass.simpleName)
            } finally {
                process?.destroy()
                val completed = result
                mainHandler.post { onComplete(completed) }
            }
        }.apply { isDaemon = true }.start()
    }
}
