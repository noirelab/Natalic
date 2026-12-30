plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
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
        ndk { abiFilters += "arm64-v8a" }
    }

    // Só para o emulador do PC. O core x86_64 não vem no repositório: ver o README
    buildTypes { debug { ndk { abiFilters += "x86_64" } } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // O Log do Android lança exceção nos testes locais
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    // LibretroDroid com um patch nosso: ver terceiros/libretrodroid. O .aar local não traz as dependências dele
    implementation(files("libs/libretrodroid.aar"))
    implementation("androidx.graphics:graphics-core:1.1.0-beta01")
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    testImplementation("junit:junit:4.13.2")
    // O org.json do Android é só um esqueleto nos testes locais
    testImplementation("org.json:json:20250517")
}
