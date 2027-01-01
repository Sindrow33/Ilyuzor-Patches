package ilyuzor.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch

val ulivesBridgePatch = patch(
    name = "ULives personal HTTPS bridge",
    description = "Opt-in foreground bridge for your own ULives data. Does not alter Premium.",
    default = false
) {
    compatibleWith(Compatibility(
        name = "ULives",
        packageName = "io.ulives.plana",
        targets = listOf(AppTarget(version = "1.14.6"))
    ))
    extendWith("extensions/extension.mpe")
    execute {
        val resume = Fingerprint(
            definingClass = "Lio/ulives/plana/MainActivity;",
            name = "onResume",
            returnType = "V",
            parameters = emptyList()
        )
        resume.method.addInstruction(0, "invoke-static {p0}, Lilyuzor/bridge/Bridge;->onResume(Landroid/app/Activity;)V")
    }
}
