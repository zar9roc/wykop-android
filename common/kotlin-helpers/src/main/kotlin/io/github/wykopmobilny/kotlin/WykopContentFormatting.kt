package io.github.wykopmobilny.kotlin

private val italicRegex =
    Regex("(?<![\\p{L}\\p{N}_@#])_(?=[^\\s_])(.+?)(?<=[^\\s_])_(?![\\p{L}\\p{N}_])")

// URL konczy sie tez na zescapowanym "<" / ">" (&lt; / &gt;) - inaczej "<https://x.pl>"
// dalby link z doklejonym "&gt;".
private const val URL_PATTERN = "https?://(?:(?!&[lg]t;)[^\\s<>\"])+"

private val urlRegex = Regex(URL_PATTERN)

/**
 * Tresc z API v3 to markdown, NIE HTML: "<" i ">" przychodza surowe (cytat to linia
 * zaczynajaca sie od ">"). Bez escapowania Html.fromHtml bral "<cokolwiek>" - a nawet
 * samotne "<" - za znacznik i tekst znikal. "&" zostawiamy: API przysyla encje
 * (np. "&#39;"), ktore parser ma dalej dekodowac.
 */
private fun String.escapeAngleBrackets() = replace("<", "&lt;").replace(">", "&gt;")

private val htmlEntityRegex = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp);")

/**
 * Czysty tekst z API (tytul/opis znaleziska, zajawki powiadomien) -> tekst do wyswietlenia.
 * Taki tekst nie zawiera znacznikow, tylko encje (np. "&#39;"), wiec zamiast Html.fromHtml
 * (ktory bral surowe "<cos>" za znacznik i gubil tekst) dekodujemy same encje.
 */
fun String.decodeHtmlEntities(): String {
    if ('&' !in this) return this
    return htmlEntityRegex.replace(this) { match ->
        when (val entity = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val code =
                    if (entity[1] == 'x' || entity[1] == 'X') entity.substring(2).toIntOrNull(16) else entity.substring(1).toIntOrNull()
                code?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) } ?: match.value
            }
        }
    }
}

/**
 * Converts Wykop v3 markdown-like content to HTML for display.
 * Handles: line breaks, **bold**, _italic_, `code`, [text](url),
 * spoilers (lines starting with !), and quotes (lines starting with >).
 */
fun String.convertWykopContentToHtml(): String {
    if (isBlank()) return this

    // Extract code blocks first to protect their content from formatting
    val codeBlocks = mutableListOf<String>()
    val withCodePlaceholders =
        Regex("`([^`]+)`").replace(this) { match ->
            codeBlocks.add(match.groupValues[1])
            "\u0000CODE${codeBlocks.size - 1}\u0000"
        }

    // Process line by line for block-level elements
    val lines = withCodePlaceholders.split("\n")
    val htmlLines = mutableListOf<String>()
    val quoteBuffer = mutableListOf<String>()

    fun flushQuote() {
        if (quoteBuffer.isNotEmpty()) {
            // Kolejne linie cytatu scalone w JEDEN blok - osobne <blockquote>
            // renderowaly sie jako niezalezne kreski z odstepami.
            htmlLines += "<blockquote>${quoteBuffer.joinToString("<br>")}</blockquote>"
            quoteBuffer.clear()
        }
    }

    for ((index, line) in lines.withIndex()) {
        val trimmed = line.trimStart()
        when {
            // Znacznik cytatu wykrywamy na surowej linii, escapujemy dopiero jej tresc.
            trimmed.startsWith(">") -> {
                quoteBuffer += trimmed.removePrefix(">").trim().escapeAngleBrackets()
            }

            // Pusta linia miedzy liniami cytatu nalezy do cytatu - nie rozbija bloku.
            trimmed.isBlank() &&
                quoteBuffer.isNotEmpty() &&
                lines.getOrNull(index + 1)?.trimStart()?.startsWith(">") == true -> {
                quoteBuffer += ""
            }

            trimmed.startsWith("!") && trimmed.length > 1 -> {
                flushQuote()
                val spoilerContent = trimmed.removePrefix("!").trim().escapeAngleBrackets()
                htmlLines += "<spoiler>$spoilerContent</spoiler>"
            }

            else -> {
                flushQuote()
                htmlLines += line.escapeAngleBrackets()
            }
        }
    }
    flushQuote()

    var html =
        htmlLines
            .joinToString("<br>")
            // Blockquote sam tworzy odstep akapitowy - <br> obok niego dublowalby przerwe.
            .replace("<br><blockquote>", "<blockquote>")
            .replace("</blockquote><br>", "</blockquote>")

    // Bold: **text**
    html = Regex("\\*\\*(.+?)\\*\\*").replace(html) { "<b>${it.groupValues[1]}</b>" }

    // Italic: _text_. Znaki specjalne (nawiasy, cudzyslowy, interpunkcja, znaczniki HTML)
    // traktujemy jak bialy znak - "(_tekst_)" jest kursywa, ale "tekst_tekst_tekst",
    // "__init__", "@_nick_" i podkreslenia w URL-ach zostaja nietkniete.
    val urlRanges = urlRegex.findAll(html).map { it.range }.toList()
    html =
        italicRegex.replace(html) { match ->
            if (urlRanges.any { it.first <= match.range.last && match.range.first <= it.last }) {
                match.value
            } else {
                "<i>${match.groupValues[1]}</i>"
            }
        }

    // Link: [text](url)
    html =
        Regex("\\[([^]]+)]\\(([^)]+)\\)").replace(html) {
            "<a href=\"${it.groupValues[2]}\">${it.groupValues[1]}</a>"
        }

    // Restore code blocks
    for (i in codeBlocks.indices) {
        html = html.replace("\u0000CODE$i\u0000", "<code>${codeBlocks[i].escapeAngleBrackets()}</code>")
    }

    return html
}

/**
 * Wraps #tags, @mentions and bare http(s) URLs in <a> tags so they become clickable links.
 * Skips text that is already inside existing <a>...</a> tags to avoid double-linkification.
 */
fun String.linkifyTagsAndMentions(): String {
    val linkPattern = Regex("<a\\s[^>]*>.*?</a>", RegexOption.DOT_MATCHES_ALL)
    val result = StringBuilder()
    var lastEnd = 0

    for (match in linkPattern.findAll(this)) {
        result.append(linkifyPlainText(substring(lastEnd, match.range.first)))
        result.append(match.value)
        lastEnd = match.range.last + 1
    }
    result.append(linkifyPlainText(substring(lastEnd)))

    return result.toString()
}

// Loginy moga zawierac myslniki takze na brzegach (realny przyklad:
// @-SCHlZOFRENlCYZM-), wiec wzmianka to @ + dowolny ciag [litera/cyfra/_/-].
// Tagi nadal tylko \w (myslnik konczy tag).
//
// (?<![^\s>]) = przed # / @ musi byc bialy znak, koniec znacznika HTML albo poczatek
// tekstu. Bez tego linkowalo sie wszystko w srodku slowa - m.in. adresy e-mail
// (jan@example.com) i fragmenty typu C#. Znacznik ">" jest tu potrzebny, bo linkujemy
// juz HTML: tagi na poczatku linii stoja po "<br>". Warunek zastepuje tez dawne
// (?<!&) - encje ("&#39;") nie sa poprzedzone bialym znakiem, wiec nie lapia sie.
private val linkableRegex =
    Regex(
        "($URL_PATTERN)" +
            "|(?<![^\\s>])(#)(\\w+)" +
            "|(?<![^\\s>])(@)([\\w-]+)",
    )

// Znaki interpunkcyjne po URL-u ("zobacz https://x.pl/a.") nie sa jego czescia.
private val urlTrailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'', '…')

private fun linkifyPlainText(text: String): String =
    linkableRegex.replace(text) { match ->
        val url = match.groupValues[1]
        if (url.isNotEmpty()) {
            val trimmed = url.trimEnd(*urlTrailingPunctuation)
            val rest = url.substring(trimmed.length)
            "<a href=\"$trimmed\">$trimmed</a>$rest"
        } else {
            val prefix = match.groupValues[2].ifEmpty { match.groupValues[4] }
            val name = match.groupValues[3].ifEmpty { match.groupValues[5] }
            "$prefix<a href=\"$prefix$name\">$name</a>"
        }
    }

private val previewHtmlTag = Regex("<[^>]*>")
private val previewMarkdownImageOrLink = Regex("""!?\[([^\]]*)]\([^)]*\)""")
private val previewEmphasis = Regex("""(\*\*|__|~~|`)""")
private val previewLinePrefix = Regex("""(?m)^\s*(>|!|#{1,6}\s)\s*""")
private val previewWhitespace = Regex("""\s+""")

fun String.toPlainPreview(maxLength: Int = 120): String {
    val plain =
        replace(previewHtmlTag, " ")
            .replace(previewMarkdownImageOrLink, "$1")
            .replace(previewLinePrefix, "")
            .replace(previewEmphasis, "")
            .decodeHtmlEntities()
            .replace(previewWhitespace, " ")
            .trim()
    return if (plain.length <= maxLength) plain else plain.take(maxLength).trimEnd() + "…"
}
