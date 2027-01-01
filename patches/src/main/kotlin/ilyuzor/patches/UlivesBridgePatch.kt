package ilyuzor.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.smali.ExternalLabel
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
        targets = listOf(AppTarget(version = "1.14.6", minSdk = 32))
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
        // Keep all ordinary sorts unchanged; use countdown deadline only in a homogeneous countdown list.
        val sort = Fingerprint(
            definingClass = "Ld5g;", name = "j", returnType = "Ljava/util/List;",
            parameters = listOf("Ljava/util/List;", "Lau;", "Z", "Z")
        )
        sort.method.addInstructions(0, """
            invoke-static/range {p0 .. p3}, Lilyuzor/bridge/SortFix;->countdown(Ljava/util/List;Ljava/lang/Object;ZZ)Ljava/util/List;
            move-result-object t0
            if-eqz t0, :original_sort
            return-object t0
        """.trimIndent(), ExternalLabel("original_sort", 0))
        // Observe only the app's backup controller and native feedback; no cloud credential access.
        Fingerprint(definingClass = "Lh12;", name = "b", returnType = "Lbu3;", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {p0}, Lilyuzor/bridge/NativeBackup;->capture(Ljava/lang/Object;)V")
        Fingerprint(definingClass = "Le02;", name = "e", returnType = "V", parameters = listOf("Ltz1;"))
            .method.addInstruction(0, "invoke-static {p0, p1}, Lilyuzor/bridge/NativeBackup;->feedback(Ljava/lang/Object;Ljava/lang/Object;)V")
    }
}
