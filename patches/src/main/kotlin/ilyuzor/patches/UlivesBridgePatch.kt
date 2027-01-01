package ilyuzor.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch

private val ulivesCompatibility = Compatibility(
    name = "ULives",
    packageName = "io.ulives.plana",
    targets = listOf(AppTarget(version = "1.14.6", minSdk = 32))
)

private const val CAPABILITIES = "Lilyuzor/bridge/ModuleCapabilities;"

/** The only patch embedding the extension and hooking the activity. */
val ulivesConnectionCorePatch = patch(
    name = "ULives connection core",
    description = "Opt-in foreground HTTPS connection and unchanged encrypted pairing. Select individual modules for access.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    extendWith("extensions/extension.mpe")
    execute {
        Fingerprint(
            definingClass = "Lio/ulives/plana/MainActivity;",
            name = "onResume", returnType = "V", parameters = emptyList()
        ).method.addInstruction(0, "invoke-static {p0}, Lilyuzor/bridge/Bridge;->onResume(Landroid/app/Activity;)V")
    }
}

// Dependencies are the pinned template's dependsOn(Patch...) API. Optional
// patches fingerprint the extension installation point after core insertion.
// Marker order is irrelevant; all run before Bridge reads module flags.
val ulivesTasksPatch = patch(
    name = "ULives tasks",
    description = "Tasks, subtasks, reflections, configured rewards and task categories.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->tasks()V")
    }
}

val ulivesAchievementsPatch = patch(
    name = "ULives achievements",
    description = "Achievements, categories and configured rewards; preserves countdown deadline sorting.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->achievements()V")
        // Retain original 0.3.6 countdown ordering hook exactly once.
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
    }
}

val ulivesShopPatch = patch(
    name = "ULives shop",
    description = "Reward shop, inventory and shop categories.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->shop()V")
    }
}

val ulivesAttributesPatch = patch(
    name = "ULives characteristics",
    description = "Characteristics and attribute groups.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->attributes()V")
    }
}

val ulivesDiagnosticsPatch = patch(
    name = "ULives diagnostics",
    description = "Opt-in bounded connection and crash diagnostics. No credentials or personal content in connection journal.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->diagnostics()V")
    }
}

val ulivesAppearancePatch = patch(
    name = "ULives appearance",
    description = "Native-themed pairing dialog and image tools; requires corresponding entity module for each operation.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->appearance()V")
        // The exact native root theme lambda; the extension observes only case 11.
        Fingerprint(
            definingClass = "Lx9;", name = "o", returnType = "Ljava/lang/Object;",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;")
        ).method.addInstruction(0, "invoke-static/range {p0 .. p0}, Lilyuzor/bridge/ThemeCapture;->observeRoot(Ljava/lang/Object;)V")
    }
}

/** Local profile avatar preview only. Intentionally not part of legacy preset. */
val ulivesLocalProfileAvatarPatch = patch(
    name = "ULives local profile avatar (preview)",
    description = "Local Photo Picker and private per-profile avatar preview in bridge settings. Does not change native profile cards or sync remotely.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->localProfileAvatar()V")
    }
}

val ulivesBackupPatch = patch(
    name = "ULives backups",
    description = "Authorized native Google Drive data/media backup actions; no restore or credential access.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(ulivesConnectionCorePatch)
    execute {
        Fingerprint(definingClass = CAPABILITIES, name = "install", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {}, Lilyuzor/bridge/ModuleCapabilities;->backup()V")
        Fingerprint(definingClass = "Lh12;", name = "b", returnType = "Lbu3;", parameters = emptyList())
            .method.addInstruction(0, "invoke-static {p0}, Lilyuzor/bridge/NativeBackup;->capture(Ljava/lang/Object;)V")
        Fingerprint(definingClass = "Le02;", name = "e", returnType = "V", parameters = listOf("Ltz1;"))
            .method.addInstruction(0, "invoke-static {p0, p1}, Lilyuzor/bridge/NativeBackup;->feedback(Ljava/lang/Object;Ljava/lang/Object;)V")
    }
}

/** Compatibility with saved 0.3.6 selection; no extension or hooks here. */
val ulivesBridgePatch = patch(
    name = "ULives personal HTTPS bridge",
    description = "Legacy convenience preset: enables core and all former 0.3.6 modules. Deselect to choose individual modules.",
    default = false
) {
    compatibleWith(ulivesCompatibility)
    dependsOn(
        ulivesConnectionCorePatch,
        ulivesTasksPatch,
        ulivesAchievementsPatch,
        ulivesShopPatch,
        ulivesAttributesPatch,
        ulivesDiagnosticsPatch,
        ulivesAppearancePatch,
        ulivesBackupPatch
    )
}
