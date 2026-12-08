import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing is read from keystore.properties, then from the environment.
// Anything missing falls back to the debug key, so a fresh clone still builds
// an installable APK. CI always provides the release key for publishable builds.
val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingValue(key: String, variable: String): String? =
    signing.getProperty(key) ?: System.getenv(variable)

val storePath = signingValue("storeFile", "LINEAGEGS_KEYSTORE")
val storeSecret = signingValue("storePassword", "LINEAGEGS_KEYSTORE_PASSWORD")
val keyName = signingValue("keyAlias", "LINEAGEGS_KEY_ALIAS")
val keySecret = signingValue("keyPassword", "LINEAGEGS_KEY_PASSWORD")
val hasReleaseKey = storePath != null && storeSecret != null && keyName != null &&
        keySecret != null && file(storePath).exists()

if (!hasReleaseKey) {
    logger.warn("LineageGoogleSounds: no release keystore configured; release builds use the debug key")
}

android {
    namespace = "com.lineagegosounds.haptics"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.lineagegosounds.haptics"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(storePath!!)
                storePassword = storeSecret
                keyAlias = keyName
                keyPassword = keySecret
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs[if (hasReleaseKey) "release" else "debug"]
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    // Runtime implementation is provided by LSPosed/libxposed; keep this compile-only.
    compileOnly("io.github.libxposed:api:102.0.0")
}
