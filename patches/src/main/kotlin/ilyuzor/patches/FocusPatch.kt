package ilyuzor.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch

/** Opt-in native focus editor; existing connection and Premium unchanged. */
val ulivesFocusPatch = patch(
    name = "ULives focus",
    description = "Read and edit focus tasks, timer presets, task links and configured per-mode rewards through the native editor.",
    default = false
) {
    compatibleWith(Compatibility(name = "ULives",packageName = "io.ulives.plana",targets = listOf(AppTarget(version = "1.14.6", minSdk = 32))))
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = "Lilyuzor/bridge/ModuleCapabilities;", name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->focus()V")
    }
}
