plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "app.hush"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "app.hush"
        minSdk = 26
        targetSdk = 37
        versionCode = 8
        versionName = "3.2.1"
    }
    // Only the release workflow has the real key; everywhere else the debug key is enough.
    val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
        keyAlias = providers.environmentVariable("KEY_ALIAS").get()
        keyPassword = providers.environmentVariable("KEY_PASSWORD").get()
    }
    buildTypes {
        release {
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packaging {
        // Kotlin's own descriptions of itself, which nothing here reads.
        resources.excludes += listOf("kotlin/**", "META-INF/**", "DebugProbesKt.bin")
    }
}

dependencies {
    testImplementation(libs.junit)
}
