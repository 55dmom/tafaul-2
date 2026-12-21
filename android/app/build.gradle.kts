import java.io.File
import java.net.HttpURLConnection
import java.net.URL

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
        applicationId = "com.alsalmi.tafaul"
        minSdk = 26
        targetSdk = 35
        versionCode = 75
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


// عبدالرحمن مسعد: bundle all 12 surahs (AAC 40 kbps mono) so no download is needed on the phone.
// archive.org is near-stalled from some networks; CI fetches fast. Source: archive.org item 010_20221110.
val mossadAssetsDir = layout.projectDirectory.dir("src/main/assets")
val downloadMossad = tasks.register("downloadMossad") {
    outputs.dir(mossadAssetsDir)
    doLast {
        val outDir = mossadAssetsDir.asFile.resolve("recite/mossad").apply { mkdirs() }
        val surahs = listOf(10, 19, 23, 29, 32, 49, 73, 78, 87, 88, 100, 107)
        val hosts = listOf("ia800607.us.archive.org/12", "ia600607.us.archive.org/12")
        var ffmpeg = "ffmpeg"
        var hasFfmpeg = runCatching { ProcessBuilder(ffmpeg, "-version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)
        if (!hasFfmpeg) {
            // CI runner has no ffmpeg: fetch a static build so the APK carries AAC (~31 MB), not MP3 (~91 MB).
            val ffDir = layout.buildDirectory.dir("ffmpeg-static").get().asFile.apply { mkdirs() }
            val tar = ffDir.resolve("ffmpeg.tar.xz")
            val fetched = runCatching {
                val conn = (URL("https://johnvansickle.com/ffmpeg/releases/ffmpeg-release-amd64-static.tar.xz").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 120_000
                }
                conn.inputStream.use { input -> tar.outputStream().use { input.copyTo(it) } }
                tar.length() > 10_000_000 &&
                    ProcessBuilder("tar", "-xJf", tar.absolutePath, "-C", ffDir.absolutePath, "--strip-components=1")
                        .redirectErrorStream(true).start().waitFor() == 0
            }.getOrDefault(false)
            val local = ffDir.resolve("ffmpeg")
            if (fetched && local.exists()) {
                local.setExecutable(true)
                ffmpeg = local.absolutePath
                hasFfmpeg = runCatching { ProcessBuilder(ffmpeg, "-version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)
            }
            println("mossad ffmpeg static fetched=$fetched hasFfmpeg=$hasFfmpeg")
        }
        for (s in surahs) {
            val name = "%03d".format(s)
            val m4a = outDir.resolve("$name.m4a")
            if (m4a.exists() && m4a.length() > 100_000) continue
            val mp3 = File.createTempFile("mossad$name", ".mp3")
            var ok = false
            for (h in hosts + listOf("")) {
                val url = if (h.isEmpty()) "https://archive.org/download/010_20221110/$name.mp3"
                          else "https://$h/items/010_20221110/$name.mp3"
                ok = runCatching {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000; readTimeout = 60_000
                        setRequestProperty("User-Agent", "Tafaul-build")
                    }
                    conn.inputStream.use { input -> mp3.outputStream().use { input.copyTo(it) } }
                    mp3.length() > 100_000
                }.getOrDefault(false)
                if (ok) break
            }
            check(ok) { "Mossad surah $name could not be fetched for bundling" }
            if (hasFfmpeg) {
                val rc = ProcessBuilder(ffmpeg, "-v", "error", "-y", "-i", mp3.absolutePath,
                    "-vn", "-ac", "1", "-c:a", "aac", "-b:a", "40k", m4a.absolutePath)
                    .redirectErrorStream(true).start().waitFor()
                check(rc == 0 && m4a.length() > 50_000) { "Mossad surah $name transcode failed" }
            } else {
                mp3.copyTo(outDir.resolve("$name.mp3"), overwrite = true)
            }
            println("mossad $name bundled ffmpeg=$hasFfmpeg m4a=${m4a.length()}")
        }
    }
}
tasks.named("preBuild").configure { dependsOn(downloadMossad) }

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
