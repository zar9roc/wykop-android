package io.github.wykopmobilny.kotlin

import java.io.File
import java.io.Writer

object LogExportFormat {
    private val sensitiveKey = Regex("api_key|api_secret|token|secret|password|cookie", RegexOption.IGNORE_CASE)

    private val secretPatterns =
        listOf(
            Regex("(?i)(bearer\\s+)[^\\s\"',;]+") to "$1<masked>",
            Regex("(?i)(\\b[a-z_]*(?:token|jwt|secret|password)\"?\\s*[=:]\\s*\"?)[^\\s\"',;&}]+") to "$1<masked>",
            Regex("\\beyJ[A-Za-z0-9_-]+(?:\\.[A-Za-z0-9_-]+){1,2}") to "<jwt>",
        )

    fun settingLines(entries: List<Pair<String, String>>): List<String> =
        entries
            .sortedBy { it.first }
            .map { (key, value) ->
                val shown =
                    if (sensitiveKey.containsMatchIn(key)) {
                        if (value.isBlank()) "<unset>" else "<set>"
                    } else {
                        maskLine(value)
                    }
                "$key=$shown"
            }

    fun maskLine(line: String): String = secretPatterns.fold(line) { acc, (regex, replacement) -> regex.replace(acc, replacement) }

    fun writeLogs(
        out: Writer,
        files: List<File>,
        budgetBytes: Long,
    ) {
        val sizes = files.map { runCatching { if (it.exists()) it.length() else 0L }.getOrDefault(0L) }
        var excess = (sizes.sum() - budgetBytes).coerceAtLeast(0L)
        var written = 0L
        files.forEachIndexed { index, file ->
            out.write("===== ${file.name} =====\n")
            val toSkip = minOf(excess, sizes[index])
            excess -= toSkip
            if (toSkip > 0) out.write("[pominieto ok. $toSkip bajtow najstarszych logow - limit eksportu]\n")
            val result =
                runCatching {
                    var skipped = 0L
                    file.bufferedReader().useLines { lines ->
                        for (line in lines) {
                            val bytes = line.toByteArray().size + 1L
                            if (skipped < toSkip) {
                                skipped += bytes
                                continue
                            }
                            if (written + bytes > budgetBytes) {
                                out.write("[obcieto - limit eksportu]\n")
                                break
                            }
                            out.write(maskLine(line))
                            out.write("\n")
                            written += bytes
                        }
                    }
                }
            if (result.isFailure) out.write("(brak pliku)\n")
            out.write("\n")
        }
    }
}
