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
        // There is exactly ONE installable app: `release`. It is what CI
        // uploads and what the user installs and judges on the phone. The old
        // separate "benchmark" build type was a second icon the user had to
        // install and delete, so it is gone. Macrobenchmarks may still exist as
        // a test-only module with no launcher icon.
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

/**
 * Test failure detail must reach the step output. The job log lives on blob
 * storage that is not reachable from every environment this is maintained in,
 * while the step's stdout becomes a commit annotation. Without this, a failing
 * `:app` test reports only "There were failing tests" and the reason is
 * unreadable.
 */
tasks.withType<Test>().configureEach {
    testLogging {
        showStandardStreams = true
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
