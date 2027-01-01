plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pl.suplewidget.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "pl.suplewidget.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 72
        versionName = "10.8"
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "true")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "false")
        }
    }

    val customKeystore = rootProject.file("keystore/suplewidget.jks")
    val ksPassword = System.getenv("KEYSTORE_PASSWORD") ?: "suplewidget123"
    val kAlias = System.getenv("KEY_ALIAS") ?: "suplekey"
    val kPassword = System.getenv("KEY_PASSWORD") ?: "suplewidget123"

    signingConfigs {
        if (customKeystore.exists()) {
            create("persistent") {
                storeFile = customKeystore
                storePassword = ksPassword
                keyAlias = kAlias
                keyPassword = kPassword
            }
        }
    }

    buildTypes {
        debug {
            if (customKeystore.exists()) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        release {
            isMinifyEnabled = false
            if (customKeystore.exists()) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
