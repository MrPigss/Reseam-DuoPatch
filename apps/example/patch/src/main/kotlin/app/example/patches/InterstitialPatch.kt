package app.example.patches

import app.reseam.patch.CompatiblePackage
import app.reseam.patch.dex.*
import app.reseam.patch.klass
import app.reseam.patch.patch
import app.reseam.patch.types.FieldRef
import app.reseam.patch.types.MethodRef

private data class ReadinessTarget(
    val dexIndex: Int,
    val owner: String,
    val holder: String,
    val observable: String,
    val readyState: String,
    val adsInterface: String,
    val adsImplementation: String,
    val readinessState: String,
)

private val readinessTargets =
    mapOf(
        "6.104.5" to ReadinessTarget(4, "Lf7l;", "Lyd0;", "Lxt40;", "Lk7l;", "Lmsh;", "Llth;", "Lawh;"),
        "6.107.4" to ReadinessTarget(5, "Leol;", "Log9;", "Lw370;", "Ljol;", "Lr5i;", "Lq6i;", "Lg9i;"),
    )

val interstitialPatch =
    patch("Disable interstitial readiness") {
        compatibleWith(CompatiblePackage("com.duolingo", readinessTargets.keys.toList()))
        execute {
            val version = manifest.versionName
            val target = requireNotNull(readinessTargets[version]) { "Unsupported readiness version: $version" }
            val method = klass(target.owner).classDef.methods.single { it.name == "a" && it.proto == "()Z" }
            require(
                method.dexIndex == target.dexIndex && method.info.accessFlags == 0x11u &&
                    !method.isStatic && method.registersSize == 3 && method.insSize == 1,
            ) { "Unexpected readiness method header" }
            val instructions = method.instructions
            require(
                instructions.size == 26 && instructions.sumOf {
                    when (it.opcode) {
                        Opcode.CONST_4, Opcode.MOVE_RESULT, Opcode.MOVE_RESULT_OBJECT,
                        Opcode.RETURN,
                        -> 1

                        Opcode.IGET_OBJECT, Opcode.CHECK_CAST, Opcode.INSTANCE_OF,
                        Opcode.IF_NEZ,
                        -> 2

                        Opcode.INVOKE_VIRTUAL -> 3

                        else -> error("Unexpected readiness opcode: ${it.opcode}")
                    }
                } == 49,
            )
            // Identify only the automatic interstitial coordinator's readiness dependencies.
            require(
                instructions.mapNotNull { it.fieldRef } ==
                    listOf(
                        FieldRef(target.owner, "b", target.holder),
                        FieldRef(target.holder, "c", "Ljava/lang/Object;"),
                        FieldRef(target.holder, "d", "Ljava/lang/Object;"),
                        FieldRef(target.holder, "b", "Ljava/lang/Object;"),
                        FieldRef(target.holder, "f", "Ljava/lang/Object;"),
                    ),
            )
            val getValue = MethodRef(target.observable, "getValue", "()Ljava/lang/Object;")
            require(
                instructions.mapNotNull { it.methodRef } ==
                    listOf(getValue, getValue, MethodRef(target.adsImplementation, "i", "()Z"), getValue),
            )
            require(
                instructions.mapNotNull { it.typeRef } ==
                    listOf(
                        target.observable,
                        target.readyState,
                        target.observable,
                        target.adsInterface,
                        target.adsImplementation,
                        target.observable,
                        target.readinessState,
                    ),
            )
            // shortcut: try metadata is externally checked on the pinned XAPK; recheck before reuse.
            method.replaceBody(
                3,
                0,
                buildInstructions {
                    constInt(0, 0)
                    returnValue(0)
                },
            )
        }
    }
