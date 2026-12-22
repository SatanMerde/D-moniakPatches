package com.dmoniak.patches.bandlab

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_BANDLAB
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

/**
 * BandLab v11.36.x shows "BandLab was installed incorrectly / install from Google Play"
 * when the app detects its install source is not the Play Store. This patch spoofs the
 * installer source and neutralizes the client-side install-verification checks so the
 * patched APK is accepted as properly installed.
 */
@Suppress("unused")
val bandLabBypassInstallationCheckPatch = bytecodePatch(
    name = "Bypass Installed Incorrectly Warning - BandLab (Experimental)",
    description = "Spoofs the Google Play Store (com.android.vending) install source and neutralizes " +
        "client-side install-verification checks so BandLab stops showing the \"installed incorrectly\" " +
        "warning on patched APKs. Server-side signature/integrity checks may still remain.",
) {
    compatibleWith(COMPATIBILITY_BANDLAB)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeBandLabBypassInstallationLogic(logger)
    }
}

fun BytecodePatchContext.executeBandLabBypassInstallationLogic(logger: Logger) {
    logger.info("Executing Bypass Installed Incorrectly patch for BandLab...")
    var installerHooks = 0
    var verifyHooks = 0

    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()

        // Skip standard framework internals while preserving app-level classes
        val isFramework = tl.startsWith("landroid/") ||
            tl.startsWith("lkotlin/") ||
            tl.startsWith("ljava/") ||
            tl.startsWith("lcom/android/vending/")

        if (!isFramework) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }

            for (method in classDef.methods.toList()) {
                if (method.implementation == null) continue
                val isStatic = AccessFlags.STATIC.isSet(method.accessFlags)
                val mName = method.name
                val mNameLower = mName.lowercase()
                val retType = method.returnType
                val pTypes = method.parameterTypes

                // 1. Installer source / package name getters -> com.android.vending
                if (!isStatic && pTypes.isEmpty() && retType == "Ljava/lang/String;" && (
                    mNameLower == "getinstallerpackagename" ||
                    mNameLower == "getinstallersource" ||
                    mNameLower == "getinstallpackagename" ||
                    mNameLower == "getinstaller" ||
                    mNameLower == "getorigin" ||
                    mNameLower == "getsourcepackage" ||
                    mNameLower == "getinstallsource"
                )) {
                    try {
                        replaceMethod(
                            method = method,
                            registerCount = 3,
                            smaliCode = """
                                const-string v0, "com.android.vending"
                                return-object v0
                            """.trimIndent(),
                        )
                        installerHooks++
                        logger.info("[BandLab Install] Spoofed installer source in ${classDef.type}->${method.name} -> com.android.vending")
                    } catch (e: Exception) {
                        logger.warning("[BandLab Install] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // 2. Install-verification boolean checks -> false (not "incorrectly installed")
                if (!isStatic && pTypes.isEmpty() && retType == "Z" && (
                    mNameLower == "isinstalledincorrectly" ||
                    mNameLower == "shouldshowinstallwarning" ||
                    mNameLower == "shouldshowplaystorewarning" ||
                    mNameLower == "isinstallverified" ||
                    mNameLower == "isinstalledfromplaystore" ||
                    mNameLower == "isofficialinstall" ||
                    mNameLower == "checkinstallsource" ||
                    mNameLower == "isvalidinstall"
                )) {
                    try {
                        replaceMethod(
                            method = method,
                            registerCount = 3,
                            smaliCode = """
                                const/4 v0, 0x0
                                return v0
                            """.trimIndent(),
                        )
                        verifyHooks++
                        logger.info("[BandLab Install] Neutralized install verification in ${classDef.type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.warning("[BandLab Install] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    // R8 renames app-level methods, so name-based hooks can match nothing on some builds.
    // Report it instead of failing silently.
    if (installerHooks == 0 && verifyHooks == 0) {
        logger.warning(
            "[BandLab Install] No installer/verification method matched in this build; " +
                "the warning may remain if the check is server-side or heavily obfuscated",
        )
    } else {
        logger.info("[BandLab Install] Total hooks applied: ${installerHooks + verifyHooks}")
    }
}