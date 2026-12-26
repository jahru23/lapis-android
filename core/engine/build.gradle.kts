import java.io.File
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

val lapisCoreAar = file("libs/lapis-core.aar")

// AGP 8 tidak mengizinkan dependency .aar lokal langsung di library module
// (bundleDebugAar gagal: "Direct local .aar file dependencies are not supported").
// Karena itu AAR diekstrak menjadi classes.jar + jniLibs sebelum kompilasi.
val unpackLapisCore = if (lapisCoreAar.exists()) {
    tasks.register("unpackLapisCoreAar") {
        val outDir = layout.buildDirectory.dir("unpackedLapisCore")
        inputs.file(lapisCoreAar)
        outputs.dir(outDir)
        doLast {
            val out = outDir.get().asFile
            out.deleteRecursively()
            out.mkdirs()
            ZipFile(lapisCoreAar).use { zip ->
                zip.getEntry("classes.jar")?.let { entry ->
                    val dst = File(out, "lapis-core-classes.jar")
                    zip.getInputStream(entry).use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                zip.entries().asSequence()
                    .filter { it.name.startsWith("jni/") && it.name.endsWith(".so") }
                    .forEach { entry ->
                        val rel = entry.name.removePrefix("jni/")
                        val dst = File(out, "jniLibs/$rel")
                        dst.parentFile.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            dst.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
            }
        }
    }
} else {
    null
}

android {
    namespace = "id.lapis.vpn.engine"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    if (unpackLapisCore != null) {
        sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("unpackedLapisCore/jniLibs"))
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
    if (unpackLapisCore != null) {
        implementation(
            files(layout.buildDirectory.file("unpackedLapisCore/lapis-core-classes.jar"))
                .builtBy(unpackLapisCore),
        )
    }
    testImplementation(libs.junit)
}

if (unpackLapisCore != null) {
    tasks.matching {
        it.name.startsWith("merge") && (it.name.contains("JniLibFolders") || it.name.contains("NativeLibs")) ||
            it.name.startsWith("pre") && it.name.endsWith("Build")
    }.configureEach {
        dependsOn(unpackLapisCore)
    }
}
