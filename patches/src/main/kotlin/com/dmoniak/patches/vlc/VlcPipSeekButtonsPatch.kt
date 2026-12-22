package com.dmoniak.patches.vlc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.dmoniak.patches.shared.Constants.COMPATIBILITY_VLC
import java.util.logging.Logger

private const val VIDEO_PLAYER_ACTIVITY = "Lorg/videolan/vlc/gui/video/VideoPlayerActivity;"
private const val PIP_SEEK_ACTIONS = "pipSeekActions"

private const val VLC_PACKAGE = "org.videolan.vlc"
private const val VLC_PLAYBACK_SERVICE = "org.videolan.vlc.PlaybackService"
private const val ACTION_SEEK_FORWARD = "org.videolan.vlc.remote.SeekForward"
private const val ACTION_SEEK_BACKWARD = "org.videolan.vlc.remote.SeekBackward"
private const val EXTRA_SEEK_DELAY = "org.videolan.vlc.EXTRA_SEEK_DELAY"

// Res ids taken from VLC 3.7.2 (org.videolan.vlc, versionCode 13070209).
private const val DRAWABLE_IC_AUTO_REWIND_10 = 0x7f08011a
private const val DRAWABLE_IC_AUTO_FORWARD_10 = 0x7f080109
private const val STRING_PLAYBACK_REWIND = 0x7f13038c
private const val STRING_PLAYBACK_FORWARD = 0x7f130387
private const val PENDING_INTENT_FLAGS = 0xc000000 // FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE

val vlcPipSeekButtonsPatch = bytecodePatch(
    name = "Seek Buttons in Picture-in-Picture - VLC (Experimental)",
    description = "Adds -10s / +10s buttons to the Picture-in-Picture window of VLC so playback can be scrubbed " +
        "without leaving PiP. Android does not expose a system seek bar inside PiP, so the seek controls are " +
        "provided as two PiP RemoteActions that reuse VLC's existing remote-seek command.",
) {
    compatibleWith(COMPATIBILITY_VLC)

    execute {
        val logger = Logger.getLogger(this::class.java.name)
        executeVlcPipSeekButtonsLogic(logger)
    }
}

fun BytecodePatchContext.executeVlcPipSeekButtonsLogic(logger: Logger) {
    logger.info("Executing Seek Buttons in Picture-in-Picture patch for VLC...")
    var hookedPoints = 0

    classDefForEach { classDef ->
        if (classDef.type == VIDEO_PLAYER_ACTIVITY) {
            val mutableClass = mutableClassDefBy(classDef)

            // switchToPopup()V is the only place where VLC builds its PiP params, and it
            // currently passes Collections.emptyList() to PictureInPictureParams.Builder.setActions().
            val switchToPopup = mutableClass.methods.firstOrNull {
                it.name == "switchToPopup" && it.parameterTypes.isEmpty() && it.returnType == "V"
            }
            val instructions = switchToPopup?.implementation?.instructions

            if (switchToPopup != null && instructions != null) {
                val emptyListIndex = instructions.indexOfFirst { instruction ->
                    val reference = (instruction as? ReferenceInstruction)?.reference
                    reference is MethodReference &&
                        reference.definingClass == "Lkotlin/collections/CollectionsKt;" &&
                        reference.name == "emptyList"
                }

                if (emptyListIndex >= 0) {
                    try {
                        mutableClass.addPipSeekActionHelpers()
                        val updatedMethod = switchToPopup.toMutable().apply {
                            replaceInstruction(
                                emptyListIndex,
                                "invoke-direct {p0}, $VIDEO_PLAYER_ACTIVITY->$PIP_SEEK_ACTIONS()Ljava/util/List;",
                            )
                        }
                        mutableClass.methods.remove(switchToPopup)
                        mutableClass.methods.add(updatedMethod)
                        hookedPoints++
                        logger.info("[VLC PiP Seek] Redirected setActions(emptyList()) -> pipSeekActions() on VideoPlayerActivity")
                    } catch (e: Exception) {
                        logger.warning("[VLC PiP Seek] Failed to patch switchToPopup: ${e.message}")
                    }
                } else {
                    logger.warning(
                        "[VLC PiP Seek] setActions(emptyList()) call not found in switchToPopup()V - " +
                            "another build may already provide PiP actions",
                    )
                }
            } else {
                logger.warning("[VLC PiP Seek] switchToPopup()V not found or has no body")
            }
        }
    }

    logger.info("[VLC PiP Seek] Total PiP seek hooks applied: $hookedPoints")
}

private fun MutableClass.addPipSeekActionHelpers() {
    if (methods.any { it.name == PIP_SEEK_ACTIONS }) return

    // Helper building a RemoteAction from an icon, a title string resource and a relative
    // seek in seconds. VLC multiplies EXTRA_SEEK_DELAY by 1000 in PlaybackService.
    // The long parameter occupies two registers, so 14 registers keep p3 on an even pair
    // and leave v0-v8 free for locals.
    methods.add(
        ImmutableMethod(
            type,
            "buildPipSeekAction",
            listOf(
                ImmutableMethodParameter("I", emptySet(), null),
                ImmutableMethodParameter("I", emptySet(), null),
                ImmutableMethodParameter("J", emptySet(), null),
            ),
            "Landroid/app/RemoteAction;",
            AccessFlags.PRIVATE.value,
            emptySet(),
            null,
            ImmutableMethodImplementation(
                14,
                emptyList(),
                emptyList(),
                null,
            ),
        ).toMutable().apply {
            addInstructions(
                0,
                """
                const-string v6, "$VLC_PACKAGE"
                const-string v8, "$VLC_PLAYBACK_SERVICE"
                new-instance v2, Landroid/content/ComponentName;
                invoke-direct {v2, v6, v8}, Landroid/content/ComponentName;-><init>(Ljava/lang/String;Ljava/lang/String;)V

                invoke-virtual {p0, p1}, Landroid/content/Context;->getString(I)Ljava/lang/String;
                move-result-object v0

                invoke-static {p0, p2}, Landroid/graphics/drawable/Icon;->createWithResource(Landroid/content/Context;I)Landroid/graphics/drawable/Icon;
                move-result-object v1

                const-wide/16 v4, 0x0
                cmp-long v3, p3, v4
                if-gez v3, :cond_backward
                const-string v6, "$ACTION_SEEK_FORWARD"
                const/16 v8, 0x2a
                goto :cond_action

                :cond_backward
                const-string v6, "$ACTION_SEEK_BACKWARD"
                const/16 v8, 0x2b

                :cond_action
                new-instance v7, Landroid/content/Intent;
                invoke-direct {v7, v6}, Landroid/content/Intent;-><init>(Ljava/lang/String;)V
                invoke-virtual {v7, v2}, Landroid/content/Intent;->setComponent(Landroid/content/ComponentName;)Landroid/content/Intent;
                const-string v6, "$EXTRA_SEEK_DELAY"
                invoke-virtual {v7, v6, p3, p4}, Landroid/content/Intent;->putExtra(Ljava/lang/String;J)Landroid/content/Intent;

                const v6, $PENDING_INTENT_FLAGS
                invoke-static {p0, v8, v7, v6}, Landroid/app/PendingIntent;->getForegroundService(Landroid/content/Context;ILandroid/content/Intent;I)Landroid/app/PendingIntent;
                move-result-object v7

                new-instance v8, Landroid/app/RemoteAction;
                invoke-direct {v8, v1, v0, v0, v7}, Landroid/app/RemoteAction;-><init>(Landroid/graphics/drawable/Icon;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Landroid/app/PendingIntent;)V
                return-object v8
                """.trimIndent(),
            )
        },
    )

    // Method returning the 2 PiP actions (rewind 10s and fast-forward 10s) as an ArrayList.
    // Seek values are seconds: VLC's PlaybackService multiplies them by 1000.
    methods.add(
        ImmutableMethod(
            type,
            PIP_SEEK_ACTIONS,
            emptyList(),
            "Ljava/util/List;",
            AccessFlags.PRIVATE.value,
            emptySet(),
            null,
            ImmutableMethodImplementation(
                9,
                emptyList(),
                emptyList(),
                null,
            ),
        ).toMutable().apply {
            addInstructions(
                0,
                """
                new-instance v0, Ljava/util/ArrayList;
                const/4 v1, 0x2
                invoke-direct {v0, v1}, Ljava/util/ArrayList;-><init>(I)V

                const v1, $STRING_PLAYBACK_REWIND
                const v2, $DRAWABLE_IC_AUTO_REWIND_10
                const-wide/16 v4, -0xa
                invoke-direct {p0, v1, v2, v4, v5}, $VIDEO_PLAYER_ACTIVITY->buildPipSeekAction(IIJ)Landroid/app/RemoteAction;
                move-result-object v1
                invoke-virtual {v0, v1}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z

                const v1, $STRING_PLAYBACK_FORWARD
                const v2, $DRAWABLE_IC_AUTO_FORWARD_10
                const-wide/16 v4, 0xa
                invoke-direct {p0, v1, v2, v4, v5}, $VIDEO_PLAYER_ACTIVITY->buildPipSeekAction(IIJ)Landroid/app/RemoteAction;
                move-result-object v1
                invoke-virtual {v0, v1}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z

                return-object v0
                """.trimIndent(),
            )
        },
    )
}
