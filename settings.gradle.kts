import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import org.gradle.kotlin.dsl.support.serviceOf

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

// CI diagnostics: GitHub Actions turns `::error::` log lines into run
// annotations, which stay readable through the API even when the raw log
// stream is unavailable. A dataflow action (Gradle Flow API, works with
// configuration cache and fires on configuration-phase failures too)
// surfaces the root failure message — prefixed with a marker proving this
// script registered it — when the build ends in an error.
abstract class ReportBuildFailure : FlowAction<ReportBuildFailure.Params> {
    interface Params : FlowParameters {
        val failureMessage: org.gradle.api.provider.Property<String>
    }

    override fun execute(parameters: Params) {
        val message = parameters.failureMessage.orNull.orEmpty()
        if (message.isEmpty()) return
        val escaped = message
            .replace("%", "%25")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
        println("::error title=Gradle build failed::$escaped")
    }
}

serviceOf<FlowScope>().always(ReportBuildFailure::class.java) { spec ->
    spec.parameters.failureMessage.set(
        serviceOf<FlowProviders>().buildWorkResult.map { result ->
            result.failure.map { failure ->
                "settings-script-ran; " +
                    generateSequence(failure) { it.cause }
                        .mapNotNull { it.message?.trim()?.takeIf(String::isNotEmpty) }
                        .distinct()
                        .joinToString(" | ")
                        .take(2800)
            }.orElse("")
        }
    )
}
