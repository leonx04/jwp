package com.jwp.app.feature.backup.files

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class IvyFileReaderTest {
    private val json = """{"accounts":[],"transactions":[{"title":"Phở bò"}]}"""

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `doc UTF-8 co va khong co BOM`() {
        assertEquals(json, IvyFileReader.readText(json.toByteArray(Charsets.UTF_8)))
        assertEquals(json, IvyFileReader.readText(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + json.toByteArray()))
    }

    @Test
    fun `doc UTF-16 BE va LE co BOM va khong BOM`() {
        assertEquals(json, IvyFileReader.readText(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + json.toByteArray(Charsets.UTF_16BE)))
        assertEquals(json, IvyFileReader.readText(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + json.toByteArray(Charsets.UTF_16LE)))
        assertEquals(json, IvyFileReader.readText(json.toByteArray(Charsets.UTF_16BE)))
        assertEquals(json, IvyFileReader.readText(json.toByteArray(Charsets.UTF_16LE)))
    }

    @Test
    fun `lay file json lon nhat trong zip`() {
        val bytes = zip(
            "readme.txt" to "hi".toByteArray(),
            "small.json" to "{}".toByteArray(),
            "backup.json" to json.toByteArray(Charsets.UTF_16BE),
        )
        assertEquals(json, IvyFileReader.readText(bytes))
    }

    @Test
    fun `zip khong co json thi bao loi`() {
        assertThrows(IllegalArgumentException::class.java) {
            IvyFileReader.readText(zip("a.txt" to "x".toByteArray()))
        }
    }

    @Test
    fun `file rong khong lam hong`() {
        assertEquals("", IvyFileReader.readText(ByteArray(0)))
    }
}
