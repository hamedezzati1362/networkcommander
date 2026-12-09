plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "de.trainer.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.trainer.app"
        minSdk = 26          // Android 8.0: AudioTrack float PCM, TTS onRangeStart
        targetSdk = 36
        versionCode = 10
        versionName = "0.6.2"
        // only 64-bit ARM phones: keeps the APK small (sherpa-onnx ships native libs per ABI)
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        release {
            // shrinking: the APK was ~70 MB, almost all unused library code (too big to download reliably on the phone)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // personal use: signed with the debug key so the CI artifact installs directly
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    packaging {
        // GraalVM metadata of the Claude SDK (4.5 MB) is not used on Android
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/native-image/**") }
        jniLibs {
            // compressed in the APK (smaller download); only the JNI library and onnxruntime are needed by sherpa-onnx
            useLegacyPackaging = true
            excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))
    implementation(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.okhttp)
    implementation(libs.anthropic)
    implementation(libs.sherpa.onnx)
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
    // screenshots of real screens on the JVM (no emulator needed): ./gradlew :app:testDebugUnitTest -Pscreens
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    systemProperty("screens", (project.findProperty("screens") ?: "false").toString())
    systemProperty("audit", (project.findProperty("audit") ?: "false").toString())
    systemProperty("auditLesson", (project.findProperty("auditLesson") ?: "").toString())
    systemProperty("screensDir", layout.buildDirectory.dir("screens").get().asFile.absolutePath)
    if (project.findProperty("screens") == "true") systemProperty("roborazzi.test.record", "true")
    maxHeapSize = "3g"
}
