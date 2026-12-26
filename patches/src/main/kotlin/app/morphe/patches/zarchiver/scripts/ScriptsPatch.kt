package app.morphe.patches.zarchiver.scripts

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.util.getReference
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.shared.misc.extension.extendWithLicensed
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val HOOK = "Lapp/hxreborn/extension/zarchiver/scripts/ScriptHooks;"
private const val NS = "http://schemas.android.com/apk/res/android"
private object ScriptResources
private val scriptsPayload = patch {
    extendWithLicensed("extensions/hxreborn/zarchiver-scripts.mpe")
}

@Suppress("unused")
val scriptsPatch = patch(
    name = "Scripts",
    description = "QuickJS automation with per-script permissions, local directory triggers, editor and debug logs.",
) {
    compatibleWith(AppCompatibilities.ZARCHIVER)
    dependsOn(scriptsPayload)
    execute {
        // Copy native binaries as assets; the runtime selects the process ABI.
        for (name in listOf("arm64-v8a.so", "armeabi-v7a.so", "x86_64.so", "x86.so", "QUICKJS-LICENSE.txt")) {
            val source = checkNotNull(ScriptResources::class.java.getResourceAsStream("/zarchiver/scripts/native/$name")) {
                "Missing QuickJS resource: $name"
            }
            val target = resourceFile("assets/zu-scripts/$name", false)
            target.parentFile.mkdirs()
            source.use { input -> target.outputStream().use(input::copyTo) }
        }
        document("AndroidManifest.xml").use { doc ->
            val app = doc.getElementsByTagName("application").item(0) as Element
            val activity = doc.createElement("activity")
            activity.setAttributeNS(NS,"android:name","app.hxreborn.extension.zarchiver.scripts.ScriptActivity")
            activity.setAttributeNS(NS,"android:exported","false")
            activity.setAttributeNS(NS,"android:label","Scripts")
            app.appendChild(activity)
        }
        val settings = mutableClassDefBy("Lru/zdevs/zarchiver/activity/SettingsDlg\$SettingsFragment;")
            .methods.single { it.name == "onActivityCreated" }
        settings.addInstructions(0, "invoke-static/range {p0 .. p0}, $HOOK->settings(Landroid/preference/PreferenceFragment;)V")
        val main = mutableClassDefBy("Lru/zdevs/zarchiver/ZArchiver;")
        val createMenu = main.methods.single { it.name == "onCreateOptionsMenu" }
        val menuEnd = createMenu.implementation!!.instructions.withIndex().last {
            it.value.getReference<MethodReference>()?.let { ref -> ref.definingClass == "Lu0/b;" && ref.name == "e" } == true
        }
        createMenu.addInstructions(menuEnd.index + 2, """
            invoke-static/range {p0 .. p1}, $HOOK->menu(Landroid/app/Activity;Landroid/view/Menu;)V
            invoke-static/range {p0 .. p0}, $HOOK->changed(Landroid/app/Activity;)V
        """)
        val refresh = main.methods.single { it.name == "T" && it.parameterTypes.map(CharSequence::toString) == listOf("I","Z","Z","Z") }
        refresh.addInstructions(0, "invoke-static/range {p0 .. p0}, $HOOK->changed(Landroid/app/Activity;)V")
    }
}
