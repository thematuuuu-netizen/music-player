// CI diagnostics (temporary): probe 5 — only the FlowAction class
// declaration, no service lookups and no registration. Isolates whether
// the class itself compiles in this script.
println("::warning title=settings-phase::probe5 running")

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

abstract class ProbeFlow : org.gradle.api.flow.FlowAction<ProbeFlow.Params> {
    interface Params : org.gradle.api.flow.FlowParameters {
        val info: org.gradle.api.provider.Property<String>
    }

    override fun execute(parameters: Params) {
        println("::warning title=flow-class::" + (parameters.info.orNull ?: "no-info"))
    }
}

println("::warning title=settings-end::class declared")
