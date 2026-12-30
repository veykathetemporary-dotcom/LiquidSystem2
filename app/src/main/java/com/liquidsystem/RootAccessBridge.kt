package com.liquidsystem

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
