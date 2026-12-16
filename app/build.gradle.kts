plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.rovian.capture"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rovian.capture"
        minSdk = 29
        targetSdk = 35
        // Cloud builds number themselves so each new APK installs over the last one.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "0.1.$build"
    }

    // The cloud build signs with a key from GitHub secrets when one is set; otherwise it only checks the code.
    val keystorePath = System.getenv("CAPTURE_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) {
            create("capture") {
                storeFile = file(keystorePath)
                if (keystorePath.endsWith(".p12")) storeType = "pkcs12"
                storePassword = System.getenv("CAPTURE_KEY_PASSWORD")
                keyAlias = System.getenv("CAPTURE_KEY_ALIAS") ?: "capture"
                keyPassword = System.getenv("CAPTURE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystorePath != null) signingConfigs.getByName("capture") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    // The film (app/src/test/.../CaptureFilm.kt) renders the real screens with Robolectric.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "4g"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                // Robolectric fetches its Android jar at run time; use Google's Maven Central mirror (Central rate-limits CI).
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
                it.systemProperty("capture.film", if (project.hasProperty("film")) "1" else "0")
                it.systemProperty("capture.filmDir", rootProject.layout.buildDirectory.dir("film").get().asFile.absolutePath)
                it.systemProperty("capture.ffmpeg", (project.findProperty("ffmpeg") ?: "").toString())
                it.testLogging { showStandardStreams = true }
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // On-device subject cut-out for "Lift subject" (Google Play services downloads the model on first use).
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    // Only for recording the film on CI (not in the app).
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
}
