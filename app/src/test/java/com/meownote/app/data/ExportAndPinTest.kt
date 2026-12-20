package com.meownote.app.data

import com.meownote.app.pin.PinNotifier
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

class ExportAndPinTest {
    private fun note(id: Long, text: String, day: Int) =
        Note(id, text, LocalDateTime.of(2026, 12, day, 9, 0), LocalDateTime.of(2026, 12, day, 10, 0), 0)

    @Test fun titleIsFirstLine() =
        assertEquals("買い物" to "牛乳\n卵", PinNotifier.splitTitle("買い物\n  牛乳\n卵  "))

    @Test fun titleSkipsLeadingBlankLines() =
        assertEquals("メモ" to "", PinNotifier.splitTitle("\n\n メモ \n"))

    @Test fun checklistUsesBoxes() =
        assertEquals("☐ 牛乳" to "☑ 卵", PinNotifier.splitTitle("- [ ] 牛乳\n- [x] 卵"))

    @Test fun textUsesCrlf() {
        val out = ByteArrayOutputStream()
        TextExport.writeText(out, "a\nb\r\nc")
        assertArrayEquals("a\r\nb\r\nc".toByteArray(), out.toByteArray())
    }

    @Test fun zipNamesAreNumberedPerDay() {
        val out = ByteArrayOutputStream()
        TextExport.writeZip(out, listOf(note(1, "x", 5), note(2, "y\nz", 5), note(3, "w", 6)), SortOrder.UPDATED_DESC)
        val names = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                names += e.name
                bodies += zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertEquals(listOf("MeowNote_20261205.txt", "MeowNote_20261205 (1).txt", "MeowNote_20261206.txt"), names)
        assertEquals("y\r\nz", bodies[1])
    }
}
