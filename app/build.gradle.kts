plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.noirelab.natalic"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.noirelab.natalic"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint { warningsAsErrors = false }
}

dependencies {
    // Commit fixo: a API de sessão ainda não saiu em release (0.14.0 é anterior a ela)
    implementation("com.github.swordfish90:libretrodroid:ff29deb257")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
}
