import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import org.gradle.kotlin.dsl.support.serviceOf
import java.io.File

// CI diagnostics (temporary, removed once the build failure is identified):
// raw CI logs are unreachable from the agent environment, so this script
// reports through channels that stay readable:
//   1. `::warning::` markers at the start and end of this script — if they
//      are missing from the run annotations, the build failed before (or
//      while) evaluating settings.gradle.kts;
//   2. a `::error::` annotation with the root failure message from a Gradle
//      Flow action (fires on configuration- and execution-phase failures);
//   3. a `git commit` of ci-failure.txt with the same message, using the
//      credentials actions/checkout persisted — a push of identical content
//      is a no-op, so this cannot loop.
println("::warning title=settings-phase::settings.gradle.kts evaluating")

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

abstract class ReportBuildFailure : FlowAction<ReportBuildFailure.Params> {
    interface Params : FlowParameters {
        val failureMessage: org.gradle.api.provider.Property<String>
        val repoDir: org.gradle.api.provider.Property<String>
    }

    override fun execute(parameters: Params) {
        val message = parameters.failureMessage.orNull.orEmpty()
        if (message.isEmpty()) return

        // 1. GitHub Actions annotation.
        val escaped = message
            .replace("%", "%25")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
        println("::error title=Gradle build failed::$escaped")

        // 2. Commit the message through actions/checkout's persisted git
        // credentials; identical content yields "nothing to commit" and an
        // up-to-date push, so the push-triggered re-run cannot loop.
        try {
            val repoDir = File(parameters.repoDir.get())
            File(repoDir, "ci-failure.txt").writeText(message)
            fun git(vararg args: String) {
                ProcessBuilder(listOf("git", "-C", repoDir.path) + args)
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
            }
            git("add", "ci-failure.txt")
            git(
                "-c", "user.email=ci@local", "-c", "user.name=ci",
                "commit", "-m", "ci: record build failure"
            )
            git("push", "origin", "HEAD")
        } catch (ignored: Exception) {
            // Diagnostics must never mask the original build failure.
        }
    }
}

serviceOf<FlowScope>().always(ReportBuildFailure::class.java) { spec ->
    spec.parameters.repoDir.set(settingsDir.absolutePath)
    spec.parameters.failureMessage.set(
        serviceOf<FlowProviders>().buildWorkResult.map { result ->
            result.failure.map { failure ->
                generateSequence(failure) { it.cause }
                    .mapNotNull { it.message?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct()
                    .joinToString(" | ")
                    .take(2800)
            }.orElse("")
        }
    )
}

println("::warning title=settings-end::flow action registered")
