import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun envValue(vararg names: String): String? =
    names.firstNotNullOfOrNull { name ->
        providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
            ?: System.getenv(name)?.takeIf { it.isNotBlank() }
    }

fun resolveKeystoreFile(rawPath: String?): File? {
    if (rawPath.isNullOrBlank()) return null
    val candidates = listOf(
        File(rawPath),
        rootProject.file(rawPath),
        file(rawPath)
    )
    return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 0L }
}

val rawKeystorePath: String? = envValue("ANDROID_KEYSTORE_FILE", "FITNOTES_KEYSTORE_FILE", "KEYSTORE_FILE")
val resolvedKeystoreFile: File? = resolveKeystoreFile(rawKeystorePath)
val keystorePassword: String? = envValue("ANDROID_KEYSTORE_PASSWORD", "FITNOTES_KEYSTORE_PASSWORD", "KEYSTORE_PASSWORD")
val keystoreAlias: String? = envValue("ANDROID_KEY_ALIAS", "FITNOTES_KEY_ALIAS", "KEY_ALIAS")
val keystoreKeyPassword: String? = envValue("ANDROID_KEY_PASSWORD", "FITNOTES_KEY_PASSWORD", "KEY_PASSWORD")

val hasValidReleaseKeystore: Boolean =
    resolvedKeystoreFile != null &&
        !keystorePassword.isNullOrBlank() &&
        !keystoreAlias.isNullOrBlank() &&
        !keystoreKeyPassword.isNullOrBlank()

android {
    namespace = "com.santhoshveer.fitnotes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.santhoshveer.fitnotes"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.3.2"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        if (hasValidReleaseKeystore) {
            create("release") {
                storeFile = resolvedKeystoreFile
                storePassword = keystorePassword
                keyAlias = keystoreAlias
                keyPassword = keystoreKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasValidReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = false
        warningsAsErrors = false
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/DEPENDENCIES",
                "/META-INF/*.kotlin_module",
                "/META-INF/versions/*/OSGI-INF/MANIFEST.MF",
                "/kotlin/**",
                "/DebugProbesKt.bin"
            )
        }
        jniLibs.keepDebugSymbols.add("**/libandroidx.graphics.path.so")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(project(":goldengate"))
    implementation(libs.rxjava2)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.profileinstaller)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
}
