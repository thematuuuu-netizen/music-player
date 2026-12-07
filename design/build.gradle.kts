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
