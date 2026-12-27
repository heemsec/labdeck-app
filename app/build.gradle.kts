import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

base {
    archivesName.set("homelabdeck")
}

// Release signing is optional. Debug builds, lint, and unit tests never read these.
// The tag workflow sets KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD.
val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("KEY_ALIAS")
val releaseKeyPassword = System.getenv("KEY_PASSWORD")
val releaseKeystoreFile = releaseKeystorePath?.let(::File)
val canSignRelease = releaseKeystoreFile != null &&
    releaseKeystoreFile.isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "dev.heems.labdeck"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "io.github.heemsec.homelabdeck"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionName = "1.0.0"
        versionCode = releaseVersionCode(versionName!!)
        buildConfigField("String", "SENTRY_DSN", "\"\"")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric otherwise downloads android-all during the test run.
            // Gradle fetches the jar first and the tests stay offline.
            val robolectricJars = configurations.getByName("robolectricJars")
            val robolectricDir = layout.buildDirectory.dir("robolectric-deps")
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", robolectricDir.get().asFile.absolutePath)
            it.doFirst {
                val destDir = robolectricDir.get().asFile
                destDir.mkdirs()
                val source = robolectricJars.files.single { jar -> jar.name.endsWith(".jar") }
                val version = source.name.removePrefix("android-all-instrumented-").removeSuffix(".jar")
                val target = destDir.resolve("android-all-instrumented-$version.jar")
                if (!target.exists() || target.length() != source.length()) {
                    source.copyTo(target, overwrite = true)
                }
            }
        }
    }

    if (canSignRelease) {
        signingConfigs.create("release") {
            storeFile = releaseKeystoreFile
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        release {
            isCrunchPngs = false
            val sentryDsn = providers.gradleProperty("labdeck.sentryDsn")
                .orElse(providers.environmentVariable("LABDECK_SENTRY_DSN"))
                .orElse("")
                .get()
                .trim()
            val sentryShape = Regex("""https://[0-9a-f]{16,64}@o[0-9]{1,12}\.ingest\.us\.sentry\.io/[0-9]{1,12}""")
            require(sentryDsn.isEmpty() || sentryShape.matches(sentryDsn)) {
                "labdeck.sentryDsn / LABDECK_SENTRY_DSN is set but is not a Sentry US ingest DSN"
            }
            buildConfigField("String", "SENTRY_DSN", "\"$sentryDsn\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (canSignRelease) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    lint {
        abortOnError = true
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        (variant as com.android.build.api.variant.HasUnitTestBuilder).enableUnitTest = true
    }
}

val robolectricJars: Configuration by configurations.creating

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.navigation.suite)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work)
    implementation(libs.androidx.adaptive.layout)
    implementation(libs.androidx.adaptive.navigation)
    implementation(libs.androidx.window)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.tink.android)
    implementation(libs.androidx.biometric)
    implementation(libs.bouncycastle)
    implementation(libs.sentry.android.core)
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.robolectric)
    add("robolectricJars", "org.robolectric:android-all-instrumented:${libs.versions.robolectricAndroidAll.get()}")
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.window.testing)
}

fun releaseVersionCode(name: String): Int {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-(beta|rc)\.(\d+))?$""").matchEntire(name)
        ?: error("versionName must be MAJOR.MINOR.PATCH with an optional beta or rc suffix")
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].toInt()
    val stage = match.groupValues[4]
    val n = match.groupValues[5].toIntOrNull() ?: 0
    val step = when (stage) {
        "beta" -> 10 + n
        "rc" -> 50 + n
        else -> 99
    }
    return major * 1_000_000 + minor * 10_000 + patch * 100 + step
}

tasks.register("printVersion") {
    doLast {
        println("${android.defaultConfig.versionName} ${android.defaultConfig.versionCode}")
    }
}
