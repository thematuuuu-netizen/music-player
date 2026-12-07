// CI diagnostics (temporary, removed once the build is green): raw CI logs
// are unreachable from the agent environment. Markers prove this script
// ran. Two channels report the failure:
//   1. an OutputEventListener on Gradle's logging bus — the Kotlin
//      compiler's `e:`/`w:` lines travel through logger.error/warn and
//      would otherwise only exist in the unreadable step log;
//   2. BuildAdapter.buildFinished — the root exception chain as a
//      GitHub Actions annotation (::error:: lines become annotations,
//      readable via the check-runs API).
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
val capturedKotlin = StringBuilder()

var attachedListener: org.gradle.internal.logging.events.OutputEventListener? = null
try {
    val gradleInternal = gradle as org.gradle.api.internal.GradleInternal
    val manager = gradleInternal.services
        .get(org.gradle.internal.logging.sink.OutputEventListenerManager::class.java)
    val listener = object : org.gradle.internal.logging.events.OutputEventListener {
        override fun onOutput(event: org.gradle.internal.logging.events.OutputEvent) {
            if (event !is org.gradle.internal.logging.events.LogEvent) return
            val message = event.message ?: return
            if (message.startsWith("e:") || message.startsWith("w:")) {
                synchronized(capturedKotlin) {
                    if (capturedKotlin.length < 40000) {
                        capturedKotlin.append(message).append('\n')
                    }
                }
            }
        }
    }
    manager.setListener(listener)
    attachedListener = listener
    println("::warning title=log-bus::listener attached")
} catch (t: Throwable) {
    println("::warning title=log-bus::attach failed: " + t.javaClass.name + ": " + t.message)
}

gradle.addBuildListener(object : org.gradle.BuildAdapter() {
    override fun buildFinished(result: org.gradle.BuildResult) {
        attachedListener?.let { l ->
            try {
                val gradleInternal = gradle as org.gradle.api.internal.GradleInternal
                gradleInternal.services
                    .get(org.gradle.internal.logging.sink.OutputEventListenerManager::class.java)
                    .removeListener(l)
            } catch (ignored: Throwable) {
                // best-effort cleanup
            }
        }

        val root = result.failure
        val parts = linkedSetOf<String>()
        synchronized(capturedKotlin) {
            if (capturedKotlin.isNotEmpty()) {
                parts.add("=== kotlin compiler output ===")
                parts.add(capturedKotlin.toString().trim())
            }
        }
        if (root != null) {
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
        }

        // Kotlin compiler error logs, if KGP wrote any (best-effort).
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

        val detail = parts.joinToString("\n").take(45000)
        val escaped = detail
            .replace("%", "%25")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
        println("::error title=Gradle build failed::$escaped")
    }
})

println("::warning title=settings-end::listener registered")
