package com.xnotes.ailasso

import com.xnotes.ailasso.core.Box
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import java.io.File

/** Shared fixtures of the formula tests: strokes at known places and a renderer that writes a stub file. */
object FormulaTestKit {
    fun stroke(vararg pts: Pair<Double, Double>, tool: Tool = Tool.PEN): Stroke =
        Stroke(tool, ToolDefaults.configFor(tool), pts.map { Sample(it.first, it.second, 1.0) }.toMutableList())

    /** Natural 4:1 formula; records what it was asked to draw. */
    class FakeRenderer(private val natural: Box? = Box(0.0, 0.0, 40.0, 10.0), private val draws: Boolean = true) : FormulaRenderer {
        val asked = ArrayList<Triple<String, Rgba, Pair<Double, Double>>>()

        override fun measure(latex: String): Box? = natural

        override fun render(latex: String, color: Rgba, placedW: Double, placedH: Double, dir: File): RenderedFormula? {
            asked += Triple(latex, color, placedW to placedH)
            if (!draws) return null
            val f = File.createTempFile("formula", ".png", dir).apply { writeBytes(byteArrayOf(1, 2, 3)); deleteOnExit() }
            return RenderedFormula(f, 120, 30)
        }
    }

    fun tempDir(): File = java.nio.file.Files.createTempDirectory("ailasso-formula").toFile().apply { deleteOnExit() }
}
