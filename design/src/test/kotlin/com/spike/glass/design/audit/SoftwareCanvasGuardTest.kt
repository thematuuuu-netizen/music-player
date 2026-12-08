package com.spike.glass.design.audit

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * P-021 guard: a `RuntimeShader` must never be drawn into a **software** canvas.
 *
 * ## What shipped
 *
 * `HaloGradient.kt` built `RuntimeShader(HALO_AGSL)`, assigned it to
 * `Paint.shader`, and called `Canvas(bmp).drawRect(...)` on an `ARGB_8888`
 * `Bitmap`. A `Canvas` created from a `Bitmap` is a **software** canvas, and
 * Android refuses hardware-only features on it:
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
 * ## How it works
 *
 * It reads the Kotlin sources of `:design` **and** `:app`, strips comments and
 * string literals, and fails if a file both creates a `RuntimeShader` and
 * rasterises into a bitmap-backed canvas. That is the shape of the defect: the
 * shader and the software target have to meet in one place.
 *
 * The stripping is a small hand-written scanner, not a pile of regexes. A regex
 * written blind against a dialect I cannot execute locally already failed in CI
 * once; a character scanner has no dialect.
 *
 * ## Limits
 *
 * It is a source-shape check, not a proof about runtime behaviour. It cannot see
 * a shader created in one file and drawn in another through a property, nor a
 * software canvas reached inside a library. `docs/audits/software-canvas-audit.md`
 * is the manual audit that covers those.
 *
 * It fails — never skips — when it cannot find its inputs: a guard that quietly
 * does nothing is worse than no guard.
 */
class SoftwareCanvasGuardTest {

    /**
     * `::notice::`, never `::error::`: an error workflow command fails the step
     * by itself, so reporting would turn a green guard red.
     *
     * The job log lives on blob storage that is not reachable from every
     * environment this is maintained in; step stdout does become a commit
     * annotation, so diagnostics go there.
     */
    private fun report(message: String) {
        println("::notice::P-021 guard: $message")
    }

    /**
     * The repo root.
     *
     * `design/build.gradle.kts` passes it in as `glass.repoRoot`, because a test
     * task's working directory is a Gradle detail, not a contract. The cwd
     * candidates remain so the test also runs from an IDE.
     */
    private fun repoRoot(): File {
        val fromBuild = System.getProperty("glass.repoRoot")
        val candidates = ArrayList<File>()
        if (fromBuild != null) candidates.add(File(fromBuild))
        candidates.add(File(".."))      // design/ -> repo root
        candidates.add(File("."))       // repo root
        candidates.add(File("../.."))   // a deeper working directory
        for (candidate in candidates) {
            if (File(candidate, "settings.gradle.kts").isFile) return candidate.canonicalFile
        }
        fail(
            "Could not locate the repo root. Tried: " + candidates.joinToString { it.absolutePath } +
                " (cwd ${File(".").canonicalPath}, glass.repoRoot=$fromBuild). " +
                "The P-021 guard needs :app sources; refusing to pass without them.",
        )
        error("unreachable")
    }

    private fun sourceFiles(): List<File> {
        val root = repoRoot()
        val dirs = listOf(File(root, "app/src/main/kotlin"), File(root, "design/src/main/kotlin"))
        val files = ArrayList<File>()
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            dir.walkTopDown().forEach { if (it.isFile && it.extension == "kt") files.add(it) }
        }
        report("scanned ${files.size} files under ${dirs.size} source roots at ${root.path}")
        if (files.isEmpty()) {
            fail("No Kotlin sources found under $dirs — the guard cannot verify anything.")
        }
        return files
    }

    /**
     * Removes comments and string/char literals, so prose about shaders (this
     * file's own KDoc quotes the crash) is not scanned and an AGSL body embedded
     * as a string cannot be mistaken for Kotlin code.
     *
     * A single left-to-right pass. Unterminated literals simply run to the end,
     * which is safe: it can only remove text, never invent a match.
     */
    private fun stripNoise(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        val n = source.length
        while (i < n) {
            val c = source[i]
            val next = if (i + 1 < n) source[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    while (i < n && source[i] != '\n') i++
                }
                c == '/' && next == '*' -> {
                    i += 2
                    while (i + 1 < n && !(source[i] == '*' && source[i + 1] == '/')) i++
                    i += 2
                }
                c == '"' && i + 2 < n && source[i + 1] == '"' && source[i + 2] == '"' -> {
                    // Triple-quoted string: runs to the next """ (no escapes).
                    i += 3
                    while (i + 2 < n && !(source[i] == '"' && source[i + 1] == '"' && source[i + 2] == '"')) i++
                    i += 3
                    out.append("\"\"")
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    i++
                    while (i < n && source[i] != quote) {
                        if (source[i] == '\\') i++   // skip the escaped character
                        i++
                    }
                    i++
                    out.append(if (quote == '"') "\"\"" else "''")
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** A `RuntimeShader` is constructed in this text. */
    private fun createsRuntimeShader(code: String) = code.contains("RuntimeShader")

    /**
     * A bitmap-backed (software) canvas is rasterised in this text.
     *
     * `Canvas(x)` anywhere is the shape that shipped; `createBitmap` in the same
     * file is how the bitmap it wrapped was made. Requiring both keeps ordinary
     * `Canvas(drawScope)`-style usage from tripping it.
     */
    private fun drawsIntoSoftwareCanvas(code: String) =
        code.contains("Canvas(") && code.contains("createBitmap")

    @Test
    fun noFileDrawsARuntimeShaderIntoABitmapCanvas() {
        val files = sourceFiles()
        val shaderFiles = ArrayList<String>()
        val offenders = ArrayList<String>()
        for (file in files) {
            val code = try {
                stripNoise(file.readText())
            } catch (t: Throwable) {
                report("could not read ${file.path}: ${t::class.java.name}: ${t.message}")
                throw t
            }
            if (!createsRuntimeShader(code)) continue
            shaderFiles.add(file.name)
            if (drawsIntoSoftwareCanvas(code)) offenders.add(file.path)
        }
        report(
            "shader files = ${shaderFiles.size} ${shaderFiles} ; offenders = ${offenders.size} $offenders",
        )
        assertTrue(
            "These files create a RuntimeShader and also draw into a bitmap-backed " +
                "(software) Canvas. Android throws 'Software rendering doesn't support " +
                "RuntimeShader' at draw time and the process dies (P-021). Draw the " +
                "shader through Compose (ShaderBrush in a DrawScope) or a RenderEffect " +
                "instead, or move the software raster into a separate file that has no " +
                "shader. Offenders: $offenders",
            offenders.isEmpty(),
        )
        // The scan must see the shader that does exist, or the assert above
        // passes vacuously because it is looking at the wrong tree.
        assertTrue(
            "Expected at least one file creating a RuntimeShader (HaloGradient.kt); " +
                "finding none means the scan is blind, not that the tree is clean.",
            shaderFiles.isNotEmpty(),
        )
    }

    @Test
    fun selfTestCatchesTheShippedPattern() {
        val shipped = """
            val program = RuntimeShader(HALO_AGSL)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            paint.shader = program
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        """
        val code = stripNoise(shipped)
        val caught = createsRuntimeShader(code) && drawsIntoSoftwareCanvas(code)
        report("self-test shipped pattern caught = $caught")
        assertTrue("the guard must catch the pattern that shipped", caught)
    }

    @Test
    fun selfTestAcceptsTheFixedPattern() {
        val fixed = """
            val program = RuntimeShader(HALO_AGSL)
            val brush = object : ShaderBrush() {
                override fun createShader(size: Size) = program
            }
            scope.drawRect(brush = brush)
        """
        val code = stripNoise(fixed)
        val falsePositive = drawsIntoSoftwareCanvas(code)
        report("self-test fixed pattern false-positive = $falsePositive")
        assertTrue("the fixed pattern creates a shader", createsRuntimeShader(code))
        assertTrue("the fixed pattern must not look like a software raster", !falsePositive)
    }

    @Test
    fun selfTestIgnoresCommentsAndStrings() {
        val prose = """
            // Old code did Canvas(bmp) with a RuntimeShader — do not repeat it.
            /** Canvas(bmp) plus RuntimeShader(HALO_AGSL) was the crash. */
            val s = "Bitmap.createBitmap and Canvas(bmp) and RuntimeShader"
            val q = 'C'
            val safe = 1
        """
        val code = stripNoise(prose)
        val sawShader = createsRuntimeShader(code)
        report("self-test prose leaks a shader = $sawShader")
        assertTrue("comments and strings must not create a shader", !sawShader)
    }
}
