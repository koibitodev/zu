package app.morphe.patches.zarchiver.termux

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.shared.misc.extension.extendWithLicensed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val NS = "http://schemas.android.com/apk/res/android"
private const val CLIENT = "Lapp/hxreborn/extension/zarchiver/termux/BridgeClient;"
private const val UI = "Lapp/hxreborn/extension/zarchiver/termux/BridgeUI;"
private val bridgePayload = patch {
    extendWithLicensed("extensions/hxreborn/zarchiver-termux-bridge.mpe")
}

@Suppress("unused")
val termuxIntegrationPatch = patch(
    name = "Termux integration",
    description = "Adds a single Termux virtual location with Home and Prefix and transactional file transfers through the authorized Termux provider.",
) {
    compatibleWith(AppCompatibilities.ZARCHIVER)
    dependsOn(bridgePayload)
    execute {
        document("AndroidManifest.xml").use { doc ->
            val queries = doc.getElementsByTagName("queries").item(0) as Element
            val packages = queries.getElementsByTagName("package")
            if ((0 until packages.length).none { (packages.item(it) as Element).getAttributeNS(NS, "name") == "com.termux" }) {
                val pkg = doc.createElement("package")
                pkg.setAttributeNS(NS, "android:name", "com.termux")
                queries.appendChild(pkg)
            }
        }
        val pathConstructor = mutableClassDefBy("Lg0/h;").methods.single {
            it.name == "<init>" && it.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/String;")
        }
        pathConstructor.addInstructions(1, """
            invoke-static {p0, p1}, $UI->restoreFavorite(Ljava/lang/Object;Ljava/lang/String;)Z
            move-result v0
            if-eqz v0, :stock
            return-void
        """, ExternalLabel("stock", pathConstructor.implementation!!.instructions[1]))
        val serialize = mutableClassDefBy("Lb0/e;").methods.single { it.name == "toString" }
        val raw = serialize.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { r -> r.definingClass == "Lg0/h;" && r.name == "r" } == true
        }
        serialize.replaceInstruction(raw.index, "invoke-static {v1}, $UI->serializePath(Ljava/lang/Object;)Ljava/lang/String;")
        val contextMenu = mutableClassDefBy("Lg0/g;").methods.single { it.name == "c" && it.parameterTypes.size == 6 }
        val empty = contextMenu.implementation!!.instructions.withIndex().single {
            it.value.getReference<MethodReference>()?.let { r -> r.definingClass == "Ljava/util/ArrayList;" && r.name == "isEmpty" } == true
        }
        contextMenu.addInstructions(empty.index, "invoke-static {v14, v3, v8, v15}, $UI->menu(Ljava/lang/Object;Ljava/util/List;Ljava/lang/Object;[I)V")
        val action = mutableClassDefBy("Lru/zdevs/zarchiver/a;").methods.single { it.name == "n" && it.parameterTypes.size == 3 }
        action.addInstructions(0, """
            move-object/from16 v0, p0
            move-object/from16 v1, p1
            move/from16 v2, p3
            invoke-static {v0, v1, v2}, $UI->action(Ljava/lang/Object;Landroid/app/Activity;I)Z
            move-result v0
            if-eqz v0, :stock
            return-void
        """, ExternalLabel("stock", action.implementation!!.instructions.first()))
        val connector = mutableClassDefBy("Lk0/c;")
        val discovery = connector.methods.single { it.name == "h" && it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Context;") }
        val ready = discovery.implementation!!.instructions.withIndex().single {
            it.value.getReference<FieldReference>()?.let { r -> r.definingClass == "Ljava/lang/Boolean;" && r.name == "TRUE" } == true
        }
        discovery.replaceInstruction(ready.index, "const-string v2, \"com.termux.filemanager\"")
        discovery.addInstructions(ready.index + 1, """
            invoke-static {p0, v2}, Lk0/c;->a(Landroid/content/ContentResolver;Ljava/lang/String;)Z
            move-result v3
            if-eqz v3, :done
            invoke-virtual {v1, v2}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
            :done
            sget-object p0, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
        """)
        val uri = connector.methods.single { it.name == "g" && it.returnType == "Landroid/net/Uri;" }
        val end = uri.implementation!!.instructions.withIndex().single { it.value.opcode == Opcode.RETURN_OBJECT }
        uri.addInstructions(end.index, """
            invoke-static {p0}, $CLIENT->normalize(Landroid/net/Uri;)Landroid/net/Uri;
            move-result-object p0
        """)
        val file = mutableClassDefBy("Lj0/b;")
        val exists = file.methods.single { it.name == "f" && it.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/String;") }
        exists.addInstructions(0, """
            invoke-static {p0, p1}, $CLIENT->existsPath(Ljava/lang/Object;Ljava/lang/String;)Z
            move-result p1
            return p1
        """)
        val output = file.methods.single { it.name == "x" && it.parameterTypes.map(CharSequence::toString) == listOf("J") }
        output.addInstructions(0, """
            iget-object v0, p0, Lg0/f;->a:Lg0/h;
            iget-object v1, v0, Lg0/h;->b:Ljava/lang/String;
            invoke-static {v1}, $CLIENT->ours(Ljava/lang/String;)Z
            move-result v1
            if-eqz v1, :stock
            invoke-static {v0}, Lk0/c;->e(Lg0/h;)Landroid/content/ContentProviderClient;
            move-result-object v1
            invoke-static {v0}, Lk0/c;->g(Lg0/h;)Landroid/net/Uri;
            move-result-object v0
            invoke-static {v1, v0, p1, p2}, $CLIENT->output(Landroid/content/ContentProviderClient;Landroid/net/Uri;J)Ljava/io/OutputStream;
            move-result-object v0
            return-object v0
        """, ExternalLabel("stock", output.implementation!!.instructions.first()))
        val openUri = mutableClassDefBy("Lu0/e;").methods.single {
            it.name == "b" && it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Context;", "Lg0/h;", "J", "Ljava/lang/String;")
        }
        openUri.addInstructions(0, """
            move-object/from16 v0, p1
            iget-object v1, v0, Lg0/h;->b:Ljava/lang/String;
            invoke-static {v1}, $CLIENT->ours(Ljava/lang/String;)Z
            move-result v1
            if-eqz v1, :stock
            iget-object v0, v0, Lg0/h;->c:Ljava/lang/String;
            invoke-static {v0}, $CLIENT->editorUri(Ljava/lang/String;)Landroid/net/Uri;
            move-result-object v0
            return-object v0
        """, ExternalLabel("stock", openUri.implementation!!.instructions.first()))
        val editor = mutableClassDefBy("Lru/zdevs/zarchiver/ZTextEditor\$s;").methods.single {
            it.name == "f" && it.returnType == "Lv0/a\$b;"
        }
        editor.addInstructions(0, """
            iget-object v0, p0, Lru/zdevs/zarchiver/ZTextEditor${'$'}s;->f:Landroid/net/Uri;
            invoke-static {v0}, $CLIENT->editorTarget(Landroid/net/Uri;)Z
            move-result v1
            if-eqz v1, :stock
            invoke-static {p0, v0}, $CLIENT->saveEditor(Ljava/lang/Object;Landroid/net/Uri;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Lv0/a${'$'}b;
            return-object v0
        """, ExternalLabel("stock", editor.implementation!!.instructions.first()))
        val copy = mutableClassDefBy("Lq0/b;").methods.single {
            it.name == "b" && it.parameterTypes.map(CharSequence::toString) == listOf("Lr0/a;", "Lg0/f;", "Lg0/f;", "Z")
        }
        copy.addInstructions(0, """
            move-object/from16 v0, p2
            iget-object v0, v0, Lg0/f;->a:Lg0/h;
            iget-object v1, v0, Lg0/h;->b:Ljava/lang/String;
            invoke-static {v1}, $CLIENT->ours(Ljava/lang/String;)Z
            move-result v1
            if-eqz v1, :stock
            invoke-static {v0}, Lk0/c;->e(Lg0/h;)Landroid/content/ContentProviderClient;
            move-result-object v1
            invoke-static {v0}, Lk0/c;->g(Lg0/h;)Landroid/net/Uri;
            move-result-object v0
            move-object/from16 v2, p1
            move-object/from16 v3, p0
            invoke-static {v1, v0, v2, v3}, $CLIENT->copy(Landroid/content/ContentProviderClient;Landroid/net/Uri;Ljava/lang/Object;Ljava/lang/Object;)Z
            move-result v0
            return v0
        """, ExternalLabel("stock", copy.implementation!!.instructions.first()))
    }
}
