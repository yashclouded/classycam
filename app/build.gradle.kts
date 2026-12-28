plugins {
    id("com.android.application") version "9.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

android {
    namespace = "dev.classycam"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.classycam"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "0.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal sideloads must match the certificate of earlier installs.
            if (providers.gradleProperty("personalSigning").orNull == "true") {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "task" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("com.google.mediapipe:tasks-vision:0.10.35")
    val cameraX = "1.7.0"
    for (module in listOf("core", "camera2", "lifecycle", "view", "video")) {
        implementation("androidx.camera:camera-$module:$cameraX")
    }
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
