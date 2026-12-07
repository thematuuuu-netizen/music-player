// CI diagnostics (temporary): probe 7 — BuildAdapter listener instead of
// the buildFinished lambda and the serviceOf helper, both of which broke
// compilation. Fully-qualified object expression, no imports.
println("::warning title=settings-phase::probe7 running")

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

gradle.addBuildListener(object : org.gradle.BuildAdapter() {
    override fun buildFinished(result: org.gradle.BuildResult) {
        println("::warning title=adapter::failure=" + (result.failure?.javaClass?.name ?: "none"))
    }
})

println("::warning title=settings-end::listener registered")
