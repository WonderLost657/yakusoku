import java.util.zip.ZipFile
import java.util.Properties
import mihon.buildlogic.Config
import mihon.buildlogic.getBuildTime
import mihon.buildlogic.getCommitCount
import mihon.buildlogic.getGitSha

plugins {
    id("mihon.android.application")
    id("mihon.android.application.compose")
    id("com.github.zellius.shortcut-helper")
    id("com.google.gms.google-services")
    kotlin("plugin.serialization")
    alias(libs.plugins.aboutLibraries)
}

shortcutHelper.setFilePath("./shortcuts.xml")

android {
    namespace = "eu.kanade.tachiyomi"

    defaultConfig {
        applicationId = "xyz.jmir.tachiyomi.mi"

        versionCode = 132
        versionName = "0.18.2.1"

        buildConfigField("String", "COMMIT_COUNT", "\"${getCommitCount()}\"")
        buildConfigField("String", "COMMIT_SHA", "\"${getGitSha()}\"")
        buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = false)}\"")
        buildConfigField("boolean", "UPDATER_ENABLED", "${Config.enableUpdater}")

        val envProperties = Properties()
        listOf(
            rootProject.file(".env"),
            rootProject.file("backend/.env"),
        ).firstOrNull { it.exists() }?.let { file ->
            file.bufferedReader().use { reader ->
                reader.lines().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                        val sep = if (trimmed.contains("=")) "=" else if (trimmed.contains(":")) ":" else null
                        if (sep != null) {
                            val parts = trimmed.split(sep, limit = 2)
                            val key = parts[0].trim()
                            val value = parts[1].trim().trim('\"', '\'')
                            if (key == "SUPABASE_URL" || key == "SUPABASE_ANON_KEY" || key == "SUPABSE_ANON_KEY") {
                                envProperties.setProperty(key, value)
                            }
                        }
                    }
                }
            }
        }

        val supabaseUrl = System.getenv("SUPABASE_URL")
            ?: envProperties.getProperty("SUPABASE_URL", "")
        val supabaseAnonKey = System.getenv("SUPABASE_ANON_KEY")
            ?: System.getenv("SUPABSE_ANON_KEY")
            ?: envProperties.getProperty("SUPABASE_ANON_KEY", envProperties.getProperty("SUPABSE_ANON_KEY", ""))

        buildConfigField("String", "SUPABASE_URL", "\"${supabaseUrl.trimEnd('/')}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")

        // Put these fields in acra.properties
        // val acraProperties = Properties()
        // rootProject.file("acra.properties")
        //     .takeIf { it.exists() }
        //     ?.let { acraProperties.load(FileInputStream(it)) }
        // val acraUri = acraProperties.getProperty("ACRA_URI", "")
        // val acraLogin = acraProperties.getProperty("ACRA_LOGIN", "")
        // val acraPassword = acraProperties.getProperty("ACRA_PASSWORD", "")
        // buildConfigField("String", "ACRA_URI", "\"$acraUri\"")
        // buildConfigField("String", "ACRA_LOGIN", "\"$acraLogin\"")
        // buildConfigField("String", "ACRA_PASSWORD", "\"$acraPassword\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        val debug by getting {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-${getCommitCount()}"
            isPseudoLocalesEnabled = true
        }
        val release by getting {
            isMinifyEnabled = Config.enableCodeShrink
            isShrinkResources = Config.enableCodeShrink

            proguardFiles("proguard-android-optimize.txt", "proguard-rules.pro")

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = true)}\"")
        }

        val commonMatchingFallbacks = listOf(release.name)

        create("preview") {
            initWith(release)

            // Match debug/google-services.json registered client (xyz.jmir.tachiyomi.mi.dev)
            applicationIdSuffix = ".dev"

            versionNameSuffix = debug.versionNameSuffix
            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = false)}\"")
        }
        create("benchmark") {
            initWith(release)

            isDebuggable = false
            isProfileable = true
            versionNameSuffix = "-benchmark"
            applicationIdSuffix = ".benchmark"

            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
    }

    sourceSets {
        getByName("preview").res.srcDirs("src/debug/res")
        getByName("benchmark").res.srcDirs("src/debug/res")
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

    splits {
        abi {
            isEnable = true
            isUniversalApk = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    packaging {
        jniLibs {
            keepDebugSymbols += listOf(
                "libandroidx.graphics.path",
                "libarchive-jni",
                "libavcodec",
                "libavdevice",
                "libavfilter",
                "libavformat",
                "libavutil",
                "libconscrypt_jni",
                "libc++_shared",
                "libffmpegkit_abidetect",
                "libffmpegkit",
                "libimagedecoder",
                "liblibrary",
                "libmpv",
                "libplayer",
                "libpostproc",
                "libquickjs",
                "libsqlite3x",
                "libswresample",
                "libswscale",
                "libxml2",
            )
                .map { "**/$it.so" }
        }
        resources {
            excludes += setOf(
                "kotlin-tooling-metadata.json",
                "LICENSE.txt",
                "META-INF/**/*.properties",
                "META-INF/**/LICENSE.txt",
                "META-INF/*.properties",
                "META-INF/*.version",
                "META-INF/**/*.MF",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/NOTICE",
                "META-INF/README.md",
            )
        }
    }

    dependenciesInfo {
        includeInApk = Config.includeDependencyInfo
        includeInBundle = Config.includeDependencyInfo
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true

        // Disable some unused things
        aidl = false
        renderScript = false
        shaders = false
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=coil3.annotation.ExperimentalCoilApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
            "-opt-in=kotlinx.coroutines.InternalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}

dependencies {
    implementation(projects.i18n)
    implementation(projects.i18nAniyomi)
    implementation(projects.core.archive)
    implementation(projects.core.common)
    implementation(projects.coreMetadata)
    implementation(projects.sourceApi)
    implementation(projects.sourceLocal)
    implementation(projects.data)
    implementation(projects.domain)
    implementation(projects.presentationCore)
    implementation(projects.presentationWidget)

    // Firebase & Credential Manager
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    testImplementation(platform(libs.firebase.bom))
    testImplementation(libs.firebase.auth)
    implementation(libs.cred.manager)
    implementation(libs.cred.manager.play)
    implementation(libs.googleid)
    implementation(libs.coroutines.playservices)

    // Compose
    implementation(compose.activity)
    implementation(compose.foundation)
    implementation(compose.material3.core)
    implementation(compose.material.icons)
    implementation(compose.animation)
    implementation(compose.animation.graphics)
    debugImplementation(compose.ui.tooling)
    implementation(compose.ui.tooling.preview)
    implementation(compose.ui.util)

    implementation(androidx.interpolator)

    implementation(androidx.paging.runtime)
    implementation(androidx.paging.compose)

    implementation(libs.bundles.sqlite)

    implementation(kotlinx.reflect)
    implementation(kotlinx.immutables)

    implementation(platform(kotlinx.coroutines.bom))
    implementation(kotlinx.bundles.coroutines)

    // AndroidX libraries
    implementation(androidx.annotation)
    implementation(androidx.appcompat)
    implementation(androidx.biometricktx)
    implementation(androidx.constraintlayout)
    implementation(aniyomilibs.compose.constraintlayout)
    implementation(androidx.corektx)
    implementation(androidx.localbroadcastmanager)
    implementation(androidx.splashscreen)
    implementation(androidx.recyclerview)
    implementation(androidx.viewpager)
    implementation(androidx.profileinstaller)
    implementation(aniyomilibs.mediasession)

    implementation(androidx.bundles.lifecycle)

    // Job scheduling
    implementation(androidx.workmanager)

    // RxJava
    implementation(libs.rxjava)

    // Networking
    implementation(libs.bundles.okhttp)
    implementation(libs.okio)
    implementation(libs.conscrypt.android) // TLS 1.3 support for Android < 10

    // Data serialization (JSON, protobuf, xml)
    implementation(kotlinx.bundles.serialization)

    // HTML parser
    implementation(libs.jsoup)

    // Disk
    implementation(libs.disklrucache)
    implementation(libs.unifile)

    // Preferences
    implementation(libs.preferencektx)

    // Dependency injection
    implementation(libs.injekt)

    // Image loading
    implementation(platform(libs.coil.bom))
    implementation(libs.bundles.coil)
    implementation(libs.subsamplingscaleimageview) {
        exclude(module = "image-decoder")
    }
    implementation(libs.image.decoder)

    // UI libraries
    implementation(libs.material)
    implementation(libs.flexible.adapter.core)
    implementation(libs.photoview)
    implementation(libs.directionalviewpager) {
        exclude(group = "androidx.viewpager", module = "viewpager")
    }
    implementation(libs.insetter)
    implementation(libs.bundles.richtext)
    implementation(libs.aboutLibraries.compose)
    implementation(libs.bundles.voyager)
    implementation(libs.compose.materialmotion)
    implementation(libs.swipe)
    implementation(libs.compose.webview)
    implementation(libs.compose.grid)
    implementation(libs.reorderable)

    // Logging
    implementation(libs.logcat)

    // Shizuku
    implementation(libs.bundles.shizuku)

    // Tests
    androidTestImplementation(platform(compose.bom))
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.11.4")
    testImplementation(libs.bundles.test)

    // For detecting memory leaks; see https://square.github.io/leakcanary/
    // debugImplementation(libs.leakcanary.android)

    implementation(libs.leakcanary.plumber)

    testImplementation(kotlinx.coroutines.test)

    // mpv-android
    implementation(aniyomilibs.aniyomi.mpv)
    // FFmpeg-kit
    implementation(aniyomilibs.ffmpeg.kit)
    implementation(aniyomilibs.arthenica.smartexceptions)
    // seeker seek bar
    implementation(aniyomilibs.seeker)
    // true type parser
    implementation(aniyomilibs.truetypeparser)
}

androidComponents {
    onVariants(selector().withFlavor("default" to "standard")) {
        // Only excluding in standard flavor because this breaks
        // Layout Inspector's Compose tree
        it.packaging.resources.excludes.add("META-INF/*.version")
    }
}

buildscript {
    dependencies {
        classpath(kotlinx.gradle)
    }
}

// Opt in explicitly. Ordinary builds need neither Cargo nor a native library.
abstract class BuildVelocity : Exec() {
    @get:OutputDirectory
    abstract val libraries: DirectoryProperty
}

val velocity = rootProject.file("native")
tasks.register<Exec>("testVelocityHost") {
    workingDir(velocity)
    commandLine("cargo", "test", "--locked", "--offline", "--workspace")
}

if (providers.gradleProperty("velocityNative").orNull?.toBooleanStrict() == true) {
    val ndk = androidComponents.sdkComponents.sdkDirectory.get().dir("ndk/${mihon.buildlogic.AndroidConfig.NDK}")
    androidComponents.onVariants { variant ->
        val abis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        val variantName = variant.name.replaceFirstChar(Char::uppercase)
        for (abi in abis) {
            val output = layout.buildDirectory.dir("velocity/${variant.name}/$abi").get()
            val build = tasks.register<BuildVelocity>("buildVelocity$variantName$abi") {
                inputs.files(fileTree(velocity) { exclude("target/**") })
                inputs.file(ndk.file("source.properties"))
                inputs.property("ndk", ndk.asFile.absolutePath)
                commandLine("bash", velocity.resolve("android.sh"), ndk.asFile, abi, output.asFile)
                // AGP assigns this directory when registering generated sources.
                doFirst { args(libraries.get().asFile) }
            }
            variant.sources.jniLibs!!.addGeneratedSourceDirectory(build, BuildVelocity::libraries)
        }
        val apks = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)
        tasks.matching { it.name == "assemble$variantName" }.configureEach {
            doLast {
                val files = apks.get().asFile.listFiles().orEmpty().filter { it.extension == "apk" }
                check(files.isNotEmpty()) { "No APKs found for $variantName" }
                for (apk in files) {
                    ZipFile(apk).use { zip ->
                        val targets = abis.filter { zip.getEntry("lib/$it/libmpv.so") != null }
                        check(targets.isNotEmpty() && targets.all { zip.getEntry("lib/$it/libyakusoku_core.so") != null }) {
                            "Incomplete Velocity packaging in ${apk.name}"
                        }
                    }
                }
            }
        }
    }
}

if (providers.gradleProperty("velocityHost").orNull?.toBooleanStrict() == true) {
    android.sourceSets["test"].java.srcDir("src/velocityTest/java")
    android.sourceSets["test"].resources.srcDir(velocity.resolve("fixtures"))
    val host = tasks.register<Exec>("buildVelocityHost") {
        workingDir(velocity)
        commandLine("cargo", "build", "--release", "--locked", "--offline")
    }
    tasks.withType<Test>().configureEach {
        dependsOn(host)
        systemProperty("java.library.path", velocity.resolve("target/release").absolutePath)
    }
}
if (providers.gradleProperty("velocityNative").orNull?.toBooleanStrict() == true) {
    android.sourceSets["androidTest"].java.srcDir("src/velocityTest/java")
    android.sourceSets["androidTest"].resources.srcDir(velocity.resolve("fixtures"))
}
