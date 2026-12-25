package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.StringWriter

class LogExportFormatTest {
    @Test
    fun `sensitive settings are replaced and sorted`() {
        val lines =
            LogExportFormat.settingLines(
                listOf(
                    "settings.b" to "1",
                    "settings.advanced.api_secret" to "abc",
                    "settings.advanced.api_key" to "",
                    "settings.a" to "x",
                ),
            )
        assertEquals(
            listOf(
                "settings.a=x",
                "settings.advanced.api_key=<unset>",
                "settings.advanced.api_secret=<set>",
                "settings.b=1",
            ),
            lines,
        )
    }

    @Test
    fun `secrets in log lines are masked`() {
        assertEquals("Authorization: Bearer <masked>", LogExportFormat.maskLine("Authorization: Bearer abc.def-123"))
        assertEquals("url?token=<masked>&x=1", LogExportFormat.maskLine("url?token=s3cr3t&x=1"))
        assertEquals("{\"refresh_token\":\"<masked>\"}", LogExportFormat.maskLine("{\"refresh_token\":\"r123\"}"))
        assertEquals("jwt <jwt> end", LogExportFormat.maskLine("jwt eyJhbGci.eyJzdWIi.sig_1 end"))
        assertEquals("plain line", LogExportFormat.maskLine("plain line"))
    }

    @Test
    fun `logs are merged in order and missing file tolerated`(
        @TempDir dir: File,
    ) {
        val old = dir.resolve("log.1.txt").apply { writeText("old1\nold2\n") }
        val cur = dir.resolve("log.txt").apply { writeText("new1\n") }
        val out = StringWriter()
        LogExportFormat.writeLogs(out, listOf(old, dir.resolve("missing.txt"), cur), 1_000)
        val text = out.toString()
        assertTrue(text.indexOf("old2") < text.indexOf("new1"))
        assertTrue(text.contains("===== missing.txt =====\n(brak pliku)"))
    }

    @Test
    fun `oldest content is truncated when over budget`(
        @TempDir dir: File,
    ) {
        val old = dir.resolve("log.1.txt").apply { writeText((1..10).joinToString("\n", postfix = "\n") { "old$it" }) }
        val cur = dir.resolve("log.txt").apply { writeText("new1\nnew2\n") }
        val out = StringWriter()
        LogExportFormat.writeLogs(out, listOf(old, cur), 20)
        val text = out.toString()
        assertFalse(text.contains("old1\n"))
        assertTrue(text.contains("pominieto"))
        assertTrue(text.contains("new1\nnew2\n"))
    }
}
