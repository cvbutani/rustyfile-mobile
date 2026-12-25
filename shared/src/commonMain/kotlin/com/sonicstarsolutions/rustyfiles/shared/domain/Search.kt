package com.sonicstarsolutions.rustyfiles.shared.domain

/** What a search query is matched against. */
enum class SearchScope(internal val wire: String) {
    NAMES("names"),
    CONTENT("content"),
    BOTH("both"),
}

/** A run of snippet text; [highlighted] runs are the matched terms. */
data class SnippetSegment(val text: String, val highlighted: Boolean)

/** The server wraps matched terms in these private-use characters. */
private const val MATCH_START = '\uE000'
private const val MATCH_END = '\uE001'

internal fun parseSnippet(snippet: String): List<SnippetSegment> {
    val segments = mutableListOf<SnippetSegment>()
    val text = StringBuilder()
    var highlighted = false

    fun flush() {
        if (text.isNotEmpty()) segments += SnippetSegment(text.toString(), highlighted)
        text.clear()
    }

    for (char in snippet) {
        if (char == MATCH_START || char == MATCH_END) {
            flush()
            highlighted = char == MATCH_START
        } else {
            text.append(char)
        }
    }
    flush()
    return segments
}
