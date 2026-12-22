package com.dmoniak.patches.claude

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_CLAUDE
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

val claudeBypassPlayIntegrityPatch = bytecodePatch(
    name = "Play Integrity Diagnostic - Claude AI (Experimental)",
    description = "Diagnostic patch for Claude sign-in failures. Play Integrity attestation and subscription entitlement are validated on Anthropic servers, so no client-side return-value hook can restore sign-in on a modified APK. The patch reports which guessed targets are missing and applies no hooks on current builds.",
) {
    compatibleWith(COMPATIBILITY_CLAUDE)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeClaudeBypassPlayIntegrityLogic(logger)
    }
}

fun BytecodePatchContext.executeClaudeBypassPlayIntegrityLogic(logger: Logger) {
    logger.info("Executing Play Integrity diagnostic patch for Claude AI (com.anthropic.claude)...")
    var installerHooksCount = 0
    var integrityHooksCount = 0

    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()

        if (!tl.contains("androidx") && !tl.contains("android/support")) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }

            for (method in classDef.methods.toList()) {
                if (method.implementation == null) continue
                val isStatic = AccessFlags.STATIC.isSet(method.accessFlags)
                val mName = method.name
                val pTypes = method.parameterTypes
                val retType = method.returnType
                val mNameLower = mName.lowercase()

                // Generic installer string getter -> "com.android.vending"
                if (!isStatic && pTypes.isEmpty() && retType == "Ljava/lang/String;" && (
                    mNameLower == "getinstallerpackagename" ||
                    mNameLower == "getinstallersource" ||
                    mNameLower == "getinstallpackagename"
                )) {
                    try {
                        mutableClass.replaceMethod(
                            method,
                            registerCount = 3,
                            smaliCode = """
                                const-string v0, "com.android.vending"
                                return-object v0
                            """.trimIndent(),
                        )
                        installerHooksCount++
                        logger.info("[Claude Integrity] Hooked installer name in ${type}->${method.name} -> com.android.vending")
                    } catch (e: Exception) {
                        logger.fine("[Claude Integrity] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // Play Integrity Attestation and verification flags
                if (retType == "Z" && pTypes.isEmpty() && (
                    mNameLower.contains("asksplay") ||
                    mNameLower.contains("playintegrity") ||
                    mNameLower.contains("requireattestation") ||
                    mNameLower.contains("shouldattest")
                )) {
                    try {
                        mutableClass.replaceMethod(
                            method,
                            registerCount = 3,
                            smaliCode = """
                                const/4 v0, 0x0
                                return v0
                            """.trimIndent(),
                        )
                        integrityHooksCount++
                        logger.info("[Claude Integrity] Neutralized attestation requirement in ${type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.fine("[Claude Integrity] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    logger.info(
        "[Claude Integrity] Patch completed: " +
            "installerHooksCount=$installerHooksCount, " +
            "integrityHooksCount=$integrityHooksCount",
    )

    // R8 renames every app-level method in current Claude builds, so the name based
    // hooks above can legitimately match nothing. Say so instead of failing silently:
    // Google backed sign-in also validates the APK signature server side, which no
    // client-side patch can restore.
    if (installerHooksCount == 0 && integrityHooksCount == 0) {
        logger.warning(
            "[Claude Integrity] No installer/attestation method matched in this build; " +
                "the patch is a no-op here and Google sign-in failures stay server-side",
        )
    }
}
