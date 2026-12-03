package astral.loader

import android.os.Handler
import android.os.Looper
import java.util.concurrent.TimeUnit

class CommandRunner {
    data class ExecutionResult(val exitCode: Int?, val timedOut: Boolean, val error: String?) {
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
                val reader = Thread {
                    try {
                        runningProcess.inputStream.use { stream ->
                            val buffer = ByteArray(4096)
                            while (stream.read(buffer) != -1) { }
                        }
                    } catch (_: Exception) { }
                }
                reader.isDaemon = true
                reader.start()
                val finished = runningProcess.waitFor(20, TimeUnit.SECONDS)
                if (finished) {
                    result = ExecutionResult(runningProcess.exitValue(), false, null)
                } else {
                    runningProcess.destroyForcibly()
                    result = ExecutionResult(null, true, "Native loader timed out")
                }
                reader.join(500)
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
