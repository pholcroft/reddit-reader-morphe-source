package net.holcroft.morphe.reddit.reader

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.registersUsed
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.misc.settings.settingsPatch
import app.morphe.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val BRIDGE = "Lnet/holcroft/reader/Reader;"
private const val OBJ = "Ljava/lang/Object;"

@Suppress("unused")
val rifViewsPatch = patch(
    name = "RIF views",
    description = "Adds opt-in RIF feed and comment views to Morphe settings. Uses Reddit's data and actions."
) {
    // The field layout and Compose ABI below are specific to 2640091.
    compatibleWith(COMPATIBILITY_REDDIT.excluding(
        *COMPATIBILITY_REDDIT.targets.mapNotNull { it.version }.filter { it != "2026.40.0" }.toTypedArray()
    ))
    dependsOn(settingsPatch)
    extendWith("extensions/reader.mpe")

    execute {
        // Request Reddit's thumbnail-bearing model without writing its stored choice.
        val mode = "Lcom/reddit/listing/common/ListingViewMode;"
        mutableClassDefBy("Lcom/reddit/listing/repository/a;").methods.single {
            it.name == "g" && it.parameterTypes.isEmpty() && it.returnType == mode
        }.apply {
            addInstructions(0, """
                invoke-static {}, $BRIDGE->feedEnabled()Z
                move-result t0
                if-eqz t0, :stock
                sget-object t0, $mode->CLASSIC:$mode
                return-object t0
            """, ExternalLabel("stock", getInstruction(0)))
        }

        val settings = mutableClassDefBy(
            "Lapp/morphe/extension/reddit/settings/preference/RedditPreferenceFragment;"
        ).methods.single { it.name == "initialize" }
        val setScreen = settings.implementation!!.instructions.withIndex().single {
            ((it.value as? ReferenceInstruction)?.reference as? MethodReference)?.name == "setPreferenceScreen"
        }
        settings.addInstructions(setScreen.index + 1,
            "invoke-static/range {p0 .. p0}, $BRIDGE->preferences(Landroid/preference/PreferenceFragment;)V")

        // FeedPostSection and PostPreviewSection both receive FeedContext and Composer.
        // Replace a whole item only when the adapter can bind it, before its first group.
        for ((type, marker) in listOf("Lq0j;" to "FeedPostSection(", "Lbp30;" to "PostPreviewSection(")) {
            val section = mutableClassDefBy(type)
            check(section.methods.single { it.name == "toString" }.implementation!!.instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString()?.startsWith(marker) == true
            }) { "Unexpected feed model in $type" }
            section.methods.single {
                it.name == "c" && it.parameterTypes == listOf("Ltri;", "Li7c;", "I") && it.returnType == "V"
            }.apply {
                addInstructions(0, """
                    invoke-static/range {p0 .. p2}, $BRIDGE->feed($OBJ$OBJ$OBJ)Z
                    move-result t0
                    if-eqz t0, :stock
                    return-void
                """, ExternalLabel("stock", getInstruction(0)))
            }
        }

        // Only the home bar's centre slot changes. Drawer, search callback,
        // account, tabs, insets and back navigation still belong to Reddit.
        mutableClassDefBy("Ls27;").methods.single {
            it.name == "d" && it.parameterTypes.firstOrNull() == "Ljax;" &&
                it.implementation!!.instructions.any { ins ->
                    (ins as? ReferenceInstruction)?.reference?.toString() == "main_top_app_bar_search"
                }
        }.apply {
            val slot = implementation!!.instructions.withIndex().single {
                (it.value as? ReferenceInstruction)?.reference?.toString() ==
                    "Lx1q0;->g(Lkotlin/jvm/functions/Function0;Ljax;Ljava/lang/String;ZZLi7c;I)V"
            }
            val args = slot.value.registersUsed
            addInstructions(slot.index, """
                move-object/from16 t0, v${args[0]}
                move-object/from16 t1, v${args[1]}
                move-object/from16 t2, v${args[5]}
                invoke-static {t0, t1, t2}, $BRIDGE->home($OBJ$OBJ$OBJ)Z
                move-result t0
                if-nez t0, :rendered
            """, ExternalLabel("rendered", getInstruction(slot.index + 1)))
            addInstructions(0, """
                invoke-static/range {p0 .. p0}, $BRIDGE->toolbar($OBJ)$OBJ
                move-result-object t0
                check-cast t0, Ljax;
                move-object/16 p0, t0
            """)
        }

        // Feed the thread bar's original colour and luminance calculation the
        // light-theme RIF primary colour. Keep its navigation and sort callbacks.
        mutableClassDefBy("Luv10;").methods.single {
            it.name == "d" && "Lxp20;" in it.parameterTypes && it.returnType == "V"
        }.apply {
            val color = implementation!!.instructions.withIndex().single {
                (it.value as? ReferenceInstruction)?.reference?.toString() == "Lxp20;->j:Ljava/lang/String;"
            }
            val register = (color.value as OneRegisterInstruction).registerA
            addInstructions(color.index + 1, """
                invoke-static/range {v$register .. v$register}, $BRIDGE->threadColor(Ljava/lang/String;)Ljava/lang/String;
                move-result-object v$register
            """)
        }

        // The thread mapper splits a PostUnitViewState into metadata, title,
        // media, rich text and actions. Pair the first two before that split.
        mutableClassDefBy("Lgp20;").methods.single {
            it.name == "a" && it.parameterTypes.firstOrNull() == "Lmf40;" && it.returnType == "Lzep;"
        }.addInstructions(0, "invoke-static/range {p1 .. p1}, $BRIDGE->rememberHeader($OBJ)V")

        // PostUnitMetadataElement takes props, modifier, composer and flags.
        mutableClassDefBy("Lnc40;").methods.single {
            it.name == "invoke" && it.parameterTypes == List(4) { OBJ }
        }.apply {
            addInstructions(0, """
                invoke-static/range {p0 .. p3}, $BRIDGE->header($OBJ$OBJ$OBJ$OBJ)Z
                move-result t0
                if-eqz t0, :stock
                sget-object t0, Lkotlin/Unit;->a:Lkotlin/Unit;
                return-object t0
            """, ExternalLabel("stock", getInstruction(0)))
        }
        mutableClassDefBy("Ljf40;").methods.single {
            it.name == "j" && it.parameterTypes == listOf("Lti20;", "Li7c;", "I")
        }.apply {
            addInstructions(0, """
                invoke-static/range {p0 .. p0}, $BRIDGE->titleIncluded($OBJ)Z
                move-result t0
                if-eqz t0, :stock
                return-void
            """, ExternalLabel("stock", getInstruction(0)))
        }

        // The user-comment content lambda captures UserCommentViewState and the
        // comment event sink. Its parent retains lazy-list keys and state handling.
        val comment = mutableClassDefBy("Lcom/reddit/comments/elements/usercomment/composables/a;")
        check(comment.fields.any { it.name == "a" && it.type == "Lmjm0;" } &&
              comment.fields.any { it.name == "e" && it.type == "Lcfa;" })
        comment.methods.single {
            it.name == "invoke" && it.parameterTypes == listOf(OBJ, OBJ) && it.returnType == OBJ
        }.apply {
            addInstructions(0, """
                invoke-static/range {p0 .. p1}, $BRIDGE->comment($OBJ$OBJ)Z
                move-result t0
                if-eqz t0, :stock
                sget-object t0, Lkotlin/Unit;->a:Lkotlin/Unit;
                return-object t0
            """, ExternalLabel("stock", getInstruction(0)))
        }
    }
}
