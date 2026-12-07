// CI diagnostics (temporary, removed once the build is green): raw CI logs
// are unreachable from the agent environment. Markers prove this script
// ran; BuildAdapter reports the root failure as a GitHub Actions
// annotation. Kotlin compiler errors are additionally read from the
// error logs KGP flushes by default (<rootDir>/.kotlin/errors/
// errors-*.log — projectKotlinPersistentDir defaults to ".kotlin").
println("::warning title=settings-phase::diagnostics active")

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

val repoDir = settingsDir

gradle.addBuildListener(object : org.gradle.BuildAdapter() {
    override fun buildFinished(result: org.gradle.BuildResult) {
        val root = result.failure ?: return
        val parts = linkedSetOf<String>()
        fun walk(t: Throwable, depth: Int) {
            if (depth > 6) return
            val message = t.message
            if (message != null && message.isNotBlank()) {
                parts.add(t.javaClass.name + ": " + message.trim())
            } else {
                parts.add(t.javaClass.name)
            }
            try {
                val getter = t.javaClass.methods.firstOrNull {
                    it.name == "getCauses" && it.parameterCount == 0
                }
                if (getter != null) {
                    val children = getter.invoke(t) as? Iterable<*>
                    if (children != null) {
                        for (child in children) {
                            if (child is Throwable) {
                                walk(child, depth + 1)
                            }
                        }
                    }
                }
            } catch (ignored: Exception) {
                // reflection is best-effort
            }
            val cause = t.cause
            if (cause != null && cause !== t) {
                walk(cause, depth + 1)
            }
        }
        walk(root, 0)

        // Kotlin compiler diagnostics flushed by KGP on failure
        // (projectKotlinPersistentDir defaults to <rootDir>/.kotlin).
        for (projectName in listOf("", "design", "app", "benchmark")) {
            for (parent in listOf(".kotlin", ".gradle/kotlin")) {
                val dir = if (projectName.isEmpty()) {
                    java.io.File(repoDir, "$parent/errors")
                } else {
                    java.io.File(repoDir, "$projectName/$parent/errors")
                }
                val logs = dir.listFiles { f -> f.isFile && f.name.startsWith("errors-") }
                    ?.sortedByDescending { it.lastModified() }
                    ?: continue
                for (logFile in logs.take(3)) {
                    parts.add("=== kotlin errors: ${logFile.absolutePath} ===")
                    parts.add(runCatching { logFile.readText() }.getOrDefault("(unreadable)"))
                }
            }
        }

        val detail = parts.joinToString("\n").take(30000)
        val escaped = detail
            .replace("%", "%25")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
        println("::error title=Gradle build failed::$escaped")
    }
})

println("::warning title=settings-end::listener registered")
