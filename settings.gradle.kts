// CI diagnostics (temporary): probe 6 — serviceOf lookups only, no
// always() registration. Prints the resolved service classes.
println("::warning title=settings-phase::probe6 running")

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

val probeScope = org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowScope>(this)
val probeProviders = org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowProviders>(this)
println("::warning title=serviceOf::scope=" + probeScope.javaClass.name)
println("::warning title=serviceOf::providers=" + probeProviders.javaClass.name)

println("::warning title=settings-end::services resolved")
