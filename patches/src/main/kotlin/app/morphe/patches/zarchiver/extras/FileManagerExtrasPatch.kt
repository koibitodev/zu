package app.morphe.patches.zarchiver.extras

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.shared.misc.extension.zarchiverFileManagerExtrasExtensionPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val EXTRAS = "Lapp/hxreborn/extension/zarchiver/extras/FileManagerExtras;"
private const val ACTIVITY = "Landroid/app/Activity;"
private const val MENU = "Landroid/view/Menu;"
private const val MAIN = "Lru/zdevs/zarchiver/ZArchiver;"

@Suppress("unused")
val fileManagerExtrasPatch = patch(
    name = "File manager extras",
    description = "Custom Shizuku manager package, configurable file and directory actions, Open in Termux and safe local Trash.",
) {
    compatibleWith(AppCompatibilities.ZARCHIVER)
    dependsOn(zarchiverFileManagerExtrasExtensionPatch)

    execute {
        // This version's obfuscated classes and registers are verified against 101035.
        val settings = mutableClassDefBy("Lru/zdevs/zarchiver/activity/SettingsDlg\$SettingsFragment;")
            .methods.single { it.name == "onActivityCreated" }
        settings.addInstructions(0, "invoke-static/range {p0 .. p0}, $EXTRAS->settings(Landroid/preference/PreferenceFragment;)V")


        val shizuku = mutableClassDefBy("Ln0/a;").methods.single { it.name == "g" && it.returnType == "Z" }
        val check = shizuku.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.name == "getPackageManager"
        }
        // v4 holds Context at this point; p0 is the package-name argument.
        shizuku.addInstructions(check.index, """
            invoke-static {v4}, $EXTRAS->packageName(Landroid/content/Context;)Ljava/lang/String;
            move-result-object p0
        """)
        val cache = shizuku.implementation!!.instructions.withIndex().first {
            val ref = it.value.getReference<FieldReference>()
            it.value.opcode == Opcode.SGET_BYTE && ref?.definingClass == "Ln0/e;" && ref.name == "k"
        }
        // Re-evaluate each check, including after changing the preference.
        shizuku.replaceInstruction(cache.index, "const/4 v${(cache.value as OneRegisterInstruction).registerA}, 0x0")

        val context = mutableClassDefBy("Lg0/g;").methods.single { it.name == "c" && it.parameterTypes.size == 6 }
        val empty = context.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "Ljava/util/ArrayList;" && ref.name == "isEmpty" } == true
        }
        context.addInstructions(empty.index, "invoke-static {v14, v3, v8, v15}, $EXTRAS->contextMenu(Ljava/lang/Object;Ljava/util/List;Ljava/lang/Object;[I)V")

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

        val main = mutableClassDefBy(MAIN)
        val createMenu = main.methods.single { it.name == "onCreateOptionsMenu" }
        val end = createMenu.implementation!!.instructions.withIndex().last {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "Lu0/b;" && ref.name == "e" } == true
        }
        createMenu.addInstructions(end.index, "invoke-static/range {p0 .. p1}, $EXTRAS->mainMenu($ACTIVITY$MENU)V")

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
            val permission = doc.createElement("uses-permission")
            permission.setAttributeNS(android, "android:name", "com.termux.permission.RUN_COMMAND")
            manifest.insertBefore(permission, doc.getElementsByTagName("application").item(0))
            val queries = doc.getElementsByTagName("queries").item(0) as Element
            val pkg = doc.createElement("package")
            pkg.setAttributeNS(android, "android:name", "com.termux")
            queries.appendChild(pkg)
        }
    }
}
