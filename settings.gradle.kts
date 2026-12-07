// CI diagnostics (temporary): markers prove this script compiled and ran;
// the bf line proves buildFinished fires and shows the failure class.
println("::warning title=settings-phase::probe2 running")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "glass-spike"

include(":design")
// :app در بخش ۲ و :benchmark در بخش ۳ اضافه می‌شوند؛ با ساخته شدن پوشه‌ها خودکار include می‌شوند.
listOf("app", "benchmark")
    .filter { file(it).isDirectory }
    .forEach { include(":$it") }

gradle.buildFinished { r ->
    println("::warning title=bf::failure=" + (r.failure?.javaClass?.name ?: "none"))
}

println("::warning title=settings-end::registered")
