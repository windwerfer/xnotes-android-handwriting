package com.xnotes.ailasso.core.cli

import com.xnotes.ailasso.core.InkPoint
import com.xnotes.ailasso.core.InkStroke
import com.xnotes.ailasso.core.MiniJson
import com.xnotes.ailasso.core.OnnxRecognizer
import com.xnotes.ailasso.core.RecognitionInput
import com.xnotes.ailasso.core.RgbImage
import com.xnotes.ailasso.core.StrokeColourRenderer
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/**
 * `recognize strokes.json out.png [modelDir]`: renders the strokes (`[[[x,y],...],...]`) to the colour PNG the model
 * sees and, with a model dir, prints the LaTeX and the confidence. Gradle: `:ailasso:core:recognize --args="..."`.
 */
fun main(args: Array<String>) {
    if (args.size !in 2..3) {
        System.err.println("usage: recognize strokes.json out.png [modelDir]")
        exitProcess(2)
    }
    val strokes = readStrokes(File(args[0]).readText())
    writePng(StrokeColourRenderer.render(strokes), File(args[1]))
    println("wrote ${args[1]} (${strokes.size} strokes)")
    if (args.size == 3) {
        OnnxRecognizer.open(File(args[2])).use { rec ->
            val r = rec.recognizeBlocking(RecognitionInput(strokes))
            println("latex: ${r.latex}")
            println("confidence: ${"%.3f".format(r.confidence)} (meanLogProb ${"%.3f".format(r.meanLogProb)})")
        }
    }
}

fun readStrokes(json: String): List<InkStroke> = MiniJson.list(MiniJson.parse(json)).map { s ->
    InkStroke(
        MiniJson.list(s).map {
            val p = MiniJson.list(it)
            InkPoint((p[0] as Double).toFloat(), (p[1] as Double).toFloat())
        },
    )
}

private fun writePng(img: RgbImage, file: File) {
    val out = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until img.height) {
        for (x in 0 until img.width) {
            val i = (y * img.width + x) * 3
            val rgb =
                ((img.data[i].toInt() and 0xff) shl 16) or ((img.data[i + 1].toInt() and 0xff) shl 8) or (img.data[i + 2].toInt() and 0xff)
            out.setRGB(x, y, rgb)
        }
    }
    ImageIO.write(out, "png", file)
}
