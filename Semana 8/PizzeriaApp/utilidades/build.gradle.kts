plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.donnaluna.pizzeriaapp.utilidades"
    compileSdk { version = release(37) }
    defaultConfig { minSdk = 24 }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    testImplementation(libs.junit)
}
