import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release signing is configured from keystore.properties (never committed) or
// from CI environment variables, so no secret lives in the repository.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

val releaseStoreFile = signingValue("storeFile", "MY_KHATHA_KEYSTORE")
val releaseStorePassword = signingValue("storePassword", "MY_KHATHA_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "MY_KHATHA_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "MY_KHATHA_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile != null &&
        releaseStorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null

android {
    namespace = "com.deva.mykhatha"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.deva.mykhatha"
        minSdk = 24
        targetSdk = 37
        versionCode = 3
        versionName = "2.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation(libs.junit)
    testImplementation("org.json:json:20231013")
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}