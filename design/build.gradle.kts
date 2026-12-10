plugins {
    alias(libs.plugins.android.library)
}

// Retained as the existing test-design CI entry point; implementation returns
// with the rebuilt glass core in a later phase.
android {
    namespace = "com.spike.glass.design"

    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation(libs.kotlin.test.junit)
}
