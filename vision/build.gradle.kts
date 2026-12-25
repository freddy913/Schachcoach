// Reines JVM-Modul gegen die OpenCV-Java-API. Auf dem Handy liefert :app die
// Android-Bibliothek org.opencv:opencv, in Tests kommt OpenCV für den Rechner zum Einsatz.
plugins { alias(libs.plugins.kotlin.jvm) }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    compileOnly(libs.opencv.jvm)
    testImplementation(libs.opencv.jvm)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    maxHeapSize = "1g"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
