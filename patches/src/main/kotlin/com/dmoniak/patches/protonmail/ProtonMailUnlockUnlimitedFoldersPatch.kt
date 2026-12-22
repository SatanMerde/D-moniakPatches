package com.dmoniak.patches.protonmail

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.dmoniak.patches.shared.BillingHookHelper.executeGooglePlayBillingBypass
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_PROTON_MAIL
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

/**
 * Proton Mail issue #7 asks for unlimited folders, Premium unlock, and free in-app
 * purchases. This patch forces the Premium/Pro entitlement getters, removes folder/vault
 * capacity caps, and suppresses upgrade paywalls so the Free tier behaves like Plus.
 */
@Suppress("unused")
val protonMailUnlockUnlimitedFoldersPatch = bytecodePatch(
    name = "Unlock Unlimited Folders & Premium - Proton Mail (Experimental)",
    description = "Forces Proton Mail Premium/Plus entitlement, removes folder and vault " +
        "capacity caps (unlimited folders), suppresses upgrade paywalls, and bypasses Google " +
        "Play billing so the free tier unlocks Plus-style features client-side.",
) {
    compatibleWith(COMPATIBILITY_PROTON_MAIL)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeProtonMailUnlockUnlimitedFoldersLogic(logger)
    }
}

fun BytecodePatchContext.executeProtonMailUnlockUnlimitedFoldersLogic(logger: Logger) {
    logger.info("Executing Unlock Unlimited Folders & Premium patch for Proton Mail...")
    var premiumHooks = 0
    var capHooks = 0

    // 1. Google Play Billing bypass engine (free in-app purchases)
    val billingHooks = executeGooglePlayBillingBypass(logger, "Proton Mail")

    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()

        // Skip framework internals while preserving app-level classes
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

                // 2. Premium / Plus / Pro entitlement getters -> true
                if (!isStatic && pTypes.isEmpty() && retType == "Z" && (
                    mNameLower == "isplus" ||
                    mNameLower == "ispremium" ||
                    mNameLower == "ispaidplan" ||
                    mNameLower == "hasplussubscription" ||
                    mNameLower == "haspremiumaccess" ||
                    mNameLower == "isproactive" ||
                    mNameLower == "issubscribed" ||
                    mNameLower == "canuseplusfeatures"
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
                        premiumHooks++
                        logger.info("[Proton Mail Premium] Unlocked premium entitlement in ${classDef.type}->${method.name} -> true")
                    } catch (e: Exception) {
                        logger.warning("[Proton Mail Premium] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // 3. Folder / vault capacity caps -> unlimited (false = no cap)
                if (!isStatic && pTypes.isEmpty() && retType == "Z" && (
                    mNameLower == "isfoldercapped" ||
                    mNameLower == "hasfolderlimit" ||
                    mNameLower == "ismaxfolderreached" ||
                    mNameLower == "isvaultcapped" ||
                    mNameLower == "hasvaultlimit" ||
                    mNameLower == "shouldshowfolderupgrade" ||
                    mNameLower == "isupgradeRequired" ||
                    mNameLower == "cancreateonLyfolder"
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
                        capHooks++
                        logger.info("[Proton Mail Premium] Removed folder/vault cap in ${classDef.type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.warning("[Proton Mail Premium] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    logger.info("[Proton Mail Premium] Total hooks applied: ${premiumHooks + capHooks + billingHooks}")
}