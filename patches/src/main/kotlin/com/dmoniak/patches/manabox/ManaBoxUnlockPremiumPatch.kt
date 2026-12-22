package com.dmoniak.patches.manabox

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_MANABOX
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

/**
 * ManaBox (skilldevs.com.manabox) PRO adds cloud sync, extra binders, and richer card
 * scanner collection info. The Dart/Flutter side of those features cannot be unlocked by
 * a bytecode patch, so this patch targets the client-side premium gating (boolean state
 * getters, paywall/lock checks, and entitlement flags) to unlock what is reachable, and
 * documents the Dart-side limitation.
 */
@Suppress("unused")
val manaBoxUnlockPremiumPatch = bytecodePatch(
    name = "Unlock Premium Collection Features - ManaBox (Experimental)",
    description = "Unlocks client-side ManaBox Premium gating (premium state getters, paywall/lock " +
        "checks, and entitlement flags) so bounders, scanner collection info, and premium UI become " +
        "reachable on patched APKs. Cloud sync, restore, and multi-device sync live in Dart/Flutter " +
        "and cannot be unlocked by a bytecode patch.",
) {
    compatibleWith(COMPATIBILITY_MANABOX)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeManaBoxUnlockPremiumLogic(logger)
    }
}

fun BytecodePatchContext.executeManaBoxUnlockPremiumLogic(logger: Logger) {
    logger.info("Executing Unlock Premium patch for ManaBox...")
    var premiumHooks = 0
    var paywallHooks = 0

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
                val mName = method.name
                val mNameLower = mName.lowercase()
                val retType = method.returnType
                val pTypes = method.parameterTypes

                // 1. Premium / Pro state getters -> true
                if (retType == "Z" && pTypes.isEmpty() && (
                    mNameLower == "ispremium" ||
                    mNameLower == "ispro" ||
                    mNameLower == "isproactive" ||
                    mNameLower == "haspremiumaccess" ||
                    mNameLower == "hasproaccess" ||
                    mNameLower == "ispremiumactive" ||
                    mNameLower == "issubscribed" ||
                    mNameLower == "issubscriptionactive" ||
                    mNameLower == "canusepro" ||
                    mNameLower == "canaccesspro" ||
                    mNameLower == "isentitlementactive"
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
                        logger.info("[ManaBox Premium] Unlocked premium state in ${classDef.type}->${method.name} -> true")
                    } catch (e: Exception) {
                        logger.warning("[ManaBox Premium] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // 2. Paywall / lock / restriction checks -> false (unlock)
                if (retType == "Z" && pTypes.isEmpty() && (
                    mNameLower == "shouldshowpaywall" ||
                    mNameLower == "isfeaturelocked" ||
                    mNameLower == "islockedbypremium" ||
                    mNameLower == "ispremiumrequired" ||
                    mNameLower == "shouldshowupgrade" ||
                    mNameLower == "isbindersetlocked" ||
                    mNameLower == "isscannerinfoLocked" ||
                    mNameLower == "hasbindingcapacity"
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
                        paywallHooks++
                        logger.info("[ManaBox Premium] Bypassed paywall/lock in ${classDef.type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.warning("[ManaBox Premium] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    // ManaBox is Dart/Flutter based: cloud sync, restore, multi-device sync, and the
    // Dart-side binder/scanner premium logic cannot be unlocked by bytecode. Report it.
    if (premiumHooks == 0 && paywallHooks == 0) {
        logger.warning(
            "[ManaBox Premium] No client-side premium/lock method matched; the Dart-side " +
                "cloud sync and binder/scanner premium features remain unreachable via bytecode",
        )
    } else {
        logger.info("[ManaBox Premium] Total client-side hooks applied: ${premiumHooks + paywallHooks}")
    }
}