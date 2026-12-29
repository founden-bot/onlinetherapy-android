import groovy.json.JsonOutput
import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "me.onlinetherapy.tests"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "me.onlinetherapy.tests"
        minSdk = 26
        targetSdk = 36
        versionCode = (findProperty("versionCode") as String? ?: "1").toInt()
        versionName = "1.0"
    }
    androidResources { localeFilters += "en" }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // The emulator walk installs the release build itself, signed with the debug key. The bundle for Google Play is signed outside.
            if (hasProperty("walk")) signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    dependenciesInfo { includeInApk = false }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
    }
}

/** The questionnaires and the care lists, from the files the iPhone app uses (written by ios/tools/export-tests.mts): one copy of each. */
abstract class SiteData : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val tests: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val care: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun write() {
        val dir = out.get().asFile.apply { deleteRecursively(); mkdirs() }
        dir.resolve("tests.json").writeText(JsonOutput.toJson(JsonSlurper().parse(tests.get().asFile)))
        // One file a state, so the phone never reads fifty lists to show one.
        @Suppress("UNCHECKED_CAST")
        (JsonSlurper().parse(care.get().asFile) as Map<String, Any>).forEach { (state, list) ->
            dir.resolve("care").apply { mkdirs() }.resolve("$state.json").writeText(JsonOutput.toJson(list))
        }
    }
}
val siteData = tasks.register<SiteData>("siteData") {
    tests = rootProject.file("../ios/App/tests.json")
    care = rootProject.file("../ios/Shared/care.json")
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(siteData, SiteData::out) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.google.android.play:review:2.0.2")
    testImplementation("junit:junit:4.13.2")
    // LookTest draws the screens without a phone.
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
