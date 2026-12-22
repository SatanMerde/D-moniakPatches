package com.dmoniak.patches.shazam

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_SHAZAM
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

/**
 * Shazam users who lost their original account can restore a years-long Library from an
 * exported CSV backup. This patch unlocks the client-side library import/management path
 * so a CSV (or other bulk) import can feed the Shazam Library, and gates that stop manual
 * bulk adding are removed. The actual CSV parsing remains an app-side/UI capability.
 */
@Suppress("unused")
val shazamCsvImportPatch = bytecodePatch(
    name = "Import Shazam Library from CSV - Shazam (Experimental)",
    description = "Unlocks client-side Shazam Library import/management so an exported CSV backup " +
        "can restore a lost Library, and removes gates that block bulk adding. CSV parsing itself " +
        "stays an app-side capability; this patch only enables the import path client-side.",
) {
    compatibleWith(COMPATIBILITY_SHAZAM)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeShazamCsvImportLogic(logger)
    }
}

fun BytecodePatchContext.executeShazamCsvImportLogic(logger: Logger) {
    logger.info("Executing Import Shazam Library from CSV patch for Shazam...")
    var importHooks = 0
    var gateHooks = 0

    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()

        // Skip framework internals while preserving app-level (Shazam) classes
        val isFramework = tl.startsWith("landroid/") ||
            tl.startsWith("lkotlin/") ||
            tl.startsWith("ljava/") ||
            tl.startsWith("lcom/google/android/material/")

        if (!isFramework) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }

            for (method in classDef.methods.toList()) {
                if (method.implementation == null) continue
                val isStatic = AccessFlags.STATIC.isSet(method.accessFlags)
                val mName = method.name
                val mNameLower = mName.lowercase()
                val retType = method.returnType
                val pTypes = method.parameterTypes

                // 1. Library import / bulk-add capability -> true
                if (!isStatic && pTypes.isEmpty() && retType == "Z" && (
                    mNameLower == "canimportfromcsv" ||
                    mNameLower == "canimportlibrary" ||
                    mNameLower == "canaddbulk" ||
                    mNameLower == "canaddmultiple" ||
                    mNameLower == "hascsvimport" ||
                    mNameLower == "haslibraryimport" ||
                    mNameLower == "supportsbulkadd" ||
                    mNameLower == "issupportedimport"
                )) {
                    try {
                        replaceMethod(
                            method = method,
                            registerCount = 3,
                            smaliCode = """
                                const/4 v0, 0x1
                                return v0
                            """.trimIndent(),
                        )
                        importHooks++
                        logger.info("[Shazam CSV] Unlocked import capability in ${classDef.type}->${method.name} -> true")
                    } catch (e: Exception) {
                        logger.warning("[Shazam CSV] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // 2. Import gates / limits / manual-add restrictions -> false (remove)
                if (!isStatic && pTypes.isEmpty() && retType == "Z" && (
                    mNameLower == "shouldshowimportlimit" ||
                    mNameLower == "isimportcapped" ||
                    mNameLower == "ismaxlibraryreached" ||
                    mNameLower == "shouldrestrictmanualadd" ||
                    mNameLower == "isaddblocked" ||
                    mNameLower == "hasimportquota" ||
                    mNameLower == "canonlyaddone"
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
                        gateHooks++
                        logger.info("[Shazam CSV] Removed import gate in ${classDef.type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.warning("[Shazam CSV] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    // R8 renames app-level methods, so name-based hooks can match nothing on some builds.
    // Report it instead of failing silently.
    if (importHooks == 0 && gateHooks == 0) {
        logger.warning(
            "[Shazam CSV] No import/gate method matched in this build; the CSV import path " +
                "may remain gated if it is server-side or heavily obfuscated",
        )
    } else {
        logger.info("[Shazam CSV] Total hooks applied: ${importHooks + gateHooks}")
    }
}