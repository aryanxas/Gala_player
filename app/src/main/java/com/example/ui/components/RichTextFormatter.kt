package com.example.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

/**
 * Parses common inline Markdown (`**bold**`, `__bold__`, `*italic*`, `_italic_`, `` `code` ``,
 * heading prefixes `### `) and HTML (`<b>`, `<strong>`, `<i>`, `<em>`, `<u>`, `<br>`, `</p>`,
 * common HTML entities) into a styled Compose [AnnotatedString] with zero stray literal markers.
 */
object RichTextFormatter {
    private val HTML_TAG_REGEX = Regex(
        """<\s*(/?)\s*(b|strong|i|em|u|code|br|p|h[1-6]|li|ul|ol|span|div|a)(?:\s[^>]*)?\s*/?>""",
        RegexOption.IGNORE_CASE
    )
    private val ANY_REMAINING_TAG = Regex("""</?[a-zA-Z][a-zA-Z0-9-]*(?:\s[^>]*)?/?>""")
    private val MD_HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
    private val MD_BULLET_REGEX = Regex("""^[-*]\s+(.+)$""")

    fun parse(raw: String): AnnotatedString {
        if (raw.isEmpty()) return AnnotatedString("")

        // Fast path: no markup characters at all
        if (!raw.contains('*') && !raw.contains('_') && !raw.contains('<') &&
            !raw.contains('`') && !raw.contains('#') && !raw.contains('&')
        ) {
            return AnnotatedString(raw)
        }

        val normalized = normalizeEntitiesAndBreaks(raw)
        val lines = normalized.split('\n')

        return buildAnnotatedString {
            lines.forEachIndexed { lineIndex, rawLine ->
                if (lineIndex > 0) append('\n')
                var line = rawLine
                var lineBold = false

                val headingMatch = MD_HEADING_REGEX.matchEntire(line.trimStart())
                if (headingMatch != null) {
                    line = headingMatch.groupValues[2]
                    lineBold = true
                } else {
                    val bulletMatch = MD_BULLET_REGEX.matchEntire(line.trimStart())
                    if (bulletMatch != null) {
                        val indent = line.takeWhile { it == ' ' || it == '\t' }
                        line = "$indent• ${bulletMatch.groupValues[1]}"
                    }
                }

                val startOffset = length
                appendInlineStyled(line, defaultBold = lineBold)
                if (lineBold && length > startOffset) {
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startOffset, length)
                }
            }
        }
    }

    /**
     * Converts formatted Markdown/HTML text into clean plain text with no literal `**` or HTML tags
     * (useful for notifications, accessibility labels, or single-line summaries).
     */
    fun toPlainText(raw: String): String = parse(raw).text

    private fun normalizeEntitiesAndBreaks(input: String): String {
        return input
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p\s*>""", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("""<p(?:\s[^>]*)?>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""</h[1-6]\s*>""", RegexOption.IGNORE_CASE), "</b>\n")
            .replace(Regex("""<h[1-6](?:\s[^>]*)?>""", RegexOption.IGNORE_CASE), "<b>")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    private fun AnnotatedString.Builder.appendInlineStyled(input: String, defaultBold: Boolean) {
        var boldDepth = if (defaultBold) 1 else 0
        var italicDepth = 0
        var underlineDepth = 0
        var codeDepth = 0

        fun emit(text: String) {
            if (text.isEmpty()) return
            val start = length
            append(text)
            if (boldDepth > 0 || italicDepth > 0 || underlineDepth > 0 || codeDepth > 0) {
                addStyle(
                    SpanStyle(
                        fontWeight = if (boldDepth > 0) FontWeight.Bold else null,
                        fontStyle = if (italicDepth > 0) FontStyle.Italic else null,
                        textDecoration = if (underlineDepth > 0) TextDecoration.Underline else null,
                        fontFamily = if (codeDepth > 0) FontFamily.Monospace else null
                    ),
                    start,
                    length
                )
            }
        }

        // Track open markdown delimiters to avoid rendering literal `**` when paired (or stripping dangling ones)
        val n = input.length
        var i = 0
        val buffer = StringBuilder()

        fun flush() {
            if (buffer.isNotEmpty()) {
                emit(buffer.toString())
                buffer.setLength(0)
            }
        }

        var mdBoldOpen = false
        var mdItalicStarOpen = false
        var mdDoubleUnderOpen = false
        var mdCodeOpen = false

        while (i < n) {
            // 1. Check inline HTML tags
            if (input[i] == '<') {
                val tagMatch = HTML_TAG_REGEX.matchAt(input, i)
                if (tagMatch != null) {
                    val isClosing = tagMatch.groupValues[1] == "/"
                    val tagName = tagMatch.groupValues[2].lowercase()
                    flush()
                    when (tagName) {
                        "b", "strong" -> boldDepth = if (isClosing) (boldDepth - 1).coerceAtLeast(0) else boldDepth + 1
                        "i", "em" -> italicDepth = if (isClosing) (italicDepth - 1).coerceAtLeast(0) else italicDepth + 1
                        "u" -> underlineDepth = if (isClosing) (underlineDepth - 1).coerceAtLeast(0) else underlineDepth + 1
                        "code" -> codeDepth = if (isClosing) (codeDepth - 1).coerceAtLeast(0) else codeDepth + 1
                        "li" -> if (!isClosing) buffer.append("• ") else buffer.append('\n')
                        "br" -> buffer.append('\n')
                        "div" -> if (isClosing) buffer.append('\n')
                        else -> Unit
                    }
                    i = tagMatch.range.last + 1
                    continue
                }
                val otherTag = ANY_REMAINING_TAG.matchAt(input, i)
                if (otherTag != null) {
                    i = otherTag.range.last + 1
                    continue
                }
            }

            // 2. Markdown inline code `...`
            if (input[i] == '`') {
                val hasClosing = mdCodeOpen || input.indexOf('`', i + 1) > i
                if (hasClosing) {
                    flush()
                    mdCodeOpen = !mdCodeOpen
                    codeDepth = if (mdCodeOpen) codeDepth + 1 else (codeDepth - 1).coerceAtLeast(0)
                    i++
                    continue
                }
            }

            // Inside inline code, treat asterisks/underscores literally
            if (mdCodeOpen) {
                buffer.append(input[i])
                i++
                continue
            }

            // 3. Markdown bold **...** (and strip any stray unmatched **)
            if (input[i] == '*' && i + 1 < n && input[i + 1] == '*') {
                if (mdBoldOpen) {
                    flush()
                    mdBoldOpen = false
                    boldDepth = (boldDepth - 1).coerceAtLeast(0)
                } else {
                    val closingIdx = input.indexOf("**", i + 2)
                    if (closingIdx >= i + 2) {
                        flush()
                        mdBoldOpen = true
                        boldDepth++
                    }
                    // Even if unmatched, consume ** so no stray literal asterisks leak to UI
                }
                i += 2
                continue
            }

            // 4. Markdown bold __...__
            if (input[i] == '_' && i + 1 < n && input[i + 1] == '_') {
                if (mdDoubleUnderOpen) {
                    flush()
                    mdDoubleUnderOpen = false
                    boldDepth = (boldDepth - 1).coerceAtLeast(0)
                    i += 2
                    continue
                } else {
                    val closingIdx = input.indexOf("__", i + 2)
                    if (closingIdx >= i + 2) {
                        flush()
                        mdDoubleUnderOpen = true
                        boldDepth++
                        i += 2
                        continue
                    }
                }
            }

            // 5. Markdown italic *...* (only when not a bare multiplication or bullet star)
            if (input[i] == '*') {
                if (mdItalicStarOpen) {
                    flush()
                    mdItalicStarOpen = false
                    italicDepth = (italicDepth - 1).coerceAtLeast(0)
                    i++
                    continue
                } else if (i + 1 < n && !input[i + 1].isWhitespace()) {
                    val closingIdx = input.indexOf('*', i + 1)
                    if (closingIdx > i + 1 && !input[closingIdx - 1].isWhitespace()) {
                        flush()
                        mdItalicStarOpen = true
                        italicDepth++
                        i++
                        continue
                    }
                }
            }

            buffer.append(input[i])
            i++
        }
        flush()
    }
}

/**
 * Convenience composable that renders Markdown/HTML bold, italic, underline, code,
 * and line-break formatting natively via Jetpack Compose [AnnotatedString].
 */
@Composable
fun FormattedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current
) {
    val parsed = remember(text) { RichTextFormatter.parse(text) }
    Text(
        text = parsed,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        lineHeight = lineHeight,
        textAlign = textAlign,
        overflow = overflow,
        maxLines = maxLines,
        style = style
    )
}
