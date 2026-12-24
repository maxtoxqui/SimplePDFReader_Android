package com.simpleopen.reader.engine

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineConverterEngineTest {

    @Test
    fun buildDocxBytes_containsStandardOpenXmlEntries() {
        val bytes = OfflineConverterEngine.buildDocxBytes(
            listOf("Hello World", "Second Page")
        )
        assertTrue(bytes.isNotEmpty())

        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries.add(entry.name)
                zis.closeEntry()
            }
        }

        assertTrue(entries.contains("[Content_Types].xml"))
        assertTrue(entries.contains("_rels/.rels"))
        assertTrue(entries.contains("word/_rels/document.xml.rels"))
        assertTrue(entries.contains("word/styles.xml"))
        assertTrue(entries.contains("word/document.xml"))
    }

    @Test
    fun buildAndParseDocxRoundTrip_preservesUnicodeXmlEscapingAndPageBreaks() {
        val page1 = "¡Hola! Año 2026 & <tag> \"doble\" 'simple'\nSegunda línea con ñ, áéíóú, €."
        val page2 = "Página dos con café y pingüino."

        val bytes = OfflineConverterEngine.buildDocxBytes(listOf(page1, page2))
        val parsed = OfflineConverterEngine.parseDocxBlocksFromZip(bytes)

        val paragraphs = parsed.blocks.filterIsInstance<OfflineConverterEngine.DocxBlock.Paragraph>()
        val breaks = parsed.blocks.filterIsInstance<OfflineConverterEngine.DocxBlock.PageBreak>()

        assertEquals(1, breaks.size)
        assertEquals(3, paragraphs.size)
        assertEquals("¡Hola! Año 2026 & <tag> \"doble\" 'simple'", paragraphs[0].runs.joinToString("") { it.text })
        assertEquals("Segunda línea con ñ, áéíóú, €.", paragraphs[1].runs.joinToString("") { it.text })
        assertEquals("Página dos con café y pingüino.", paragraphs[2].runs.joinToString("") { it.text })
    }

    @Test
    fun parseDocxBlocksFromZip_parsesHeadingsStylesListsTablesAndImages() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/>
            </Relationships>
        """.trimIndent()

        val docXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document
              xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Chapter One</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Bold </w:t></w:r>
                  <w:r><w:rPr><w:i/><w:b w:val="0"/></w:rPr><w:t>Italic</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr>
                    <w:numPr><w:ilvl w:val="1"/><w:numId w:val="1"/></w:numPr>
                  </w:pPr>
                  <w:r><w:t>Nested bullet</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Col A</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Col B</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>100</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>200</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                <w:p>
                  <w:r>
                    <w:drawing>
                      <a:blip r:embed="rId2"/>
                    </w:drawing>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val zipBytes = buildZip(
            mapOf(
                "word/_rels/document.xml.rels" to relsXml.toByteArray(Charsets.UTF_8),
                "word/document.xml" to docXml.toByteArray(Charsets.UTF_8),
                "word/media/image1.png" to fakePng
            )
        )

        val parsed = OfflineConverterEngine.parseDocxBlocksFromZip(zipBytes)
        assertEquals(5, parsed.blocks.size)

        val heading = parsed.blocks[0] as OfflineConverterEngine.DocxBlock.Heading
        assertEquals(1, heading.level)
        assertEquals("Chapter One", heading.runs.joinToString("") { it.text })

        val styledPara = parsed.blocks[1] as OfflineConverterEngine.DocxBlock.Paragraph
        assertEquals(2, styledPara.runs.size)
        assertTrue(styledPara.runs[0].bold)
        assertTrue(!styledPara.runs[0].italic)
        assertTrue(!styledPara.runs[1].bold)
        assertTrue(styledPara.runs[1].italic)

        val listItem = parsed.blocks[2] as OfflineConverterEngine.DocxBlock.ListItem
        assertEquals(1, listItem.level)
        assertEquals("Nested bullet", listItem.runs.joinToString("") { it.text })

        val table = parsed.blocks[3] as OfflineConverterEngine.DocxBlock.Table
        assertEquals(listOf(listOf("Col A", "Col B"), listOf("100", "200")), table.rows)

        val image = parsed.blocks[4] as OfflineConverterEngine.DocxBlock.Image
        assertEquals("word/media/image1.png", image.mediaPath)
        assertArrayEquals(fakePng, parsed.media[image.mediaPath])
    }

    @Test(expected = IOException::class)
    fun parseDocxBlocksFromZip_missingDocumentXml_throwsIOException() {
        val zipBytes = buildZip(mapOf("readme.txt" to "not a docx".toByteArray()))
        OfflineConverterEngine.parseDocxBlocksFromZip(zipBytes)
    }

    @Test
    fun escapeXml_escapesSpecialCharsAndStripsIllegalControlChars() {
        val raw = "A & B < C > D \"E\" 'F'\u0000\u000B\t\n"
        val escaped = OfflineConverterEngine.escapeXml(raw)
        assertEquals("A &amp; B &lt; C &gt; D &quot;E&quot; &apos;F&apos;\t\n", escaped)
    }

    @Test
    fun sanitizeBaseFileName_stripsExtensionAndUnsafeChars() {
        assertEquals("Report_2026", OfflineConverterEngine.sanitizeBaseFileName("Report 2026.pdf"))
        assertEquals("document", OfflineConverterEngine.sanitizeBaseFileName("   "))
        assertEquals("my_file_name", OfflineConverterEngine.sanitizeBaseFileName("my/file:name*.pdf"))
    }

    @Test
    fun normalizeExtractedParagraphs_joinsLinesWithinParagraphsAndPreservesBreaks() {
        val raw = "Line one\nline two\n\nSecond paragraph\ncontinues here."
        val normalized = OfflineConverterEngine.normalizeExtractedParagraphs(raw)
        assertEquals("Line one line two\n\nSecond paragraph continues here.", normalized)
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
