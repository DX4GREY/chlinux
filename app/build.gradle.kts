import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        FileInputStream(keystorePropsFile).use { load(it) }
    }
}

val releaseStorePath = System.getenv("CHLINUX_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val releaseStorePass = System.getenv("CHLINUX_KEYSTORE_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = System.getenv("CHLINUX_KEY_ALIAS")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val releaseKeyPass = System.getenv("CHLINUX_KEY_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }

val hasReleaseKeystore = releaseStorePath != null &&
    file(releaseStorePath).exists() &&
    releaseStorePass != null &&
    releaseKeyAlias != null &&
    releaseKeyPass != null

val isTermuxHost = file("/data/data/com.termux/files/usr").exists()
val forcePrebuiltNative = project.findProperty("chlinux.usePrebuiltNative")
    ?.toString()
    ?.equals("true", ignoreCase = true) == true
val useNativeCmake = !isTermuxHost && !forcePrebuiltNative

android {
    namespace = "com.chlinux.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.chlinux.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "2.4.2"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        if (useNativeCmake) {
            externalNativeBuild {
                cmake {
                    cppFlags += listOf("-std=c++17")
                    arguments += listOf("-DANDROID_STL=c++_static")
                }
            }
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    if (useNativeCmake) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
    } else {
        sourceSets {
            getByName("main") {
                jniLibs.srcDir("prebuilt-jniLibs")
            }
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.activity:activity-compose:1.9.2")

    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Pure-Java XZ decompression & native Zstandard (zstd) support for .tar.xz / .tar.zst rootfs archives
    implementation("org.tukaani:xz:1.9")
    implementation("com.github.luben:zstd-jni:1.5.6-6@aar")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
