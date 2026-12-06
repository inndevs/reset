plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.schneidermayer.reset"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.schneidermayer.reset"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "0.4.1"
    }

    bundle {
        language { enableSplit = false }
    }

    val releaseStore = providers.environmentVariable("RESET_RELEASE_STORE").orNull
    val releasePassword = providers.environmentVariable("RESET_RELEASE_PASSWORD").orNull
    if (releaseStore != null && releasePassword != null) {
        signingConfigs.create("distribution") {
            storeFile = file(releaseStore)
            storePassword = releasePassword
            keyAlias = "reset"
            keyPassword = releasePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("distribution")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { jvmToolchain(17) }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.glance.appwidget)
    implementation(libs.work.runtime)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.compose.tooling)
}
