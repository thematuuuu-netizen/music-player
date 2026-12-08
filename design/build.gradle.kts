plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.spike.glass.design"

    compileSdk {
        version = release(37) { minorApiLevel = 1 }   // 37.1؛ DSL را با AGP خودت تطبیق بده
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
    implementation(platform(libs.androidx.compose.bom))

    // این‌ها در API عمومی :design دیده می‌شوند (Modifier, Dp, Color, State)
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.foundation)

    // کتابخانه‌های شیشه فقط داخلی‌اند؛ هیچ تایپی از آن‌ها از :design بیرون نمی‌آید.
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.haze.glass)
    implementation(libs.kyant.backdrop)

    testImplementation(libs.junit)
}

/**
 * `:app`'s unit tests ran in no CI job: `test-design.yml` invokes
 * `:design:testDebugUnitTest` and `build-spike.yml` only assembles the APK.
 * The workflows are user-owned and are not edited from here, so the coverage is
 * wired in at the task level instead: running the `:design` suite also runs
 * `:app`'s, because `:app` depends on `:design` and every unit test here is a
 * rule the app must keep. A failing `:app` test now fails the job that already
 * exists, with no change to any workflow file.
 */
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    dependsOn(":app:testDebugUnitTest")
}

/**
 * The P-021 guard reads `:app` sources by absolute path; hand it the repo root
 * rather than letting the test guess the task's working directory.
 */
tasks.withType<Test>().configureEach {
    systemProperty("glass.repoRoot", rootDir.absolutePath)
}

/**
 * Test failure detail must reach the step output: the job log lives on blob
 * storage that is not always reachable, while the workflow turns the step's
 * output into commit annotations. Without `showStandardStreams` Gradle buffers
 * test stdout into the HTML report and the annotation says only "there were
 * failing tests".
 */
tasks.withType<Test>().configureEach {
    testLogging {
        showStandardStreams = true
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

/**
 * Diagnostic marker: the environment that maintains this cannot always read CI
 * job logs, so a marker is written to the step output to prove whether `:app`
 * tests ran before `:design`'s succeeded or failed. Removed once the ordering
 * question is answered.
 */
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    doLast {
        println("::notice::MARKER design tests finished")
    }
}
