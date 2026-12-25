plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "de.schachcoach"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "de.schachcoach"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += "arm64-v8a" }
        // Nur für den x86-Emulator auf dem Entwicklungsrechner: gradle -PemulatorAbi=x86_64 :app:assembleDebug
        // (erwartet app/emulator/jniLibs/x86_64/libstockfish.so, siehe README). Nie ausliefern.
        providers.gradleProperty("emulatorAbi").orNull?.let { ndk { abiFilters.clear(); abiFilters += it } }
    }
    if (providers.gradleProperty("emulatorAbi").isPresent) {
        sourceSets.getByName("debug").jniLibs.directories.add("emulator/jniLibs")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging {
        // Stockfish ist ein Programm und muss beim Installieren nach nativeLibraryDir entpackt werden.
        jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libstockfish.so" }
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES,LICENSE*,NOTICE*}" }
    }
    androidResources { noCompress += "tflite" }
    // Die App schaltet die Sprache selbst um, also müssen alle Sprachen im Paket bleiben.
    bundle { language { enableSplit = false } }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "1536m"
                // Screenshots der Tests nach build/screens schreiben.
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                // Bei gedrosseltem Maven Central: Ordner mit den android-all-Jars vorgeben.
                System.getenv("ROBOLECTRIC_DEPS")?.let { ordner ->
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", ordner)
                }
            }
        }
    }
    lint { abortOnError = true; warningsAsErrors = false; checkDependencies = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))
    implementation(project(":vision"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.litert)
    implementation(libs.opencv)
    debugImplementation(libs.compose.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
