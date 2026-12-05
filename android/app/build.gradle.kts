plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.alsalmi.tafaul"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.alsalmi.tafaul2"
        minSdk = 26
        targetSdk = 35
        versionCode = 69
        versionName = "5.3.0"
        resourceConfigurations += listOf("ar", "en", "zh", "hi", "es", "fr", "bn", "pt", "ru", "in", "ur", "b+ckb", "b+kmr")
    }
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("TAFAUL_KS_FILE") ?: "tafaul-android.keystore")
            storePassword = System.getenv("TAFAUL_KS_PASS") ?: ""
            keyAlias = "tafaul"
            keyPassword = System.getenv("TAFAUL_KS_PASS") ?: ""
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/META-INF/*.kotlin_module", "kotlin/**", "DebugProbesKt.bin") }
    }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "1536m"; it.jvmArgs("-Xss4m"); it.systemProperty("shots.dir", System.getProperty("shots.dir") ?: "build/shots"); System.getProperty("tsb.seg")?.let { v -> it.systemProperty("tsb.seg", v) }; System.getProperty("asma.seg")?.let { v -> it.systemProperty("asma.seg", v) }; System.getProperty("asma.frames")?.let { v -> it.systemProperty("asma.frames", v) }; for (k in listOf("v62.seg", "v62.frames", "v62.dur", "t51.seg", "t51.frames", "tour.only")) System.getProperty(k)?.let { v -> it.systemProperty(k, v) } } } }
    androidResources { noCompress += listOf("webm", "gz") }   // v4.9.6-adhan: openRawResourceFd needs the adhan files stored
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.batoulapps.adhan:adhan:1.2.1")
    // v5.4: story video export (looping scene + ayah cards + mixed audio → MP4)
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.work:work-testing:2.9.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
