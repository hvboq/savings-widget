import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hvboq.savingswidget"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.hvboq.savingswidget"
        minSdk = 26
        targetSdk = 37
        val rawVersionCode = project.findProperty("versionCode")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        versionCode = if (rawVersionCode == null) {
            1
        } else {
            rawVersionCode.toIntOrNull()?.takeIf { it in 1..2_100_000_000 }
                ?: error("Invalid versionCode property: '$rawVersionCode' (must be in 1..2100000000)")
        }
        val rawVersionName = project.findProperty("versionName")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        versionName = if (rawVersionName == null) {
            "1.0.0"
        } else {
            require(
                rawVersionName.matches(Regex("^[0-9A-Za-z][0-9A-Za-z._+-]{0,63}$")) &&
                    !rawVersionName.contains(".."),
            ) {
                "Invalid versionName property (must be 1..64 chars starting with [0-9A-Za-z], allowed [0-9A-Za-z._+-], without '..')"
            }
            rawVersionName
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties().apply {
        if (keystorePropertiesFile.isFile) {
            keystorePropertiesFile.inputStream().use { load(it) }
        }
    }
    fun resolveSigningValue(propertyKey: String, envKey: String): String? =
        keystoreProperties.getProperty(propertyKey)?.trim()?.takeIf { it.isNotEmpty() }
            ?: System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }

    val storeFilePath = resolveSigningValue("storeFile", "ANDROID_KEYSTORE_FILE")
    val storePasswordValue = resolveSigningValue("storePassword", "ANDROID_KEYSTORE_PASSWORD")
    val keyAliasValue = resolveSigningValue("keyAlias", "ANDROID_KEY_ALIAS")
    val keyPasswordValue = resolveSigningValue("keyPassword", "ANDROID_KEY_PASSWORD")
    val hasReleaseKeystore = storeFilePath != null &&
        storePasswordValue != null &&
        keyAliasValue != null &&
        keyPasswordValue != null

    signingConfigs {
        if (hasReleaseKeystore) {
            val resolvedStoreFile = rootProject.file(storeFilePath!!)
            require(resolvedStoreFile.isFile) { "Release keystore file not found: $resolvedStoreFile" }
            create("release") {
                storeFile = resolvedStoreFile
                storePassword = storePasswordValue
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                signingConfig = null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging.resources {
        excludes += "/META-INF/AL2.0"
        excludes += "/META-INF/LGPL2.1"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.glance.appwidget.testing)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
