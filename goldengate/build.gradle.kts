import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
}

abstract class SyncGoldenGateKotlinTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @TaskAction
    fun syncSources() {
        fileSystemOperations.sync {
            from(inputDir)
            exclude("com/fitbit/goldengate/bindings/stack/Stack.kt")
            into(outputDir)
        }

        outputDir.get().asFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val original = file.readText(Charsets.UTF_8)
                var updated = original
                    .replace(".toUpperCase()", ".uppercase(java.util.Locale.ROOT)")
                    .replace(".toLowerCase()", ".lowercase(java.util.Locale.ROOT)")
                    .replace(".toUpperCase(Locale.", ".uppercase(Locale.")
                    .replace(".toLowerCase(Locale.", ".lowercase(Locale.")
                if (updated != original) {
                    file.writeText(updated, Charsets.UTF_8)
                }
            }
    }
}

val upstreamKotlinDir = rootProject.layout.projectDirectory.dir(
    "third_party/golden-gate/platform/android/goldengate/GoldenGateBindings/src/main/kotlin"
)

android {
    namespace = "com.fitbit.goldengate.bindings"
    compileSdk = 36
    ndkVersion = "27.2.12479018"

    defaultConfig {
        minSdk = 26
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    sourceSets {
        named("main") {
            kotlin.directories.add("src/main/kotlin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents {
    onVariants { variant ->
        val suffix = variant.name.replaceFirstChar { it.uppercase() }
        val syncTask = tasks.register<SyncGoldenGateKotlinTask>("syncGoldenGateKotlin$suffix") {
            inputDir.set(upstreamKotlinDir)
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(
            syncTask,
            SyncGoldenGateKotlinTask::outputDir
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.annotation)
    implementation(libs.rxjava2)
    implementation(libs.rxandroid2)
    implementation(libs.okhttp)
    implementation(libs.timber)
}
