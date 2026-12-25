import java.net.URI
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.discipline.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.discipline.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

    implementation("com.airbnb.android:lottie:6.7.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.core:core-splashscreen:1.2.0")

    // CameraX: live preview + frame analysis
    val cameraXVersion = "1.4.2"
    implementation("androidx.camera:camera-core:$cameraXVersion")
    implementation("androidx.camera:camera-camera2:$cameraXVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
    implementation("androidx.camera:camera-view:$cameraXVersion")

    // On-device pose estimation (33 body landmarks)
    implementation("com.google.mediapipe:tasks-vision:latest.release")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// Download the official lightweight Pose Landmarker model once, before building.
val poseModel = layout.projectDirectory.file("src/main/assets/pose_landmarker_lite.task")
val downloadPoseModel by tasks.registering {
    outputs.file(poseModel)
    onlyIf { !poseModel.asFile.exists() }
    doLast {
        poseModel.asFile.parentFile.mkdirs()
        val modelUrl = URI("https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task").toURL()
        modelUrl.openStream().use { input ->
            poseModel.asFile.outputStream().use { output -> input.copyTo(output) }
        }
        logger.lifecycle("Downloaded MediaPipe Pose Landmarker model: ${poseModel.asFile.name}")
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadPoseModel)
}
