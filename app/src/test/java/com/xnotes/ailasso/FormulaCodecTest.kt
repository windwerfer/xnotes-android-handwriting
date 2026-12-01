package com.xnotes.ailasso

import com.xnotes.ailasso.FormulaTestKit.FakeRenderer
import com.xnotes.ailasso.FormulaTestKit.stroke
import com.xnotes.ailasso.FormulaTestKit.tempDir
import com.xnotes.ailasso.core.FormulaAlternative
import com.xnotes.core.FakeImageCodec
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.infinite.InfiniteDocument
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.format.CanvasCodec
import com.xnotes.format.DocumentCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The format change (D23): a replaced formula survives save and reload in both document kinds, old files are untouched. */
class FormulaCodecTest {
    private val paged = DocumentCodec(FakeImageCodec(), FakeTextMeasurer())
    private val canvas = CanvasCodec(FakeImageCodec(), FakeTextMeasurer())
    private val a = stroke(100.0 to 100.0, 300.0 to 140.0, 320.0 to 150.0)
    private val b = stroke(150.0 to 90.0, 250.0 to 160.0)

    private fun formula(): ImageItem {
        val alts = listOf(FormulaAlternative("x^{3}", -1.5))
        return FormulaReplacer.build(listOf(a, b), "x^{2}+\"1\"", 0.87, alts, FakeRenderer(), tempDir())!!
    }

    private fun pagedRoundTrip(doc: Document): Document {
        val out = ByteArrayOutputStream().also { paged.write(doc, it) }
        return paged.read(ByteArrayInputStream(out.toByteArray()), imageDir = Files.createTempDirectory("fc").toFile())
    }

    private fun canvasRoundTrip(doc: InfiniteDocument): InfiniteDocument {
        val out = ByteArrayOutputStream().also { canvas.write(doc, it) }
        return canvas.read(ByteArrayInputStream(out.toByteArray()), imageDir = Files.createTempDirectory("fc").toFile())
    }

    private fun assertSameFormula(original: ImageItem, back: ImageItem) {
        val want = original.formula!!
        val got = back.formula
        assertNotNull(got)
        assertEquals(want.data, got!!.data)
        assertEquals(want.ink.size, got.ink.size)
        for ((x, y) in want.ink.zip(got.ink)) {
            assertEquals(x.sampleCount, y.sampleCount)
            assertEquals(x.bounds(), y.bounds())
            assertEquals(x.tool, y.tool)
        }
        assertEquals(original.rect, back.rect)
    }

    @Test fun pagedNoteKeepsTheFormulaAndItsHiddenInk() {
        val item = formula()
        val doc = Document(mutableListOf(Page(800.0, 1000.0, mutableListOf<CanvasItem>(stroke(1.0 to 1.0, 2.0 to 2.0), item))))
        val back = pagedRoundTrip(doc).pages[0].items
        assertEquals(2, back.size)
        assertTrue(back[0] is Stroke)
        assertSameFormula(item, back[1] as ImageItem)
    }

    @Test fun canvasKeepsTheFormulaAndItsHiddenInk() {
        val item = formula()
        val doc = InfiniteDocument().also { it.add(item) }
        val back = canvasRoundTrip(doc).items.single() as ImageItem
        assertSameFormula(item, back)
    }

    @Test fun hiddenInkIsNotAnItemAfterReload() {
        val item = formula()
        val doc = Document(mutableListOf(Page(800.0, 1000.0, mutableListOf<CanvasItem>(item))))
        assertEquals(1, pagedRoundTrip(doc).pages[0].items.size)
        assertEquals(1, canvasRoundTrip(InfiniteDocument().also { it.add(item) }).itemCount)
    }

    @Test fun aPlainPictureWritesNoFormulaKeysAndReadsBackPlain() {
        val plain = ImageItem(formula().image, com.xnotes.core.geometry.Rect(0.0, 0.0, 20.0, 10.0))
        val doc = Document(mutableListOf(Page(100.0, 100.0, mutableListOf<CanvasItem>(plain))))
        val out = ByteArrayOutputStream().also { paged.write(doc, it) }
        assertTrue(!manifestOf(out.toByteArray()).contains("formula"))
        assertNull((pagedRoundTrip(doc).pages[0].items.single() as ImageItem).formula)
    }

    @Test fun reloadedFormulaRestoresLikeAFreshOne() {
        val item = formula()
        val doc = Document(mutableListOf(Page(800.0, 1000.0, mutableListOf<CanvasItem>(item))))
        val page = pagedRoundTrip(doc).pages[0]
        val back = page.items.single() as ImageItem
        val swap = com.xnotes.ailasso.core.Exchange(com.xnotes.ailasso.core.ListSpace(page.items), listOf<CanvasItem>(back), back.formula!!.ink)
        RestoreInk(swap, page, back, back.formula!!.ink).redo()
        assertEquals(2, page.items.size)
        assertTrue(page.items.all { it is Stroke })
    }

    @Test fun unreadableMetadataDegradesToAPlainPicture() {
        val item = formula()
        val doc = Document(mutableListOf(Page(800.0, 1000.0, mutableListOf<CanvasItem>(item))))
        val out = ByteArrayOutputStream().also { paged.write(doc, it) }
        val broken = rewriteManifest(out.toByteArray()) { it.replace("\"formula\":\"{", "\"formula\":\"not json {") }
        val back = paged.read(ByteArrayInputStream(broken), imageDir = Files.createTempDirectory("fc").toFile()).pages[0].items.single()
        assertNull((back as ImageItem).formula)
    }

    @Test fun anOlderReaderSkipsTheKeys() {
        // What a build without the feature does: it knows neither key and `skipValue`s them. Simulated by renaming them.
        val item = formula()
        val doc = Document(mutableListOf(Page(800.0, 1000.0, mutableListOf<CanvasItem>(item))))
        val out = ByteArrayOutputStream().also { paged.write(doc, it) }
        val renamed = rewriteManifest(out.toByteArray()) { it.replace("\"formula\":", "\"x_formula\":").replace("\"formula_ink\":", "\"x_formula_ink\":") }
        val back = paged.read(ByteArrayInputStream(renamed), imageDir = Files.createTempDirectory("fc").toFile()).pages[0].items
        assertEquals(1, back.size)
        assertNull((back[0] as ImageItem).formula)
        assertEquals(item.rect, (back[0] as ImageItem).rect)
    }

    private fun manifestOf(bundle: ByteArray): String =
        ZipInputStream(ByteArrayInputStream(bundle)).use { zis ->
            generateSequence { zis.nextEntry }.first { it.name == "manifest.json" }.let { zis.readBytes().decodeToString() }
        }

    /** The bundle with its manifest text passed through [change], every other entry copied as is. */
    private fun rewriteManifest(bundle: ByteArray, change: (String) -> String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            ZipInputStream(ByteArrayInputStream(bundle)).use { zis ->
                generateSequence { zis.nextEntry }.forEach { e ->
                    val bytes = zis.readBytes()
                    zos.putNextEntry(ZipEntry(e.name))
                    zos.write(if (e.name == "manifest.json") change(bytes.decodeToString()).toByteArray() else bytes)
                    zos.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }
}
