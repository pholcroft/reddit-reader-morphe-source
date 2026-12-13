package net.holcroft.morphe.reddit.reader

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.registersUsed
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.layout.commentlines.colorizeCommentIndentLinesPatch
import app.morphe.patches.reddit.misc.settings.settingsPatch
import app.morphe.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val BRIDGE = "Lnet/holcroft/reader/Reader;"
private const val PALETTE = "Lapp/morphe/extension/reddit/patches/ColorizeCommentIndentLinesPatch;"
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
    dependsOn(settingsPatch, colorizeCommentIndentLinesPatch)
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

        // Both Android Views and Compose use the same one-based Morphe palette.
        // The extension's unpatched bridge simply returns its second argument.
        mutableClassDefBy(BRIDGE).methods.single {
            it.name == "guideColor" && it.parameterTypes == listOf("I", "J") && it.returnType == "J"
        }.apply {
            check(getInstruction(0).opcode == Opcode.RETURN_WIDE)
            addInstructions(0, """
                invoke-static/range {p0 .. p2}, $PALETTE->getLineColor(IJ)J
                move-result-wide p1
            """)
        }

        // Native rich comments, placeholders and "more replies" share this draw modifier.
        // Change the base colour before Morphe applies the user's optional palette.
        mutableClassDefBy("Ldba;").methods.single {
            it.name == "a" && it.parameterTypes == listOf("I", "I", "I", "Li7c;", "Ljax;")
        }.apply {
            val color = implementation!!.instructions.withIndex().single {
                (it.value as? ReferenceInstruction)?.reference?.toString() == "Lc89;->o()J"
            }
            val result = getInstruction<OneRegisterInstruction>(color.index + 1)
            check(result.opcode == Opcode.MOVE_RESULT_WIDE)
            val reg = result.registerA
            addInstructions(color.index + 2, """
                invoke-static/range {v$reg .. v${reg + 1}}, $BRIDGE->guideBase(J)J
                move-result-wide v$reg
            """)
            addInstructions(0, """
                invoke-static/range {p0 .. p0}, $BRIDGE->guideDepth(I)I
                move-result p0
            """)
        }

        // 2640091 uses separate depth * 17dp expressions for the vertical rules,
        // highlighted branch and content inset. Preserve native RTL mirroring.
        for (type in listOf("Lcba;", "Lbba;", "Lek6;")) {
            val draw = type != "Lek6;"
            mutableClassDefBy(type).methods.single {
                if (draw) it.name == "invoke" && it.parameterTypes == listOf(OBJ)
                else it.name == "z" && it.parameterTypes == listOf("Ljax;", "I")
            }.apply {
                if (type == "Lcba;") {
                    val alpha = implementation!!.instructions.withIndex().single {
                        (it.value as? ReferenceInstruction)?.reference?.toString() ==
                            "$PALETTE->getLineAlpha(F)F"
                    }
                    val reg = alpha.value.registersUsed.first()
                    addInstructions(alpha.index, """
                        invoke-static/range {v$reg .. v$reg}, $BRIDGE->guideAlpha(F)F
                        move-result v$reg
                    """)
                }
                val step = implementation!!.instructions.withIndex().single {
                    it.value.opcode == Opcode.MUL_INT_LIT8 &&
                        (it.value as NarrowLiteralInstruction).narrowLiteral == 17
                }
                val conversion = getInstruction<OneRegisterInstruction>(step.index + 1)
                check(conversion.opcode == Opcode.INT_TO_FLOAT)
                val reg = conversion.registerA
                val hook = if (draw) "guidePosition" else "guideInset"
                addInstructions(step.index + 2, """
                    invoke-static/range {v$reg .. v$reg}, $BRIDGE->$hook(F)F
                    move-result v$reg
                """)
            }
        }

        // Native headers and rich bodies each add 16dp inside the depth inset.
        // Leave the independent footer action padding and all link handlers intact.
        for (header in listOf(true, false)) {
            val type = if (header) "Lfjm0;" else "Lcom/reddit/comments/elements/usercomment/composables/b;"
            mutableClassDefBy(type).methods.single {
                if (header) it.name == "e" && it.parameterTypes.getOrNull(1) == "Ljw9;"
                else it.name == "invoke" && it.parameterTypes == listOf(OBJ, OBJ)
            }.apply {
                val padding = implementation!!.instructions.withIndex().first {
                    val ref = (it.value as? ReferenceInstruction)?.reference?.toString()
                    ref == if (header) "Lkwn;->Y(Ljax;FFFF)Ljax;" else "Lkwn;->Z(Ljax;FFFFI)Ljax;"
                }
                val reg = padding.value.registersUsed[1]
                val margin = implementation!!.instructions.withIndex().single {
                    it.index in (padding.index - 12) until padding.index &&
                        it.value.opcode == Opcode.CONST_HIGH16 &&
                        (it.value as NarrowLiteralInstruction).narrowLiteral == 16f.toRawBits() &&
                        (it.value as OneRegisterInstruction).registerA == reg
                }
                addInstructions(margin.index + 1, """
                    invoke-static/range {v$reg .. v$reg}, $BRIDGE->commentMargin(F)F
                    move-result v$reg
                """)
            }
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
