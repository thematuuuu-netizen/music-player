plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.spike.glass.app"

    compileSdk {
        version = release(37) { minorApiLevel = 1 }   // مثل :design
    }
    defaultConfig {
        applicationId = "com.spike.glass"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")   // اسپایک: فقط برای نصب محلی
        }
        // بیلد بنچمارک: شبیه release (R8 روشن، non-debuggable) و profileable از src/benchmark/AndroidManifest.xml
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }
}

dependencies {
    implementation(project(":design"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)

    // JVM unit tests for the parts that must be provable without a phone:
    // the P-001 atlas clip geometry, the QWEA0 token mapping, and the bass
    // response cap. Plain JUnit, no Robolectric — these assert maths, not views.
    testImplementation(libs.junit)
}
