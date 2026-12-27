import com.isycat.cardstudio.gradle.COMPOSE
import com.isycat.cardstudio.gradle.SKIKO_RUNTIME
import com.isycat.cardstudio.gradle.cardTargets

// Draws a card: its frame, artwork, text and icons, from the asset pack, at any size. The editor's preview and the
// exported layers are both drawn here, so what's seen is what's printed. The tools that prepare the asset pack run on
// the JVM (jvmMain).
plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.isycat.cardstudio.publish")
}

group = "com.isycat.cardstudio.riftbound"

cardTargets()

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":model"))
            api("com.isycat.compose:ui:$COMPOSE")
            implementation("com.charleskorn.kaml:kaml:0.104.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            runtimeOnly(SKIKO_RUNTIME)
        }
        jvmTest.get().resources.srcDir("../model/src/jvmTest/resources")
    }
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform { excludeTags("samples") }
    maxHeapSize = "2g"
}

val desktopTests = kotlin.jvm().compilations.getByName("test")

val samples by tasks.registering(Test::class) {
    description = "Draws the sample cards to build/samples"
    group = "verification"
    testClassesDirs = desktopTests.output.classesDirs
    classpath = files(desktopTests.output.allOutputs, desktopTests.runtimeDependencyFiles)
    useJUnitPlatform { includeTags("samples") }
    systemProperty(
        "riftbound.samplesDir",
        (findProperty("samplesDir") as String?)?.let(::file)?.absolutePath ?: rootProject.file("samples").absolutePath,
    )
    systemProperty("riftbound.samplesOut", layout.buildDirectory.dir("samples").get().asFile.absolutePath)
    // The official gallery's data, its card pictures and the codes to draw from it: see SampleRenders.renderGallery.
    listOf("gallery", "scans", "codes").forEach { key -> findProperty(key)?.let { systemProperty("riftbound.$key", it.toString()) } }
    maxHeapSize = "3g"
    testLogging { showStandardStreams = true }
    outputs.upToDateWhen { false }
}
