package ilyuzor.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val SERVICE = "Lio/ulives/plana/focus/FocusForegroundService;"
private const val HELPER = "Lilyuzor/bridge/FocusProgress;"

val ulivesFocusNotificationPatch = patch(
    name = "ULives focus notification progress",
    description = "Refresh native focus progress in the existing foreground notification while the screen is active; does not run bridge in background.",
    default = false
) {
    compatibleWith(Compatibility(name = "ULives", packageName = "io.ulives.plana",
        targets = listOf(AppTarget(version = "1.14.6", minSdk = 32))))
    dependsOn(ulivesConnectionCorePatch)
    execute {
        val start = Fingerprint(definingClass = SERVICE, name = "onStartCommand", returnType = "I",
            parameters = listOf("Landroid/content/Intent;", "I", "I")).method
        val anchors = start.implementation!!.instructions.mapIndexedNotNull { index, ins ->
            val call = ins as? Instruction35c ?: return@mapIndexedNotNull null
            val ref = call.reference as? MethodReference ?: return@mapIndexedNotNull null
            if (call.opcode != Opcode.INVOKE_VIRTUAL || ref.definingClass != "Landroid/app/Service;" ||
                ref.name != "startForeground" || ref.returnType != "V") return@mapIndexedNotNull null
            val parameters = ref.parameterTypes.map { it.toString() }
            require(parameters == listOf("I", "Landroid/app/Notification;", "I") ||
                    parameters == listOf("I", "Landroid/app/Notification;"))
            require(call.registerC == 1 && call.registerD == 6 && call.registerE == 0 &&
                    call.registerCount == parameters.size+1)
            Triple(index, call.registerC, call.registerE)
        }
        require(anchors.size == 2) { "Unexpected ULives foreground notification anchors" }
        // Insert descending, so indices computed from original DEX remain valid.
        anchors.sortedByDescending { it.first }.forEach { (index, service, notification) ->
            start.addInstruction(index+1,
                "invoke-static {v$service, v$notification}, $HELPER->started(Landroid/app/Service;Landroid/app/Notification;)V")
        }
        Fingerprint(definingClass = SERVICE, name = "onDestroy", returnType = "V", parameters = emptyList())
            .method.addInstruction(0, "invoke-static/range {p0 .. p0}, $HELPER->cancel(Landroid/app/Service;)V")
    }
}
