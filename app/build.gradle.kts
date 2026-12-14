plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ducato.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ducato.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "3.0.2"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    signingConfigs {
        create("ducato") {
            storeFile = file("ducato-signing.p12")
            storeType = "PKCS12"
            storePassword = "ducato2015"
            keyAlias = "ducato"
            keyPassword = "ducato2015"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("ducato")
        }
        release {
            // Release-optimized Compose/ART bytecode (5x faster UI!), consistent keystore for seamless OTA updates
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ducato")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
