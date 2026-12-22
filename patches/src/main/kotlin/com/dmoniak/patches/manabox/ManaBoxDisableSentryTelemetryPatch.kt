package com.dmoniak.patches.manabox

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_MANABOX
import com.dmoniak.patches.shared.replaceMethod
import java.util.logging.Logger

private data class SentryInitTarget(
    val owner: String,
    val name: String,
    val descriptor: String,
)

private val sentryInitTargets = listOf(
    SentryInitTarget(
        "Lio/sentry/android/core/SentryAndroid;",
        "init",
        "(Landroid/content/Context;)V",
    ),
    SentryInitTarget(
        "Lio/sentry/android/core/SentryAndroid;",
        "init",
        "(Landroid/content/Context;Lio/sentry/ILogger;)V",
    ),
    SentryInitTarget(
        "Lio/sentry/android/core/SentryAndroid;",
        "init",
        "(Landroid/content/Context;Lio/sentry/Sentry\$OptionsConfiguration;)V",
    ),
    SentryInitTarget(
        "Lio/sentry/android/core/SentryAndroid;",
        "init",
        "(Landroid/content/Context;Lio/sentry/ILogger;Lio/sentry/Sentry\$OptionsConfiguration;)V",
    ),
    SentryInitTarget(
        "Lio/sentry/Sentry;",
        "init",
        "(Lio/sentry/Sentry\$OptionsConfiguration;Z)V",
    ),
    SentryInitTarget(
        "Lio/sentry/Sentry;",
        "init",
        "(Lio/sentry/SentryOptions;Z)V",
    ),
)

val manaBoxDisableSentryTelemetryPatch = bytecodePatch(
    name = "Remove Sentry Telemetry - ManaBox (Experimental)",
    description = "Disables the Sentry SDK in ManaBox 4.4.0 by replacing its exact native init overloads with no-ops. " +
        "This is partial telemetry removal only: the Dart side of sentry_flutter, ad measurement, App Check and " +
        "reCAPTCHA remain untouched. Premium, cloud sync, binder limits and scanner information live in Dart " +
        "and cannot be unlocked by a bytecode patch.",
) {
    compatibleWith(COMPATIBILITY_MANABOX)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeManaBoxDisableSentryLogic(logger)
    }
}

fun BytecodePatchContext.executeManaBoxDisableSentryLogic(logger: Logger) {
    logger.info("Executing Sentry telemetry removal patch for ManaBox...")
    var hooks = 0

    classDefForEach { classDef ->
        val targets = sentryInitTargets.filter { it.owner == classDef.type }
        if (targets.isNotEmpty()) {
            val mutableClass = mutableClassDefBy(classDef)
            for (method in classDef.methods.toList()) {
                val descriptor = "(" + method.parameterTypes.joinToString("") { it.toString() } + ")" + method.returnType
                val target = targets.firstOrNull { it.name == method.name && it.descriptor == descriptor } ?: continue
                try {
                    mutableClass.replaceMethod(method, smaliCode = "return-void")
                    hooks++
                    logger.info("[ManaBox Telemetry] Disabled ${target.owner}->${target.name}${target.descriptor}")
                } catch (e: Exception) {
                    logger.warning("[ManaBox Telemetry] Failed ${target.owner}->${target.name}${target.descriptor}: ${e.message}")
                }
            }
        }
    }

    if (hooks == 0) {
        logger.warning("[ManaBox Telemetry] No Sentry init overload matched; telemetry remains enabled")
    } else {
        logger.info("[ManaBox Telemetry] Disabled $hooks Sentry init overload(s)")
    }
}
