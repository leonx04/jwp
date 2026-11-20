package com.jwp.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Đảm bảo mọi chuỗi giao diện có đủ ở cả tiếng Việt (gốc) và tiếng Anh,
 * và dùng cùng số tham số định dạng (%1$s...). Thiếu bản dịch là lỗi biên dịch, không phải lỗi lúc chạy.
 */
class StringsParityTest {
    private val resDir = File("src/main/res")

    private fun load(folder: String): Map<String, String> {
        val file = File(resDir, "$folder/strings.xml")
        assertTrue("Không thấy ${file.absolutePath}", file.exists())
        val pattern = Regex("""<string name="([a-z0-9_]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        return pattern.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun placeholders(text: String): List<String> =
        Regex("""%\d+\$[sd]""").findAll(text).map { it.value }.sorted().toList()

    @Test
    fun `tieng Anh co du va khong thua key so voi tieng Viet`() {
        val vi = load("values")
        val en = load("values-en")
        assertEquals("Key thiếu trong values-en", emptySet<String>(), vi.keys - en.keys)
        assertEquals("Key thừa trong values-en", emptySet<String>(), en.keys - vi.keys)
    }

    @Test
    fun `cung so tham so dinh dang giua hai ngon ngu`() {
        val vi = load("values")
        val en = load("values-en")
        for ((key, viText) in vi) {
            assertEquals("Tham số khác nhau ở '$key'", placeholders(viText), placeholders(en.getValue(key)))
        }
    }

    @Test
    fun `khong co chuoi rong`() {
        for (folder in listOf("values", "values-en")) {
            load(folder).forEach { (key, value) ->
                assertTrue("'$key' rỗng trong $folder", value.isNotBlank())
            }
        }
    }
}
