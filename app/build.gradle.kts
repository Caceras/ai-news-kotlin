import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * Play Store signing material is supplied locally and is never committed.
 * Absent the file, `sideload`, `internalSharing` and `debug` can be assembled.
 */
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use(keystoreProperties::load)
}

/** Fails the build loudly rather than silently shipping a wrong version. */
fun requiredProperty(name: String): String = checkNotNull(project.findProperty(name) as String?) {
    "Missing required Gradle property '$name'. It is declared in gradle.properties."
}

/**
 * Version identity lives in `gradle.properties` so the release workflow can
 * read exactly the same values when it writes the update manifest.
 */
val appVersionName = requiredProperty("aibrief.versionName")
val versionCodeBase = requiredProperty("aibrief.versionCodeBase").toInt()

/**
 * Where the installed app looks to discover newer direct-install builds.
 * `releases/latest` always resolves to the most recent published release, so
 * this URL never has to change as builds come and go.
 */
val updateManifestUrl =
    "https://github.com/Caceras/ai-news-kotlin/releases/latest/download/update.json"

/**
 * Continuous integration passes `-PbuildNumber=<n>` so every published build
 * carries a strictly increasing `versionCode`. Android refuses to install an
 * APK whose `versionCode` is not greater than the installed one, so this is
 * what makes the direct-install update loop work at all.
 */
val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 0


plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.caceras.aibrief"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.caceras.aibrief"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeBase + buildNumber
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
        // The first Play edition publishes our own writing. External feeds can
        // be enabled later after the publisher's reuse permissions are checked.
        buildConfigField("boolean", "EXTERNAL_FEEDS_ENABLED", "false")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        /**
         * Signs the direct-install builds distributed through GitHub Releases.
         *
         * These credentials are deliberately public: Android only allows an
         * update to install over an existing app when both are signed by the
         * same key, so the test channel needs a key that is stable across CI
         * runners. It carries no trust — the Play Store upload key is a
         * separate, private key configured through `keystore.properties`.
         */
        create("sideload") {
            storeFile = rootProject.file("signing/sideload.jks")
            storePassword = "sideload"
            keyAlias = "sideload"
            keyPassword = "sideload"
        }

        create("release") {
            val storePath = keystoreProperties.getProperty("storeFile")
            if (storePath != null) {
                storeFile = rootProject.file(storePath)
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "SELF_UPDATE_ENABLED", "false")
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"\"")
        }

        /** The Google Play artifact. Carries no self-update code path. */
        release {
            isMinifyEnabled = true
            // Drops drawables, strings and library resources R8 proved unused,
            // so the Play download carries only what the app can display.
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("boolean", "SELF_UPDATE_ENABLED", "false")
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"\"")
        }

        /**
         * The build installed directly on a phone for testing.
         *
         * Identical to the Play artifact in optimisation and debuggability so
         * that what gets tested matches what ships, but signed with the shared
         * sideload key and carrying the in-app updater. The
         * `REQUEST_INSTALL_PACKAGES` permission the updater needs lives in
         * `src/sideload/AndroidManifest.xml`, keeping it out of the Play build.
         */
        create("sideload") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("sideload")
            matchingFallbacks += listOf("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("boolean", "SELF_UPDATE_ENABLED", "true")
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
        }

        // Only for Play Console's Internal App Sharing upload page. Google
        // re-signs these uploads; this is not an upload key for testing tracks.
        create("internalSharing") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    androidResources {
        // The app is written in English only. Without this filter, libraries
        // ship their own strings in about 85 languages, so a phone set to
        // Swedish would mix Swedish system labels (TalkBack's "Dismiss",
        // pull-to-refresh, menus) into an English app and carry unused text.
        localeFilters += listOf("en")
    }

    lint {
        // Correctness problems block the pipeline; "a newer dependency exists"
        // and similar advisory findings are reported without failing a build.
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// A fresh installation has a useful, fully readable edition even offline.
// Runtime publishing still reads content/posts.json without an app update.
val bundleEditorialContent by tasks.registering(Sync::class) {
    val edition = rootProject.file("content/posts.json").readText()
    from(rootProject.file("content/posts.json"))
    from(rootProject.file("content/media")) {
        include("*.webp", "logos/*.png", "logos/*.jpg")
        // Old covers stay available to saved stories without growing every APK forever.
        exclude { it.name.startsWith("desk-") && it.name !in edition }
        into("covers")
    }
    into(layout.buildDirectory.dir("generated/editorialAssets"))
}
android.sourceSets.getByName("main").assets.srcDir(
    layout.buildDirectory.dir("generated/editorialAssets"),
)
tasks.named("preBuild").configure { dependsOn(bundleEditorialContent) }

// Never accidentally hand an unsigned production artifact to the owner.
tasks.matching { it.name == "bundleRelease" || it.name == "assembleRelease" }.configureEach {
    doFirst {
        check(keystoreProperties.getProperty("storeFile") != null) {
            "Play releases require the private upload key in keystore.properties. " +
                "Use assembleInternalSharing for today's Internal App Sharing upload."
        }
    }
}

/**
 * Kotlin otherwise targets whichever JDK happens to run Gradle, which disagrees
 * with the Java target above on any JDK newer than 17 and fails the build. CI
 * pins JDK 17 and so never saw it; pinning the target keeps the build correct
 * on a contributor's machine regardless of their installed JDK.
 */
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.media3:media3-session:1.9.4")
    implementation("androidx.media3:media3-exoplayer:1.9.4")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // FileProvider hands the downloaded APK to the system package installer.
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")

    testImplementation("junit:junit:4.13.2")
    // Android stubs org.json in unit tests; this supplies a real implementation.
    testImplementation("org.json:json:20250107")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Several JVM tests parse the real edition. Re-run them after an editorial update.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    inputs.file(rootProject.file("content/posts.json"))
}
