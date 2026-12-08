package com.spike.glass.design.audit

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * P-021 guard: a `RuntimeShader` must never be drawn into a **software**
 * canvas.
 *
 * ## What shipped
 *
 * `HaloGradient.kt` built `RuntimeShader(HALO_AGSL)`, assigned it to
 * `Paint.shader`, and called `Canvas(bmp).drawRect(...)` on an
 * `ARGB_8888` `Bitmap`. A `Canvas` created from a `Bitmap` is a **software**
 * canvas, and Android refuses hardware-only features on it:
 *
 * ```
 * java.lang.IllegalArgumentException:
 *     Software rendering doesn't support RuntimeShader
 *   at android.graphics.BaseCanvas.throwIfHasHwFeaturesInSwMode
 *   at android.graphics.BaseCanvas.drawRect
 * ```
 *
 * That is the launch crash. The dock composes the no-cover mini player on the
 * first frame, so the process died while drawing frame one.
 *
 * ## What this test does
 *
 * It reads the Kotlin sources of `:design` **and** `:app`, strips comments and
 * string literals, and fails if any file both creates a `RuntimeShader` and
 * rasterises into a bitmap-backed canvas in the same file. That is the shape of
 * the defect: the shader and the software target have to meet in one place.
 *
 * It is a **source-shape check**, not a proof about runtime behaviour. It
 * cannot see a shader created in one file and drawn in another through a
 * property, and it cannot see a software canvas reached through a library. See
 * `docs/audits/software-canvas-audit.md` for the manual audit that covers those.
 *
 * ## Why the path resolution is strict
 *
 * The `:app` sources are in a sibling module, so the path is resolved relative
 * to the test's working directory (Gradle runs tests from the project dir,
 * `design/`). If no candidate path exists the test **fails** rather than
 * skipping: a guard that silently does nothing is worse than no guard.
 */
class SoftwareCanvasGuardTest {

    /**
     * Reports what the scan saw through a GitHub workflow command, so the state
     * is visible in the run's annotations. Test output otherwise lives in the
     * job log, which is not always reachable from where this is maintained; an
     * annotation is attached to the commit itself.
     */
    private fun report(message: String) {
        // `::notice::`, never `::error::`: an error workflow command fails the
        // step by itself, which would turn a green guard red just for talking.
        println("::notice::P-021 guard: $message")
    }

    /**
     * The repo root.
     *
     * `design/build.gradle.kts` passes it in as `glass.repoRoot`, because the
     * test task's working directory is a Gradle detail, not a contract — the
     * first version of this guard guessed it and failed. The cwd candidates stay
     * as a fallback so the test also runs from an IDE.
     */
    private fun repoRoot(): File {
        val fromBuild = System.getProperty("glass.repoRoot")
        val candidates = buildList {
            if (fromBuild != null) add(File(fromBuild))
            add(File(".."))      // design/ -> repo root
            add(File("."))       // repo root
            add(File("../.."))   // a deeper working directory
        }
        for (candidate in candidates) {
            if (File(candidate, "settings.gradle.kts").isFile) return candidate.canonicalFile
        }
        fail(
            "Could not locate the repo root. Tried: " +
                candidates.joinToString { it.absolutePath } +
                " (cwd ${File(".").canonicalPath}, glass.repoRoot=$fromBuild). " +
                "The P-021 guard needs :app sources; refusing to pass without them.",
        )
        error("unreachable")
    }

    private fun sourceFiles(): List<File> {
        try {
            val root = repoRoot()
            val dirs = listOf(
                File(root, "app/src/main/kotlin"),
                File(root, "design/src/main/kotlin"),
            )
            report("dirs: " + dirs.joinToString { "${it.path} isDirectory=${it.isDirectory}" })
            val files = dirs.filter { it.isDirectory }
                .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            if (files.isEmpty()) {
                fail("No Kotlin sources found under $dirs — the guard cannot verify anything.")
            }
            return files
        } catch (t: Throwable) {
            // The guard must never fail silently or vaguely: an unreadable scan
            // is itself a defect, and the message has to say which step broke.
            report("scan failed: ${t::class.java.name}: ${t.message}")
            throw t
        }
    }

    /**
     * Removes comments and string/char literals so that prose about shaders
     * (including this file's own KDoc quoting the crash) is not scanned, and so
     * that an AGSL body cannot be mistaken for Kotlin code.
     */
    private fun stripNoise(source: String): String {
        val noBlockComments = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL).replace(source, " ")
        val noTripleQuotes = Regex("\"\"\"(?s).*?\"\"\"").replace(noBlockComments, "\"\"")
        val noStrings = Regex(""""(?:\\.|[^"\\])*""").replace(noTripleQuotes, "\"\"")
        val noChars = Regex("""'(?:\\.|[^'\\])'""").replace(noStrings, "''")
        return noChars.lineSequence().joinToString("\n") { it.substringBefore("//") }
    }

    /** Creates a RuntimeShader (any spelling: `RuntimeShader(` / `RuntimeShader (`). */
    private val createsRuntimeShader = Regex("""\bRuntimeShader\s*\(""")

    /**
     * Rasterises into a bitmap-backed canvas. Both spellings that shipped or
     * could ship: `Canvas(bitmap)` anywhere, and `Bitmap.createBitmap` in the
     * same file (which is how the bitmap was made).
     */
    private val softwareCanvas = Regex("""\bCanvas\s*\(\s*\w+\s*\)""")

    private val makesBitmap = Regex("""\bBitmap\s*\.\s*createBitmap\s*\(""")

    @Test
    fun noFileDrawsARuntimeShaderIntoABitmapCanvas() {
        val files = sourceFiles()
        val withShaders = files.filter { createsRuntimeShader.containsMatchIn(stripNoise(it.readText())) }
        report("scanned ${files.size} files, ${withShaders.size} create a RuntimeShader: " +
            withShaders.joinToString { it.name })
        val offenders = mutableListOf<String>()
        for (file in files) {
            val code = stripNoise(file.readText())
            if (!createsRuntimeShader.containsMatchIn(code)) continue
            val hasSoftwareCanvas = softwareCanvas.containsMatchIn(code) && makesBitmap.containsMatchIn(code)
            if (hasSoftwareCanvas) {
                offenders += file.path
            }
        }
        report("offenders = ${offenders.size}")
        assertTrue(
            "These files create a RuntimeShader and also draw into a bitmap-backed " +
                "(software) Canvas. Android throws 'Software rendering doesn't support " +
                "RuntimeShader' at draw time and the process dies (P-021). Draw the " +
                "shader through Compose (ShaderBrush in a DrawScope) or a RenderEffect " +
                "instead, or move the software raster into a separate file that has no " +
                "shader. Offenders:\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    /** The scan must actually find the current shader sites, or it is blind. */
    @Test
    fun theScanSeesTheShaderThatExists() {
        report("repo root = ${repoRoot().absolutePath}")
        val withShaders = sourceFiles().filter { createsRuntimeShader.containsMatchIn(stripNoise(it.readText())) }
        assertTrue(
            "Expected at least one file creating a RuntimeShader (HaloGradient.kt). " +
                "If the scan finds none it is not looking at the right sources and the " +
                "guard above would pass vacuously.",
            withShaders.isNotEmpty(),
        )
    }

    /** Self-test: the shipped pattern must be caught. */
    @Test
    fun catchesTheShippedPattern() {
        report("self-test: shipped pattern")
        val shipped = """
            val program = RuntimeShader(HALO_AGSL)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            paint.shader = program
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        """
        val code = stripNoise(shipped)
        assertTrue(
            "the guard must catch the shipped pattern",
            createsRuntimeShader.containsMatchIn(code) &&
                softwareCanvas.containsMatchIn(code) &&
                makesBitmap.containsMatchIn(code),
        )
    }

    /** Self-test: the fixed pattern must pass. */
    @Test
    fun acceptsTheFixedPattern() {
        report("self-test: fixed pattern")
        val fixed = """
            val program = RuntimeShader(HALO_AGSL)
            val brush = object : ShaderBrush() {
                override fun createShader(size: Size) = program
            }
            scope.drawRect(brush = brush)
        """
        val code = stripNoise(fixed)
        assertTrue("the fixed pattern creates a shader", createsRuntimeShader.containsMatchIn(code))
        assertTrue(
            "the fixed pattern must have no bitmap canvas",
            !(softwareCanvas.containsMatchIn(code) && makesBitmap.containsMatchIn(code)),
        )
    }

    /** A comment mentioning the bad pattern must not fail the guard. */
    @Test
    fun ignoresCommentsAndStrings() {
        report("self-test: comments and strings")
        val prose = """
            // Old code did Canvas(bmp) with a RuntimeShader — do not repeat it.
            /** Canvas(bmp) plus RuntimeShader(HALO_AGSL) was the crash. */
            val s = "Bitmap.createBitmap and Canvas(bmp) and RuntimeShader("
            val safe = 1
        """
        val code = stripNoise(prose)
        assertTrue("comment must not create a shader", !createsRuntimeShader.containsMatchIn(code))
    }
}
