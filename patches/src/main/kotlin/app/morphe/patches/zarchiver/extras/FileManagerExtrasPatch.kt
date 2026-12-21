package app.morphe.patches.zarchiver.extras

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.shared.misc.extension.zarchiverFileManagerExtrasExtensionPatch
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import org.w3c.dom.Element

private const val EXTRAS = "Lapp/hxreborn/extension/zarchiver/extras/FileManagerExtras;"
private const val ACTIVITY = "Landroid/app/Activity;"
private const val MENU = "Landroid/view/Menu;"
private object ExtrasResourceAnchor

private const val MAIN = "Lru/zdevs/zarchiver/ZArchiver;"

@Suppress("unused")
val fileManagerExtrasPatch = patch(
    name = "File manager extras",
    description = "Custom Shizuku discovery, configurable tap and long-press menus, Open in Termux, Open Editor and safe local Trash.",
) {
    compatibleWith(AppCompatibilities.ZARCHIVER)
    dependsOn(zarchiverFileManagerExtrasExtensionPatch)

    execute {
        // This version's obfuscated classes and registers are verified against 101035.
        val favorites = mutableClassDefBy("Ls0/a;").methods.single { it.name == "b" && it.parameterTypes.isEmpty() && it.returnType == "V" }
        val rootLabel = favorites.implementation!!.instructions.withIndex().single {
            it.value.getReference<StringReference>()?.string == "ROOT"
        }
        val rootAdd = favorites.implementation!!.instructions.withIndex().first {
            it.index > rootLabel.index && it.value.getReference<MethodReference>()?.let { ref ->
                ref.definingClass == "Ljava/util/ArrayList;" && ref.name == "add"
            } == true
        }
        favorites.replaceInstruction(rootAdd.index, "nop")

        val settings = mutableClassDefBy("Lru/zdevs/zarchiver/activity/SettingsDlg\$SettingsFragment;")
            .methods.single { it.name == "onActivityCreated" }
        settings.addInstructions(0, "invoke-static/range {p0 .. p0}, $EXTRAS->settings(Landroid/preference/PreferenceFragment;)V")

        val shizuku = mutableClassDefBy("Ln0/a;").methods.single { it.name == "g" && it.returnType == "Z" }
        // Handle Shizuku/Sui discovery at method entry, not before an existing branch target.
        // Preserve the stock SU and non-Shizuku branches; do not invent permission or binder state.
        shizuku.addInstructions(0, """
            const/4 v0, 0x2
            if-eq p0, v0, :manager
            const/4 v0, 0x3
            if-ne p0, v0, :stock
            :manager
            sget-boolean v0, Lru/zdevs/zarchiver/ZApp;->g:Z
            if-nez v0, :sui
            const/4 v0, 0x0
            invoke-static {v0}, Lru/zdevs/zarchiver/ZApp;->c(Landroid/content/Context;)Landroid/content/Context;
            move-result-object v0
            invoke-static {v0}, $EXTRAS->shizukuAvailable(Landroid/content/Context;)Z
            move-result v0
            return v0
            :sui
            const/4 v0, 0x1
            return v0
        """, ExternalLabel("stock", shizuku.implementation!!.instructions.first()))

        val context = mutableClassDefBy("Lg0/g;").methods.single { it.name == "c" && it.parameterTypes.size == 6 }
        val empty = context.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "Ljava/util/ArrayList;" && ref.name == "isEmpty" } == true
        }
        // v1 is dead here (the next instruction pair writes the isEmpty result into it).
        // p3 bit 0 distinguishes long press (3) from a single tap (2).
        context.addInstructions(empty.index, """
            move/from16 v1, p3
            invoke-static {v14, v3, v8, v15, v1}, $EXTRAS->contextMenu(Ljava/lang/Object;Ljava/util/List;Ljava/lang/Object;[II)V
        """)

        val action = mutableClassDefBy("Lru/zdevs/zarchiver/a;").methods.single { it.name == "n" && it.parameterTypes.size == 3 }
        // p0=controller, p1=activity, p3=action; use low scratch registers.
        action.addInstructions(0, """
            move-object/from16 v0, p0
            move-object/from16 v1, p1
            move/from16 v2, p3
            invoke-static {v0, v1, v2}, $EXTRAS->contextAction(Ljava/lang/Object;${ACTIVITY}I)Z
            move-result v0
            if-eqz v0, :stock
            return-void
        """, ExternalLabel("stock", action.implementation!!.instructions.first()))

        // Keep the actual access-state byte for native operations and menus. Re-evaluate
        // the visual colour on navigation even when two directories have the same state.
        val header = mutableClassDefBy("La0/c;").methods.single { it.name == "n" && it.parameterTypes.size == 1 && it.parameterTypes.first().toString() == "B" }
        header.replaceInstruction(2, "nop")
        val actionBar = header.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == ACTIVITY && ref.name == "getActionBar" } == true
        }
        header.addInstructions(actionBar.index + 2, """
            invoke-static {p0, p1}, $EXTRAS->headerAttribute(${ACTIVITY}I)I
            move-result p1
        """)

        // Resources are native 24dp VectorDrawables, using the app's control tint.
        for (name in listOf("ic_move_to_trash", "ic_open_editor", "ic_open_in_termux")) {
            val input = checkNotNull(ExtrasResourceAnchor::class.java.getResourceAsStream("/zarchiver/icons/$name.xml"))
            val output = resourceFile("res/drawable/$name.xml", false)
            output.parentFile.mkdirs()
            input.use { output.outputStream().use(it::copyTo) }
        }

        val main = mutableClassDefBy(MAIN)
        val createMenu = main.methods.single { it.name == "onCreateOptionsMenu" }
        val end = createMenu.implementation!!.instructions.withIndex().last {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "Lu0/b;" && ref.name == "e" } == true
        }
        // The last u0.b.e invoke is itself a branch target. Inserting AFTER its move-result
        // ensures all directory states execute the hook, before the native layout calculation.
        createMenu.addInstructions(end.index + 2, "invoke-static/range {p0 .. p1}, $EXTRAS->mainMenu($ACTIVITY$MENU)V")

        // Both regular and contextual menus ultimately dispatch through D(int).
        val dispatch = main.methods.single { it.name == "D" && it.parameterTypes.size == 1 && it.parameterTypes.first().toString() == "I" && it.returnType == "Z" }
        dispatch.addInstructions(0, """
            invoke-static/range {p0 .. p1}, $EXTRAS->menuAction(${ACTIVITY}I)Z
            move-result v0
            if-eqz v0, :stock
            const/4 v0, 0x1
            return v0
        """, ExternalLabel("stock", dispatch.implementation!!.instructions.first()))

        // The selection action-mode builds a different menu from onCreateOptionsMenu.
        val selection = mutableClassDefBy("Lru/zdevs/zarchiver/ZArchiver\$h;")
        val selectionCreate = selection.methods.single { it.name == "onCreateActionMode" }
        val selectionLayout = selectionCreate.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { r -> r.definingClass == "Lu0/b;" && r.name == "e" } == true
        }
        selectionCreate.addInstructions(selectionLayout.index + 2, "invoke-static {v0, p2}, $EXTRAS->mainMenu($ACTIVITY$MENU)V")
        val selectionPrepare = selection.methods.single { it.name == "onPrepareActionMode" }
        selectionPrepare.addInstructions(1, """
            iget-object p1, p0, Lru/zdevs/zarchiver/ZArchiver${'$'}h;->a:Lru/zdevs/zarchiver/ZArchiver;
            invoke-static {p1, p2}, $EXTRAS->opened($ACTIVITY$MENU)V
        """)

        val opened = main.methods.single { it.name == "onMenuOpened" }
        val stock = opened.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "La0/c;" && ref.name == "onMenuOpened" } == true
        }
        opened.addInstructions(stock.index + 2, """
            move-object/from16 v0, p0
            move-object/from16 v1, p2
            invoke-static {v0, v1}, $EXTRAS->opened($ACTIVITY$MENU)V
        """)

        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.getElementsByTagName("manifest").item(0) as Element
            val android = "http://schemas.android.com/apk/res/android"
            // Arbitrary user-provided manager package names cannot be declared as static queries.
            // Package visibility is used only to look up the selected manager.
            for (name in listOf("com.termux.permission.RUN_COMMAND", "android.permission.QUERY_ALL_PACKAGES")) {
                val permission = doc.createElement("uses-permission")
                permission.setAttributeNS(android, "android:name", name)
                manifest.insertBefore(permission, doc.getElementsByTagName("application").item(0))
            }
            val queries = doc.getElementsByTagName("queries").item(0) as Element
            val pkg = doc.createElement("package")
            pkg.setAttributeNS(android, "android:name", "com.termux")
            queries.appendChild(pkg)
        }
    }
}

