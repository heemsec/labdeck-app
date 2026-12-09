import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

base {
    archivesName.set("labdeck")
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
        applicationId = "dev.heems.labdeck"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 2
        versionName = "0.2.0"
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

    buildTypes {
        release {
            isMinifyEnabled = false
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

val robolectricRuntime: Configuration by configurations.creating
val robolectricJars: Configuration by configurations.creating

// Robolectric names its SDK 34 jar from constants inside DefaultSdkProvider.
// Reading those constants keeps the offline jar aligned when the catalog version changes.
fun sdk34AndroidAllVersion(): String {
    val jar = robolectricRuntime.resolve().single { file ->
        file.name.startsWith("robolectric-") && file.name.endsWith(".jar") && !file.name.contains("android-all")
    }
    val process = ProcessBuilder(
        "javap", "-c", "-p", "-classpath", jar.absolutePath, "org.robolectric.plugins.DefaultSdkProvider",
    ).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    check(process.waitFor() == 0) { output }
    val match = Regex("""bipush\s+34[\s\S]{0,220}?// String (\d+)[\s\S]{0,160}?// String (\d+)""")
        .findAll(output)
        .firstOrNull { it.groupValues[2].length >= 5 }
        ?: error("SDK 34 android-all version was not in ${jar.name}")
    return "${match.groupValues[1]}-robolectric-${match.groupValues[2]}-i7"
}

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
    implementation(libs.androidx.datastore)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work)
    implementation(libs.androidx.adaptive.layout)
    implementation(libs.androidx.adaptive.navigation)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.tink.android)
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.robolectric)
    add("robolectricRuntime", libs.robolectric)
    add("robolectricJars", "org.robolectric:android-all-instrumented:${sdk34AndroidAllVersion()}")
    testImplementation(libs.androidx.test.core)
}
