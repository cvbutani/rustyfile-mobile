package com.sonicstarsolutions.rustyfiles.app.bulk

import com.sonicstarsolutions.rustyfiles.shared.data.BulkOutcome
import com.sonicstarsolutions.rustyfiles.shared.data.PathResult
import com.sonicstarsolutions.rustyfiles.shared.data.TrashResult

/** What did not work in an operation on several items. */
data class BulkReport(
    val title: String,
    /** One per item that is not done: `name: reason`. */
    val lines: List<String>,
    val outcomeUnknown: Boolean = false,
    val error: String? = null,
) {
    val body: String
        get() = buildList {
            if (outcomeUnknown) add(STILL_WORKING)
            error?.let { add(it) }
            if (lines.isNotEmpty()) {
                val more = lines.size - MAX_LINES
                add(lines.take(MAX_LINES).joinToString("\n") + if (more > 0) "\nand $more more" else "")
            }
        }.joinToString("\n\n")

    companion object {
        const val STILL_WORKING =
            "The server may still be working. Check the result before trying again; nothing is retried automatically."
        private const val MAX_LINES = 50
    }
}

internal fun reason(outcome: BulkOutcome, status: Int?, error: String?): String = when (outcome) {
    BulkOutcome.DONE -> "done"
    BulkOutcome.UNKNOWN -> "no answer, may or may not have happened"
    BulkOutcome.NOT_SENT -> "not sent"
    BulkOutcome.FAILED -> error ?: status?.let { "failed ($it)" } ?: "failed"
}

internal fun PathResult.line(): String = "${path.substringAfterLast('/')}: ${reason(outcome, status, error)}"

internal fun TrashResult.line(name: String): String = "$name: ${reason(outcome, status, error)}"

internal fun count(number: Int, noun: String = "item"): String =
    if (number == 1) "1 $noun" else "$number ${noun}s"
