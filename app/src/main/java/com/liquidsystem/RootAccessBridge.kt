package com.liquidsystem

import com.liquidsystem.nowbar.NowBarKeys
import java.util.concurrent.TimeUnit

/**
 * Minimal, permission-gated bridge for KernelSU/OneSU's standard su interface.
 *
 * The first operation deliberately verifies identity only. Privileged feature
 * commands will be added as explicit, narrowly-scoped operations rather than
 * accepting arbitrary shell strings from the UI.
 */
internal data class RootVerificationResult(
    val granted: Boolean,
    val message: String,
    val uid: String? = null
)

internal object RootAccessBridge {
    // Narrow Now Bar operations. The only value placed into a command is Base64 text.
    fun publishNowBarConfig(encoded: String): Boolean {
        if (!encoded.matches(Regex("[A-Za-z0-9+/=]+"))) return false
        return run("settings put global ${NowBarKeys.CONFIG} $encoded")
    }

    fun allowNowBarIntegration(): Boolean =
        run("settings delete global ${NowBarKeys.OFF} && settings delete global ${NowBarKeys.STARTS} && settings delete global ${NowBarKeys.STARTS}${NowBarKeys.AOD_SUFFIX}")

    fun restoreSamsungNowBar(): Boolean = run("settings put global ${NowBarKeys.OFF} user")

    /** Asks the hook to write down the layouts now, while the status bar is on screen. */
    fun askForLayouts(): Boolean = run("settings put global ${NowBarKeys.ASK} ${System.currentTimeMillis()}")

    fun restartSystemUi(): Boolean =
        run("settings delete global ${NowBarKeys.STARTS}; settings delete global ${NowBarKeys.STARTS}${NowBarKeys.AOD_SUFFIX}; kill $(pidof ${NowBarKeys.SYSTEM_UI})")

    private fun run(command: String): Boolean {
        val process = try {
            ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        } catch (error: Exception) {
            return false
        }
        return try {
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                false
            } else {
                process.inputStream.close()
                process.exitValue() == 0
            }
        } catch (error: Exception) {
            process.destroyForcibly()
            false
        }
    }

    fun verifyAccess(): RootVerificationResult {
        val process = try {
            ProcessBuilder("su", "-c", "id -u")
                .redirectErrorStream(true)
                .start()
        } catch (error: Exception) {
            return RootVerificationResult(
                granted = false,
                message = "Root manager command unavailable"
            )
        }

        return try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                RootVerificationResult(
                    granted = false,
                    message = "Root request timed out"
                )
            } else {
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                val exitCode = process.exitValue()
                val uid = output.lineSequence().lastOrNull()?.trim().orEmpty()

                if (exitCode == 0 && uid == "0") {
                    RootVerificationResult(
                        granted = true,
                        message = "Root access verified · UID 0",
                        uid = uid
                    )
                } else if (exitCode != 0) {
                    RootVerificationResult(
                        granted = false,
                        message = "Root permission denied or unavailable"
                    )
                } else {
                    RootVerificationResult(
                        granted = false,
                        message = "Root check returned an unexpected identity"
                    )
                }
            }
        } catch (error: Exception) {
            process.destroyForcibly()
            RootVerificationResult(
                granted = false,
                message = "Could not verify root access"
            )
        }
    }
}
