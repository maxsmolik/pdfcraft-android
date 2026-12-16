import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The Rust half of the app: this Gradle project is the android/ folder of the `pdfcraft-android`
// crate (apps/pdfcraft-android), which sits in the PdfCraft cargo workspace two folders up.
val cargoWorkspaceDir: File = rootDir.parentFile.parentFile.parentFile
val rustAbis: List<String> =
    providers.gradleProperty("pdfcraft.abis").getOrElse("arm64-v8a,x86_64").split(',').map { it.trim() }.filter { it.isNotEmpty() }
val minApi = 29

// SMCode versioning: versionName = pdfcraft.appVersion (marketing, e.g. 1.0; manual only);
// engine semver stays in pdfcraft.version / Rust engineVersion(); About shows Version, Build, Engine separately.
// versionCode = androidBuild * 10 + abiDigit (armeabi-v7a 1, arm64-v8a 2, x86_64 3; 0 for multi-ABI).
// pdfcraft.androidBuild auto-increments on assemble*/bundle*/install* (debug and release)
// unless -Ppdfcraft.skipBuildBump=true or -Ppdfcraft.androidBuild=N is set on the CLI.
fun isAppPackageTask(): Boolean {
    val names = gradle.startParameter.taskNames.map { it.substringAfterLast(':').lowercase() }
    return names.any { n ->
        n.startsWith("assemble") || n.startsWith("bundle") || n.startsWith("install")
    }
}

val pdfcraftVersion: String = providers.gradleProperty("pdfcraft.version").get()
val appMarketingVersion: String = providers.gradleProperty("pdfcraft.appVersion").get()
val androidBuild: Int = run {
    val fromCli = gradle.startParameter.projectProperties["pdfcraft.androidBuild"]
    val current = (fromCli ?: providers.gradleProperty("pdfcraft.androidBuild").orNull)
        ?.toIntOrNull()
        ?: error("pdfcraft.androidBuild missing (set in gradle.properties)")
    require(current in 1..1_000_000_000) { "pdfcraft.androidBuild must be a positive integer" }
    val skip = providers.gradleProperty("pdfcraft.skipBuildBump").orNull == "true" || fromCli != null
    if (isAppPackageTask() && !skip) {
        val next = current + 1
        require(next <= 1_000_000_000) { "pdfcraft.androidBuild overflow" }
        val props = rootProject.file("gradle.properties")
        val text = props.readText()
        val updated = Regex("""(?m)^pdfcraft\.androidBuild=.*$""").replace(text, "pdfcraft.androidBuild=$next")
        require(updated != text) { "gradle.properties has no pdfcraft.androidBuild= line to bump" }
        props.writeText(updated)
        logger.lifecycle("pdfcraft.androidBuild: $current → $next (auto-bump)")
        next
    } else {
        current
    }
}

val appVersion: String = appMarketingVersion
val appVersionCode: Int = androidBuild * 10 + when (rustAbis.singleOrNull()) {
    "armeabi-v7a" -> 1
    "arm64-v8a" -> 2
    "x86_64" -> 3
    else -> 0
}

// Release signing: env (CI) overrides gitignored local.properties (pdfcraft.keystore*).
// Without a keystore a release build uses the debug key; -Ppdfcraft.unsigned=true skips signing.
val localProperties = Properties().also { props ->
    val f = rootProject.file("local.properties")
    if (f.isFile) f.reader().use { props.load(it) }
}
fun signingProp(env: String, prop: String): String? =
    providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(prop)?.takeIf { it.isNotBlank() }

val releaseKeystore: String? = signingProp("PDFCRAFT_KEYSTORE", "pdfcraft.keystore")
val unsignedRelease: Boolean = providers.gradleProperty("pdfcraft.unsigned").orNull == "true"

/** rustup's `cargo` (Android Studio may not see rustup's PATH), else `cargo` from PATH; `CARGO` overrides. */
val cargoExecutable: String = run {
    val exe = if (System.getProperty("os.name").lowercase().startsWith("windows")) "cargo.exe" else "cargo"
    val rustup = File(System.getProperty("user.home"), ".cargo/bin/$exe")
    providers.environmentVariable("CARGO").orNull ?: if (rustup.isFile) rustup.absolutePath else exe
}

/** Builds `libpdfcraft_android.so` (release profile) for each ABI with cargo-ndk. */
abstract class CargoNdkBuild : DefaultTask() {
    @get:Inject abstract val execOperations: ExecOperations
    @get:Input abstract val cargo: Property<String>
    @get:Input abstract val workspaceDir: Property<String>
    @get:Input abstract val ndkDir: Property<String>
    @get:Input abstract val abis: ListProperty<String>
    @get:Input abstract val apiLevel: Property<Int>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val targets = abis.get().flatMap { listOf("-t", it) }
        val out = outputDir.get().asFile.absolutePath
        // Reproducible: the library mustn't hold the paths it was built in (panic locations name
        // source files), so the same commit builds byte-identical here, on CI and on F-Droid's
        // build server. Encoded flags (0x1f-separated) survive spaces in the paths.
        val cargoHome = System.getenv("CARGO_HOME")?.takeIf { it.isNotBlank() } ?: File(System.getProperty("user.home"), ".cargo").absolutePath
        val remap = listOf(
            "--remap-path-prefix=${File(workspaceDir.get()).absolutePath}=/pdfcraft",
            "--remap-path-prefix=$cargoHome=/cargo",
        )
        execOperations.exec {
            workingDir(workspaceDir.get())
            environment("ANDROID_NDK_HOME", ndkDir.get())
            environment("CARGO_ENCODED_RUSTFLAGS", remap.joinToString("\u001f"))
            commandLine(
                listOf(cargo.get(), "ndk") + targets +
                    listOf("--platform", apiLevel.get().toString(), "-o", out, "build", "--release", "--locked", "-p", "pdfcraft-android", "--lib"),
            )
        }
        // cargo-ndk copies every shared library cargo left behind (dylib builds of a few
        // dependencies); the app's library links them statically, so only it ships
        File(out).walk().filter { it.isFile && it.name != "libpdfcraft_android.so" }.forEach { it.delete() }
    }
}

/** Generates the Kotlin bindings from the library cargo built (UniFFI library mode). */
abstract class UniffiBindgen : DefaultTask() {
    @get:Inject abstract val execOperations: ExecOperations
    @get:Input abstract val cargo: Property<String>
    @get:Input abstract val workspaceDir: Property<String>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val library: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        execOperations.exec {
            workingDir(workspaceDir.get())
            commandLine(
                cargo.get(), "run", "--quiet", "--locked", "-p", "pdfcraft-android-bindgen", "--",
                "generate", library.get().asFile.absolutePath, "--language", "kotlin", "--out-dir", out.absolutePath, "--no-format",
            )
        }
    }
}

/**
 * Files from PdfCraft's `assets/` (and `vendor/`) the app ships, copied at build time rather than
 * duplicated: its app icon, its UI font Inter (OFL), and the licences of what the library bundles
 * (fonts, icons). [targets] maps each file name to its path in the generated resource (or asset)
 * folder.
 */
abstract class PdfcraftAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val files: ConfigurableFileCollection
    /** Destination path under [outputDir], keyed by source absolute path (preferred) or file name. */
    @get:Input abstract val targets: MapProperty<String, String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val map = targets.get()
        for (file in files) {
            val target = map[file.absolutePath] ?: map[file.name] ?: continue
            val dest = File(out, target)
            dest.parentFile.mkdirs()
            val bytes = file.readBytes()
            // Upstream FOXIT notice is UTF-16LE; rewrite text licences as UTF-8 so assets stay readable.
            val utf16Le = bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()
            val utf16Be = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
            val asText = !target.substringAfterLast('/').contains('.') ||
                target.endsWith(".txt", ignoreCase = true) ||
                target.substringAfterLast('/') in setOf("LICENSE-MIT", "LICENSE-APACHE", "NOTICE", "LICENSE_FOXIT")
            if (asText && (utf16Le || utf16Be)) {
                val charset = if (utf16Le) Charsets.UTF_16LE else Charsets.UTF_16BE
                val text = String(bytes, charset).removePrefix("\uFEFF")
                dest.writeText(text, Charsets.UTF_8)
            } else {
                dest.writeBytes(bytes)
            }
        }
    }
}

/**
 * PdfCraft's UI icons (Lucide, ISC: assets/icons, each listed in ATTRIBUTION.toml) as Compose
 * path data, generated at build time rather than copied: `LucideIcons.ArrowLeft` and so on, one
 * per SVG. Lucide draws with strokes only, from paths, circles, ellipses, rects, lines and
 * polylines, which this turns into SVG path strings.
 */
abstract class LucideIconsTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val iconsDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val pkg = File(out, "io/github/artcraftandroid/pdfcraft/ui").apply { mkdirs() }
        val attr = Regex("""([\w-]+)="([^"]*)"""")
        val element = Regex("""<(path|circle|ellipse|rect|line|polyline|polygon)\b([^>]*)/?>""")
        fun n(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else v.toString()
        val sb = StringBuilder()
        sb.appendLine("// Generated by app/build.gradle.kts (LucideIconsTask) from assets/icons: do not edit.")
        sb.appendLine("package io.github.artcraftandroid.pdfcraft.ui\n")
        sb.appendLine("import androidx.compose.ui.graphics.vector.ImageVector\n")
        sb.appendLine("/** Lucide icons (ISC, Lucide Contributors; assets/icons/LICENSE-lucide.txt). */")
        sb.appendLine("object LucideIcons {")
        val files = iconsDir.get().asFile.listFiles { f -> f.extension == "svg" }.orEmpty().sortedBy { it.name }
        for (f in files) {
            val paths = mutableListOf<String>()
            for (m in element.findAll(f.readText())) {
                val a = attr.findAll(m.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] }
                fun d(k: String) = a[k]?.toDoubleOrNull() ?: 0.0
                when (m.groupValues[1]) {
                    "path" -> a["d"]?.let(paths::add)
                    "circle", "ellipse" -> {
                        val rx = if (m.groupValues[1] == "circle") d("r") else d("rx")
                        val ry = if (m.groupValues[1] == "circle") d("r") else d("ry")
                        val cx = d("cx"); val cy = d("cy")
                        paths += "M${n(cx - rx)} ${n(cy)}a${n(rx)} ${n(ry)} 0 1 0 ${n(2 * rx)} 0a${n(rx)} ${n(ry)} 0 1 0 ${n(-2 * rx)} 0"
                    }
                    "rect" -> {
                        val x = d("x"); val y = d("y"); val w = d("width"); val h = d("height")
                        val rx = minOf(a["rx"]?.toDoubleOrNull() ?: a["ry"]?.toDoubleOrNull() ?: 0.0, w / 2)
                        val ry = minOf(a["ry"]?.toDoubleOrNull() ?: rx, h / 2)
                        paths += if (rx <= 0.0) "M${n(x)} ${n(y)}h${n(w)}v${n(h)}h${n(-w)}Z" else
                            "M${n(x + rx)} ${n(y)}H${n(x + w - rx)}A${n(rx)} ${n(ry)} 0 0 1 ${n(x + w)} ${n(y + ry)}V${n(y + h - ry)}" +
                                "A${n(rx)} ${n(ry)} 0 0 1 ${n(x + w - rx)} ${n(y + h)}H${n(x + rx)}A${n(rx)} ${n(ry)} 0 0 1 ${n(x)} ${n(y + h - ry)}" +
                                "V${n(y + ry)}A${n(rx)} ${n(ry)} 0 0 1 ${n(x + rx)} ${n(y)}Z"
                    }
                    "line" -> paths += "M${n(d("x1"))} ${n(d("y1"))}L${n(d("x2"))} ${n(d("y2"))}"
                    "polyline", "polygon" -> {
                        val pts = (a["points"] ?: "").trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
                        if (pts.size >= 4) {
                            val s = StringBuilder("M${pts[0]} ${pts[1]}")
                            for (i in 2 until pts.size - 1 step 2) s.append("L${pts[i]} ${pts[i + 1]}")
                            if (m.groupValues[1] == "polygon") s.append("Z")
                            paths += s.toString()
                        }
                    }
                }
            }
            if (paths.isEmpty()) continue
            val id = f.nameWithoutExtension.split('-').joinToString("") { p -> p.replaceFirstChar { it.uppercase() } }
            val list = paths.joinToString(", ") { "\"" + it.replace("\"", "") + "\"" }
            sb.appendLine("    val $id: ImageVector by lazy { lucide(\"${f.nameWithoutExtension}\", $list) }")
        }
        sb.appendLine("}")
        File(pkg, "LucideIcons.kt").writeText(sb.toString())
    }
}

/**
 * The text-recognition models (`cargo xtask models` fetches them into assets/models, listed in
 * ATTRIBUTION.toml), copied into the app's assets when they are there. Without them the app still
 * builds; Recognize text then says it isn't installed.
 */
abstract class OcrModels : DefaultTask() {
    @get:Internal abstract val modelsDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = File(outputDir.get().asFile, "models")
        out.deleteRecursively()
        val src = modelsDir.get().asFile
        val files = src.listFiles { f -> f.isFile }.orEmpty()
        if (files.none { it.extension == "rten" }) return
        out.mkdirs()
        for (f in files) f.copyTo(File(out, f.name), overwrite = true)
    }
}

android {
    namespace = "io.github.artcraftandroid.pdfcraft"
    compileSdk = 37
    ndkVersion = "29.0.14206865"

    defaultConfig {
        // Play/store id; Kotlin package stays io.github.artcraftandroid.pdfcraft.
        applicationId = "com.smcode.papiroform"
        minSdk = minApi
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("int", "ANDROID_BUILD", "$androidBuild")
        buildConfigField("String", "ENGINE_VERSION", "\"$pdfcraftVersion\"")
        ndk { abiFilters.addAll(rustAbis) }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = signingProp("PDFCRAFT_KEYSTORE_PASSWORD", "pdfcraft.keystorePassword")
                keyAlias = signingProp("PDFCRAFT_KEY_ALIAS", "pdfcraft.keyAlias")
                keyPassword = signingProp("PDFCRAFT_KEY_PASSWORD", "pdfcraft.keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // the pseudo-languages (English with accents, mirrored text) show any text not yet in strings.xml
            isPseudoLocalesEnabled = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (unsignedRelease) null else signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // reproducible builds: no record of the checkout in the APK
            vcsInfo { include = false }
        }
    }
    // reproducible builds: no dependency metadata signing block (F-Droid's check rejects it)
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // the languages in res/values-* go into the manifest, so Android 13+ offers them under
    // App languages in the system settings (res/resources.properties names the default)
    androidResources {
        generateLocaleConfig = true
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val cargoBuild = tasks.register<CargoNdkBuild>("cargoBuild$name") {
            group = "rust"
            description = "Builds libpdfcraft_android.so for $rustAbis"
            cargo.set(cargoExecutable)
            workspaceDir.set(cargoWorkspaceDir.absolutePath)
            ndkDir.set(androidComponents.sdkComponents.ndkDirectory.map { it.asFile.absolutePath })
            abis.set(rustAbis)
            apiLevel.set(minApi)
            // cargo knows what changed
            outputs.upToDateWhen { false }
        }
        val bindgen = tasks.register<UniffiBindgen>("uniffiBindgen$name") {
            group = "rust"
            description = "Generates the Kotlin bindings of libpdfcraft_android.so"
            cargo.set(cargoExecutable)
            workspaceDir.set(cargoWorkspaceDir.absolutePath)
            library.set(cargoBuild.flatMap { it.outputDir.file("${rustAbis.first()}/libpdfcraft_android.so") })
        }
        val assetsDir = File(cargoWorkspaceDir, "assets")
        val res = tasks.register<PdfcraftAssets>("pdfcraftResources$name") {
            // Launcher tile is committed under res/drawable-nodpi (Max's Smcode icon), not
            // the upstream PdfCraft lion from assets/app-icon.
            val map = mapOf(
                "fonts/Inter-Regular.ttf" to "font/inter_regular.ttf",
                "fonts/Inter-Medium.ttf" to "font/inter_medium.ttf",
                "fonts/Inter-SemiBold.ttf" to "font/inter_semibold.ttf",
            )
            files.from(map.keys.map { File(assetsDir, it) })
            targets.set(map.mapKeys { (k, _) -> k.substringAfterLast('/') })
        }
        val licences = tasks.register<PdfcraftAssets>("pdfcraftLicences$name") {
            // About ▸ Open-source licences: root dual-licence + NOTICE, ICU/hayro notices from the
            // engine tree, plus fonts/icons/OCR/UniFFI texts. Adobe CMaps also ships as a plain
            // asset under app/src/main/assets/licences.
            val pairs = listOf(
                File(cargoWorkspaceDir, "LICENSE-MIT") to "licences/LICENSE-MIT.txt",
                File(cargoWorkspaceDir, "LICENSE-APACHE") to "licences/LICENSE-APACHE.txt",
                File(cargoWorkspaceDir, "NOTICE") to "licences/NOTICE.txt",
                File(cargoWorkspaceDir, "licenses/ICU4X-LICENSE.txt") to "licences/ICU4X-LICENSE.txt",
                File(cargoWorkspaceDir, "licenses/pdf-backend/hayro/LICENSE-MIT") to "licences/hayro-LICENSE-MIT.txt",
                File(cargoWorkspaceDir, "licenses/pdf-backend/hayro/LICENSE-APACHE") to "licences/hayro-LICENSE-APACHE.txt",
                File(cargoWorkspaceDir, "licenses/pdf-backend/hayro-interpret/assets/CGATS_LICENSE.txt") to "licences/CGATS_LICENSE.txt",
                File(assetsDir, "licenses/MPL-2.0.txt") to "licences/MPL-2.0.txt",
                File(assetsDir, "licenses/CC-BY-SA-4.0.txt") to "licences/CC-BY-SA-4.0.txt",
                File(assetsDir, "fonts/OFL-Inter.txt") to "licences/OFL-Inter.txt",
                File(assetsDir, "icons/LICENSE-lucide.txt") to "licences/LICENSE-lucide.txt",
                File(assetsDir, "fonts/OFL-DancingScript.txt") to "licences/OFL-DancingScript.txt",
                File(assetsDir, "licenses/hayro-interpret/LICENSE_FOXIT") to "licences/LICENSE-foxit.txt",
            )
            files.from(pairs.map { it.first })
            targets.set(pairs.associate { (src, dest) -> src.absolutePath to dest })
        }
        val icons = tasks.register<LucideIconsTask>("lucideIcons$name") {
            iconsDir.set(File(assetsDir, "icons"))
        }
        variant.sources.java?.addGeneratedSourceDirectory(icons, LucideIconsTask::outputDir)
        val models = tasks.register<OcrModels>("ocrModels$name") {
            modelsDir.set(File(assetsDir, "models"))
            outputs.upToDateWhen { false }
        }
        variant.sources.assets?.addGeneratedSourceDirectory(models, OcrModels::outputDir)
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoBuild, CargoNdkBuild::outputDir)
        variant.sources.java?.addGeneratedSourceDirectory(bindgen, UniffiBindgen::outputDir)
        variant.sources.res?.addGeneratedSourceDirectory(res, PdfcraftAssets::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(licences, PdfcraftAssets::outputDir)
    }
}

// reproducible builds: no baseline profile in the APK (its bytes vary from one build to the next)
tasks.configureEach {
    if (name.contains("ArtProfile")) enabled = false
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.exifinterface)
    implementation(libs.jna) { artifact { type = "aar" } }
    testImplementation(libs.junit)
}
