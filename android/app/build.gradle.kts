import java.io.File
import java.util.Base64
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.net.HttpURLConnection
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Stable release signing (b91): CI used to generate a NEW keystore every build,
// so Android refused to install each APK over the previous one. The keystore is
// committed base64-encoded and decoded here; every build now shares one signature.
val stableKeystore: File = run {
    val b64 = layout.projectDirectory.file("../tafaul-release.keystore.b64").asFile
    val out = layout.buildDirectory.file("stable-signing/tafaul-release.keystore").get().asFile
    if (b64.exists()) {
        out.parentFile.mkdirs()
        out.writeBytes(Base64.getMimeDecoder().decode(b64.readText()))
    }
    out
}

android {
    namespace = "com.alsalmi.tafaul"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.alsalmi.tafaul"
        minSdk = 26
        targetSdk = 35
        versionCode = 106
        versionName = "5.4.1"
        resourceConfigurations += listOf("ar", "en", "zh", "hi", "es", "fr", "bn", "pt", "ru", "in", "ur", "b+ckb", "b+kmr")
    }
    signingConfigs {
        create("release") {
            val envFile = System.getenv("TAFAUL_KS_FILE")?.takeIf { it.isNotBlank() }?.let(::File)
            val envPass = System.getenv("TAFAUL_KS_PASS")?.takeIf { it.isNotBlank() }
            val envAlias = System.getenv("TAFAUL_KS_ALIAS")?.takeIf { it.isNotBlank() } ?: "tafaul"
            if (envFile != null && envFile.exists() && envPass != null) {
                storeFile = envFile
                storePassword = envPass
                keyAlias = envAlias
                keyPassword = envPass
            } else {
                storeFile = stableKeystore
                storePassword = "Tafaul2Release#2026"
                keyAlias = "tafaul"
                keyPassword = "Tafaul2Release#2026"
            }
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


// عبدالرحمن مسعد: NOT bundled (Marco wants a small app). The 12 surahs are hosted as AAC 40 kbps mono
// on the repo's mossad-audio branch and downloaded on demand from GitHub's CDN (fast), because
// archive.org is near-stalled from some networks. This CI-only task publishes that branch once
// (fetch MP3 from archive.org in CI where the network is fast, transcode, push orphan branch).
val publishMossadAudio = tasks.register("publishMossadAudio") {
    doLast {
        if (System.getenv("CI") != "true") return@doLast
        val root = layout.projectDirectory.dir("../..").asFile.canonicalFile
        fun git(vararg args: String, env: Map<String, String> = emptyMap()): Pair<Int, String> {
            val pb = ProcessBuilder(listOf("git", "-C", root.absolutePath) + args).redirectErrorStream(true)
            pb.environment().putAll(env)
            val pr = pb.start(); val out = pr.inputStream.readBytes().decodeToString().trim()
            return pr.waitFor() to out
        }
        val (lsRc, lsOut) = git("ls-remote", "origin", "refs/heads/mossad-audio")
        if (lsRc == 0 && lsOut.isNotBlank()) { println("mossad-audio branch already published"); return@doLast }
        val outDir = layout.buildDirectory.dir("mossad-audio").get().asFile.apply { mkdirs() }
        val surahs = listOf(10, 19, 23, 29, 32, 49, 73, 78, 87, 88, 100, 107)
        val hosts = listOf("ia800607.us.archive.org/12", "ia600607.us.archive.org/12")
        var ffmpeg = "ffmpeg"
        var hasFfmpeg = runCatching { ProcessBuilder(ffmpeg, "-version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)
        if (!hasFfmpeg) {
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
                local.setExecutable(true); ffmpeg = local.absolutePath
                hasFfmpeg = runCatching { ProcessBuilder(ffmpeg, "-version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)
            }
            println("mossad ffmpeg static fetched=$fetched hasFfmpeg=$hasFfmpeg")
        }
        check(hasFfmpeg) { "ffmpeg required to publish Mossad AAC" }
        for (s in surahs) {
            val name = "%03d".format(s)
            val m4a = outDir.resolve("$name.m4a")
            if (m4a.exists() && m4a.length() > 50_000) continue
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
            check(ok) { "Mossad surah $name could not be fetched for publishing" }
            val rc = ProcessBuilder(ffmpeg, "-v", "error", "-y", "-i", mp3.absolutePath,
                "-vn", "-ac", "1", "-c:a", "aac", "-b:a", "40k", m4a.absolutePath)
                .redirectErrorStream(true).start().waitFor()
            check(rc == 0 && m4a.length() > 50_000) { "Mossad surah $name transcode failed" }
            println("mossad $name AAC ${m4a.length()} bytes")
        }
        val indexFile = layout.buildDirectory.file("mossad-index").get().asFile
        indexFile.delete()
        val env = mapOf("GIT_INDEX_FILE" to indexFile.absolutePath,
            "GIT_AUTHOR_NAME" to "tafaul-ci", "GIT_AUTHOR_EMAIL" to "ci@example.com",
            "GIT_COMMITTER_NAME" to "tafaul-ci", "GIT_COMMITTER_EMAIL" to "ci@example.com")
        for (s in surahs) {
            val name = "%03d".format(s)
            val (rc1, sha) = git("hash-object", "-w", "--", outDir.resolve("$name.m4a").absolutePath, env = env)
            check(rc1 == 0 && sha.length == 40) { "hash-object $name failed: $sha" }
            val (rc2, out2) = git("update-index", "--add", "--cacheinfo", "100644,$sha,$name.m4a", env = env)
            check(rc2 == 0) { "update-index $name failed: $out2" }
        }
        val (rc3, tree) = git("write-tree", env = env)
        check(rc3 == 0 && tree.length == 40) { "write-tree failed: $tree" }
        val (rc4, commit) = git("commit-tree", tree, "-m", "Mossad recitations AAC (download on demand)", env = env)
        check(rc4 == 0 && commit.length == 40) { "commit-tree failed: $commit" }
        val (rc5, out5) = git("push", "origin", "$commit:refs/heads/mossad-audio", env = env)
        check(rc5 == 0) { "push mossad-audio failed: $out5" }
        println("mossad-audio branch published at $commit")
    }
}
tasks.named("preBuild").configure { dependsOn(publishMossadAudio) }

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

// Telegram and older launchers read a legacy PNG launcher icon from the APK; the
// adaptive icon alone (mipmap-anydpi-v26) shows as a generic download icon there.
// Generate ic_launcher.png / ic_launcher_round.png at every density from the
// existing launcher art before resources are processed.
val generateLegacyLauncherIcons = tasks.register("generateLegacyLauncherIcons") {
    doLast {
        val srcFile = layout.projectDirectory.file("src/main/res/mipmap-xxxhdpi/ic_launcher_bg.png").asFile
        val src = ImageIO.read(srcFile) ?: error("missing launcher art: $srcFile")
        val densities = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        for ((density, size) in densities) {
            val dir = layout.projectDirectory.dir("src/main/res/mipmap-$density").asFile.apply { mkdirs() }
            val img = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(src, 0, 0, size, size, null)
            g.dispose()
            for (name in listOf("ic_launcher.png", "ic_launcher_round.png")) {
                check(ImageIO.write(img, "png", File(dir, name))) { "failed writing $density/$name" }
            }
        }
        println("legacy launcher icons generated for ${densities.keys}")
    }
}
tasks.named("preBuild") { dependsOn(generateLegacyLauncherIcons) }
