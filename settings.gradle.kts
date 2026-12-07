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
// stream is unavailable. Surfaces the root failure message when the build
// ends in an error. Public Gradle API (`Gradle.buildFinished`); configuration
// cache is not enabled in this project.
gradle.buildFinished { result ->
    result.failure?.let { failure ->
        val detail = generateSequence(failure) { it.cause }
            .mapNotNull { it.message?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .joinToString(" | ")
            .take(3000)
        val escaped = detail
            .replace("%", "%25")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
        println("::error title=Gradle build failed::$escaped")
    }
}
