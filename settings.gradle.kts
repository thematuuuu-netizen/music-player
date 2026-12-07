// CI diagnostics (temporary): probe 4 — Flow API with explicit receivers
// on the serviceOf calls (probe 3 passed them implicitly, which is likely
// why it failed to compile).
println("::warning title=settings-phase::probe4 running")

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
        println("::warning title=flow-fired::" + (parameters.info.orNull ?: "no-info"))
    }
}

val probeScope = org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowScope>(this)
val probeProviders = org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowProviders>(this)
probeScope.always(ProbeFlow::class.java) { spec ->
    spec.parameters.info.set(
        probeProviders.buildWorkResult.map { r ->
            "failure=" + r.failure.map { f -> f.javaClass.name }.orElse("none")
        }
    )
}

println("::warning title=settings-end::flow registered")
