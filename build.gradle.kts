import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension

fun Project.payloadClassesTask() = extra.properties["payloadClassesTask"] as String? ?: "compileReleaseJavaWithJavac"

@Suppress("UNCHECKED_CAST")
fun Project.payloadClassesDirectory() = extra.properties["payloadClassesDir"] as Provider<Directory>?
    ?: provider { tasks.named(payloadClassesTask(), JavaCompile::class.java) }.flatMap { task -> task.flatMap { it.destinationDirectory } }

val extensionProjects = subprojects.filter { it.path.startsWith(":extensions:") }
extensionProjects.filter { it.layout.projectDirectory.file("library.gradle.kts").asFile.isFile }.forEach { library ->
    library.apply(plugin = "com.android.library")
    library.extensions.configure<LibraryExtension> {
        namespace = "app.hxreborn.extension." + library.name.replace("-", "")
        compileSdk = 36
        defaultConfig.minSdk = 23
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
    library.apply(from = library.layout.projectDirectory.file("library.gradle.kts"))
    library.extensions.configure<LibraryExtension> {
        if (buildFeatures.buildConfig == true) {
            buildTypes.getByName("debug").buildConfigField("String", "BUNDLE_VERSION", "\"debug\"")
            buildTypes.getByName("release").buildConfigField("String", "BUNDLE_VERSION", "\"${library.version}\"")
        }
    }
}

configure(extensionProjects) {
    configurations.matching {
        it.name == "debugRuntimeClasspath" || it.name == "releaseRuntimeClasspath"
    }.configureEach {
        exclude(group = "org.jetbrains.kotlin")
        exclude(group = "org.jetbrains", module = "annotations")
    }

    for (androidPlugin in listOf("com.android.application", "com.android.library")) {
        pluginManager.withPlugin(androidPlugin) {
            if (androidPlugin == "com.android.library") {
                val libraryDirectory = layout.projectDirectory.asFile
                val lists = libraryDirectory.listFiles().orEmpty().map { it.resolve("classes.list") }.filter { it.isFile }
                if (lists.isNotEmpty()) {
                    val unusedList = libraryDirectory.resolve("unused.list")
                    val compiledClasses = payloadClassesDirectory()
                    val checksUnlistedClasses = !extra.has("payloadClassesTask")
                    val projectPath = path
                    tasks.register("verifyPayloadClasses") {
                        description = "Fails when a payload class list names a missing class or a class sits in no list or in two"
                        dependsOn(payloadClassesTask())
                        inputs.dir(compiledClasses).withPathSensitivity(PathSensitivity.RELATIVE)
                        inputs.files(lists)
                        inputs.files(unusedList)
                        doLast {
                            val directory = compiledClasses.get().asFile
                            val compiled = directory.walkTopDown().filter { it.extension == "class" }
                                .map { it.relativeTo(directory).invariantSeparatorsPath.removeSuffix(".class") }.toSet()
                            val owners = mutableMapOf<String, MutableList<String>>()
                            lists.forEach { list ->
                                list.readLines().filter { it.isNotBlank() }.forEach { owners.getOrPut(it) { mutableListOf() }.add(list.parentFile.name) }
                            }
                            val missing = owners.keys.filter { it !in compiled }
                            val twice = owners.filterValues { it.size > 1 }
                            val unused = if (unusedList.isFile) unusedList.readLines().filter { it.isNotBlank() }.toSet() else emptySet()
                            val unlisted = if (checksUnlistedClasses) compiled - owners.keys - unused else emptySet()
                            val unusedAndListed = unused.intersect(owners.keys)
                            val missingUnused = unused - compiled
                            check(missing.isEmpty() && twice.isEmpty() && unlisted.isEmpty() && unusedAndListed.isEmpty() && missingUnused.isEmpty()) {
                                "Payload class lists of $projectPath disagree with the compiled classes: " +
                                    "listed but absent $missing, listed twice $twice, in no list $unlisted, " +
                                    "listed and unused $unusedAndListed, absent unused $missingUnused"
                            }
                        }
                    }
                }
            }

            val classList = layout.projectDirectory.file("classes.list").asFile
            if (androidPlugin == "com.android.application" && classList.isFile) {
                val library = checkNotNull(parent)
                val patterns = classList.readLines().filter { it.isNotBlank() }.map { "$it.class" }
                check(patterns.isNotEmpty()) { "No classes listed in $classList" }
                val classesDirectory = library.payloadClassesDirectory()
                val payloadClasses = tasks.register<Jar>("payloadClasses") {
                    archiveFileName.set("payload-classes.jar")
                    destinationDirectory.set(layout.buildDirectory.dir("payload"))
                    dependsOn("${library.path}:verifyPayloadClasses")
                    from(classesDirectory) {
                        include(patterns)
                    }
                }
                dependencies {
                    add("implementation", files(payloadClasses.flatMap { it.archiveFile }))
                    add("compileOnly", project(library.path))
                }
            }

            if (androidPlugin == "com.android.application") {
                extensions.configure<ApplicationExtension> {
                    sourceSets.getByName("main").manifest.srcFile(rootProject.file("config/extension/AndroidManifest.xml"))
                }
            }
        }
    }
}
