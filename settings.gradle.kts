// CI diagnostics (temporary): probe 3 — does the Gradle Flow API work
// from this script without import statements? Markers prove compilation;
// the flow line proves the action fired and reports the failure class.
println("::warning title=settings-phase::probe3 running")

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

org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowScope>()
    .always(ProbeFlow::class.java) { spec ->
        spec.parameters.info.set(
            org.gradle.kotlin.dsl.support.serviceOf<org.gradle.api.flow.FlowProviders>()
                .buildWorkResult.map { r ->
                    "failure=" + r.failure.map { f -> f.javaClass.name }.orElse("none")
                }
        )
    }

println("::warning title=settings-end::flow registered")
