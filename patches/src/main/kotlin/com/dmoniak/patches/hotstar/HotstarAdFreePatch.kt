package com.dmoniak.patches.hotstar

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.dmoniak.patches.shared.AdBlockHelper.executeComprehensiveAdBlock
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_HOTSTAR
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

val hotstarAdFreePatch = bytecodePatch(
    name = "Ad-Free & Live Sports Ad-Block - JioHotstar",
    description = "Strips pre-roll, mid-roll, and live cricket match video ads (SSAI), and eliminates feed banners and sponsored cards in JioHotstar.",
) {
    compatibleWith(COMPATIBILITY_HOTSTAR)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeHotstarAdFreeLogic(logger)
    }
}

fun BytecodePatchContext.executeHotstarAdFreeLogic(logger: Logger) {
    logger.info("Executing battle-tested Ad-Free & Live Sports Ad-Block patch for JioHotstar (in.startv.hotstar)...")

    // 1. SSAI & AdMetadata constructor hook
    try {
        AdMetadataConstructorFingerprint.method.addInstructions(
            0,
            """
            const/4 p1, 0x1
            const/4 p2, 0x1
            const/4 p3, 0x0
            const/4 p4, 0x0
            const/4 p5, 0x0
            const-string p6, ""
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Hooked AdMetadata constructor (pre-roll=0, mid-roll=0, ssaiTag='')")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] AdMetadataConstructorFingerprint failed: ${e.message}")
    }

    // 2. Neuter WatchLiveAdsViewModel session initializer
    try {
        WatchLiveAdsInitFingerprint.method.addInstructions(
            0,
            """
            return-void
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutered WatchLiveAdsViewModel live ad session initializer")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] WatchLiveAdsInitFingerprint failed: ${e.message}")
    }

    // 3. Hide home feed banner / display ads composable
    try {
        DisplayAdComposableFingerprint.method.addInstructions(
            0,
            """
            return-void
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutered DisplayAd composable")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] DisplayAdComposableFingerprint failed: ${e.message}")
    }

    // 4. Block SGAI (Server-Guided Ad Insertion) prefetcher — return empty list
    try {
        SgaiPrefetcherGetAdFingerprint.method.addInstructions(
            0,
            """
            invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;
            move-result-object v0
            return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Blocked SGAI prefetcher live ad cache")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] SgaiPrefetcherGetAdFingerprint failed: ${e.message}")
    }

    // 5. Block LiveAdsManager ad processing loop
    try {
        LiveAdsManagerProcessFingerprint.method.addInstructions(
            0,
            """
            sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;
            return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Blocked LiveAdsManager processing loop")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] LiveAdsManagerProcessFingerprint failed: ${e.message}")
    }

    // 6. Neutralize SGAI (Server-Guided Ad Insertion) and SCTE live cricket ad pods
    try {
        replaceMethod(
            LiveAdMetadataGetScteFetchAdUrlFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const-string v0, ""
                return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized LiveAdMetadata.getScteFetchAdUrl")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] LiveAdMetadataGetScteFetchAdUrlFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetSgaiConfigGetSgaiAdsUrlFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const-string v0, ""
                return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.SgaiConfig.getSgaiAdsUrl")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetSgaiConfigGetSgaiAdsUrlFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetSgaiConfigHasPrefetchNetworkConfigFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const/4 v0, 0x0
                return v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.SgaiConfig.hasPrefetchNetworkConfig")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetSgaiConfigHasPrefetchNetworkConfigFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetSgaiConfigHasSyncCallConfigFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const/4 v0, 0x0
                return v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.SgaiConfig.hasSyncCallConfig")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetSgaiConfigHasSyncCallConfigFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetLiveStreamAdDataGetAdServerUrlFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const-string v0, ""
                return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.LiveStreamAdData.getAdServerUrl")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetLiveStreamAdDataGetAdServerUrlFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetLiveStreamAdDataGetSgaiAdsUrlFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const-string v0, ""
                return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.LiveStreamAdData.getSgaiAdsUrl")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetLiveStreamAdDataGetSgaiAdsUrlFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetLiveStreamAdDataGetSsaiTagFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const-string v0, ""
                return-object v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.LiveStreamAdData.getSsaiTag")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetLiveStreamAdDataGetSsaiTagFingerprint failed: ${e.message}")
    }

    try {
        replaceMethod(
            PlayerWidgetLiveStreamAdDataHasSgaiConfigFingerprint.method,
            registerCount = 2,
            smaliCode = """
                const/4 v0, 0x0
                return v0
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Neutralized PlayerWidget.LiveStreamAdData.hasSgaiConfig")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerWidgetLiveStreamAdDataHasSgaiConfigFingerprint failed: ${e.message}")
    }

    // 6b. Disable the custom SCTE-35 live ad pipeline at its source. The live player
    // only instantiates CustomScteEventScheduler/HlsCustomScteResolver when
    // PlayerConfig.customScteEventPrefixes is non-empty; forcing an empty set here
    // stops server-side live ad insertion without pinning obfuscated owners.
    try {
        replaceMethod(
            PlayerConfigCustomSctePrefixesFingerprint.method,
            registerCount = 2,
            smaliCode = """
                new-instance v1, Ljava/util/HashSet;
                invoke-direct {v1}, Ljava/util/HashSet;-><init>()V
                return-object v1
            """.trimIndent()
        )
        logger.info("[Hotstar AdBlock] Disabled custom SCTE live-ad pipeline (empty prefixes)")
    } catch (e: Exception) {
        logger.warning("[Hotstar AdBlock] PlayerConfigCustomSctePrefixesFingerprint failed: ${e.message}")
    }

    // 7. Comprehensive Google IMA SDK & FreeWheel suppression
    var hookedPoints = executeComprehensiveAdBlock(logger, "JioHotstar")

    // 8. Live SCTE-35 / SGAI pipeline: exact class + method rewrites only.
    // The previous implementation classified a class by scanning every instruction of
    // every method for a subsystem name, then rewrote every method whose signature
    // merely looked like a candidate. That can hit unrelated code on a future build.
    // Every target below is pinned to the exact owner/method/descriptor pair observed
    // in JioHotstar 26.10.26.0, and a miss is logged instead of guessed.
    val appliedLiveAdTargets = mutableSetOf<String>()
    classDefForEach { classDef ->
        val targets = hotstarLiveAdTargets.filter { it.owner == classDef.type }
        if (targets.isNotEmpty()) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }
            for (method in classDef.methods.toList()) {
                val methodDescriptor = "(" + method.parameterTypes.joinToString("") { pType -> pType.toString() } + ")" + method.returnType
                val target = targets.firstOrNull { it.name == method.name && it.descriptor == methodDescriptor } ?: continue
                try {
                    mutableClass.replaceMethod(
                        method,
                        registerCount = target.registerCount,
                        smaliCode = target.smaliCode,
                    )
                    appliedLiveAdTargets += target.id
                    hookedPoints++
                    logger.info("[Hotstar LiveAd] ${target.label} ${target.id} result=APPLIED")
                } catch (e: Exception) {
                    logger.warning("[Hotstar LiveAd] Failed ${target.label} (${classDef.type}->${method.name}): ${e.message}")
                }
            }
        }
    }
    hotstarLiveAdTargets
        .filterNot { it.id in appliedLiveAdTargets }
        .forEach { logger.warning("[Hotstar LiveAd] No match for ${it.label} (${it.id}) - class layout may have changed") }

    // 9. Narrow ad-UI fallback, limited to Hotstar's own ad packages.
    // Subscription and entitlement getters (isAdFree, hasAdFreeSubscription, ...) are
    // deliberately not touched: they describe the account's actual plan, so rewriting
    // them would change entitlement state instead of only blocking ads.
    var adStateHooks = 0
    classDefForEach { classDef ->
        val type = classDef.type
        val tl = type.lowercase()
        val isHotstarAdPackage = tl.startsWith("lcom/hotstar/") &&
            (tl.contains("/ads/") || tl.contains("/ad/") || tl.contains("/adserver/"))
        if (isHotstarAdPackage) {
            val mutableClass by lazy { mutableClassDefBy(classDef) }
            for (method in classDef.methods.toList()) {
                if (method.implementation == null) continue
                if (AccessFlags.STATIC.isSet(method.accessFlags)) continue

                val mName = method.name.lowercase()
                val retType = method.returnType
                val isStateGetter = retType == "Z" && mName in hotstarAdStateGetters
                val isAdTrigger = retType == "V" && mName in hotstarAdTriggers
                if (!isStateGetter && !isAdTrigger) continue

                val smaliCode = if (isStateGetter) {
                    """
                    const/4 v0, 0x0
                    return v0
                    """.trimIndent()
                } else {
                    "return-void"
                }
                try {
                    mutableClass.replaceMethod(method, registerCount = 2, smaliCode = smaliCode)
                    adStateHooks++
                    logger.info("[Hotstar AdUI] ${classDef.type}->${method.name}")
                } catch (e: Exception) {
                    logger.warning("[Hotstar AdUI] Failed ${classDef.type}->${method.name}: ${e.message}")
                }
            }
        }
    }
    if (adStateHooks == 0) {
        logger.warning("[Hotstar AdUI] No ad-state getter matched inside com.hotstar ad packages")
    }

    logger.info(
        "[Hotstar AdBlock] Completed: $hookedPoints shared IMA/live hook(s), " +
            "${appliedLiveAdTargets.size}/${hotstarLiveAdTargets.size} exact live-ad target(s), " +
            "$adStateHooks ad-state hook(s)."
    )
}
