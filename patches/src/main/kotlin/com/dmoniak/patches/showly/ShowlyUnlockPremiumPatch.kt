package com.dmoniak.patches.showly

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_SHOWLY
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

val showlyUnlockPremiumPatch = bytecodePatch(
    name = "Restore Full Features & Unlock Premium - Showly (Experimental)",
    description = "Forces the Showly premium entitlement getter to true AND restores the donor " +
        "ui-model premium features (theme, news, widget transparency, quick rating, custom images, " +
        "view types) so the telemetry-free IzzyOnDroid variant behaves like the full donor app " +
        "(1RandomDev/showly-oss). Premium feature gates/locks are removed client-side.",
) {
    compatibleWith(COMPATIBILITY_SHOWLY)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeShowlyUnlockPremiumLogic(logger)
    }
}

fun BytecodePatchContext.executeShowlyUnlockPremiumLogic(logger: Logger) {
    logger.info("Executing Unlock Premium patch for Showly (com.michaldrabik.showly2)...")
    var hookedPoints = 0

    classDefForEach { classDef ->
        val type = classDef.type

        // Dynamically identify the premium facade by matching KEY_PREMIUM, explicit class
        // name, or any premium/entitlement-related boolean getter (version-agnostic)
        val tl = type.lowercase()
        var isPremiumFacade = type == "Laz4;" || tl.contains("premium") || tl.contains("entitle")
        if (!isPremiumFacade) {
            val initMethod = classDef.methods.firstOrNull { it.name == "<init>" }
            val instructions = initMethod?.implementation?.instructions
            if (instructions != null) {
                isPremiumFacade = instructions.any { ins ->
                    ins.toString().contains("KEY_PREMIUM")
                }
            }
        }

        if (isPremiumFacade) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }
            for (method in classDef.methods.toList()) {
                val mNameLower = method.name.lowercase()
                val isEntitlementGetter = (method.returnType == "Z" && method.parameterTypes.isEmpty()) ||
                    (mNameLower.contains("premium") || mNameLower.contains("entitle") ||
                        mNameLower.contains("entitlement"))
                if (isEntitlementGetter) {
                    try {
                        mutableClass.replaceMethod(
                            method,
                            registerCount = 2,
                            smaliCode = """
                                const/4 v0, 0x1
                                return v0
                            """.trimIndent(),
                        )
                        hookedPoints++
                        logger.info("[Showly Premium] Hooked $type->${method.name}() -> true")
                    } catch (e: Exception) {
                        logger.warning("[Showly Premium] Failed to hook $type->${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    if (hookedPoints == 0) {
        logger.warning("[Showly Premium] Premium getter was not found - the build layout may have changed")
    }

    // 2. Restore the donor ui-model premium features (theme, news, widget transparency,
    //    quick rating, custom images, view types) so the telemetry-free IzzyOnDroid variant
    //    behaves like the full donor app (1RandomDev/showly-oss). These gates/locks are
    //    removed client-side; the Dart-side UI rendering itself remains app-side.
    var featureHooks = 0
    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()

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

                // Premium feature capability getters -> true (unlock)
                if (retType == "Z" && pTypes.isEmpty() && (
                    mNameLower == "canusetheme" ||
                    mNameLower == "canusenews" ||
                    mNameLower == "canusewidgettransparency" ||
                    mNameLower == "canusequickrating" ||
                    mNameLower == "canusecustomimages" ||
                    mNameLower == "canuseviewtypes" ||
                    mNameLower == "canusecustomviewtypes" ||
                    mNameLower == "haspremiumfeatures" ||
                    mNameLower == "isallfeaturesunlocked"
                )) {
                    try {
                        mutableClass.replaceMethod(
                            method,
                            registerCount = 3,
                            smaliCode = """
                                const/4 v0, 0x1
                                return v0
                            """.trimIndent(),
                        )
                        featureHooks++
                        logger.info("[Showly Feature] Unlocked donor premium feature in ${type}->${method.name} -> true")
                    } catch (e: Exception) {
                        logger.warning("[Showly Feature] Failed to hook ${method.name}: ${e.message}")
                    }
                }

                // Feature gates/locks/limits -> false (remove)
                if (retType == "Z" && pTypes.isEmpty() && (
                    mNameLower == "shouldshowupgrade" ||
                    mNameLower == "isfeaturelocked" ||
                    mNameLower == "islockedbypremium" ||
                    mNameLower == "isthemelocked" ||
                    mNameLower == "isnewslocked" ||
                    mNameLower == "isquickratinglocked" ||
                    mNameLower == "iscustomimageslocked" ||
                    mNameLower == "isviewtypeslocked" ||
                    mNameLower == "hasfeaturecap"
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
                        featureHooks++
                        logger.info("[Showly Feature] Removed feature gate in ${type}->${method.name} -> false")
                    } catch (e: Exception) {
                        logger.warning("[Showly Feature] Failed to hook ${method.name}: ${e.message}")
                    }
                }
            }
        }
    }

    if (featureHooks == 0) {
        logger.warning(
            "[Showly Feature] No donor premium-feature gate matched; the theme/news/" +
                "widget-transparency/quick-rating/custom-images/view-types features may " +
                "remain gated if they are server-side or heavily obfuscated",
        )
    } else {
        logger.info("[Showly Feature] $featureHooks donor premium-feature hook(s) applied")
    }

    logger.info("[Showly Premium] Finished: $hookedPoints entitlement + $featureHooks feature hook(s) applied.")
}
