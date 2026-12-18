package com.sonicstarsolutions.rustyfiles.shared.domain

import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileKindsTest {
    private fun entry(name: String, extension: String? = null, mime: String? = null) = FileEntryDto(
        name = name,
        path = name,
        isDir = false,
        size = 1,
        modified = "2026-01-01T00:00:00Z",
        mimeType = mime,
        extension = extension,
    )

    @Test
    fun recognisesOfficeAndPdfDocuments() {
        assertTrue(FileKinds.isDocument(entry("report.docx")))
        assertTrue(FileKinds.isDocument(entry("sheet.xlsx")))
        assertTrue(FileKinds.isDocument(entry("slides.pptx")))
        assertTrue(FileKinds.isDocument(entry("paper.pdf")))
        assertFalse(FileKinds.isDocument(entry("photo.jpg")))
        assertFalse(FileKinds.isDocument(entry("notes.md")))
    }
}
