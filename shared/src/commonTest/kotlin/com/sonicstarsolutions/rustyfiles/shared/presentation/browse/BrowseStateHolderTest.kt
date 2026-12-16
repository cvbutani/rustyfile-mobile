package com.sonicstarsolutions.rustyfiles.shared.presentation.browse

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.FileRepository
import com.sonicstarsolutions.rustyfiles.shared.data.TextFile
import com.sonicstarsolutions.rustyfiles.shared.network.dto.DirListingDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.FileEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchHitDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.SearchResultsDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun entry(name: String, isDir: Boolean = false) = FileEntryDto(
    name = name,
    path = name,
    isDir = isDir,
    size = 1,
    modified = "2026-01-01T00:00:00Z",
    mimeType = if (isDir) null else "text/plain",
    extension = if (isDir) null else "txt",
)

private class FakeFileRepository : FileRepository {
    val listings = mutableMapOf<String, DirListingDto>()
    var searchResults = SearchResultsDto()
    val createdDirectories = mutableListOf<String>()
    val renamedPaths = mutableListOf<Pair<String, String>>()
    val deletedPaths = mutableListOf<String>()

    override suspend fun list(path: String, cursor: String?): AppResult<DirListingDto> =
        listings[path]?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.Http(404, "Not found"))

    override suspend fun search(query: String, scope: String): AppResult<SearchResultsDto> =
        AppResult.Success(searchResults)

    override suspend fun readText(path: String): AppResult<TextFile> =
        AppResult.Success(TextFile(path, "", null))

    override suspend fun saveText(
        path: String,
        content: String,
        etag: String?,
    ): AppResult<String?> = AppResult.Success(etag)

    override suspend fun readBytes(path: String): AppResult<ByteArray> =
        AppResult.Success(ByteArray(0))

    override suspend fun thumbnail(path: String, size: Int): AppResult<ByteArray> =
        AppResult.Success(ByteArray(0))

    override suspend fun download(path: String, targetPath: String): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun createDirectory(path: String): AppResult<Unit> {
        createdDirectories += path
        return AppResult.Success(Unit)
    }

    override suspend fun rename(path: String, destination: String): AppResult<Unit> {
        renamedPaths += path to destination
        return AppResult.Success(Unit)
    }

    override suspend fun delete(path: String, permanent: Boolean): AppResult<Unit> {
        deletedPaths += path
        return AppResult.Success(Unit)
    }

    override suspend fun downloadArchive(path: String, targetPath: String): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun extractArchive(path: String): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun mediaUrl(path: String): AppResult<String> =
        AppResult.Success("http://srv/api/fs/download/$path")

    override suspend fun hlsUrl(path: String): AppResult<String> =
        AppResult.Success("http://srv/api/hls/playlist/$path")

    override suspend fun cachedListing(path: String): List<FileEntryDto> = emptyList()
}

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseStateHolderTest {
    private fun holder(
        repository: FakeFileRepository,
        dispatcher: TestDispatcher,
    ) = BrowseStateHolder(repository, TestDispatchers(dispatcher))

    @Test
    fun initialLoadListsTheRoot() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = FakeFileRepository().apply {
            listings[""] = DirListingDto(path = "", items = listOf(entry("a.txt"), entry("photos", isDir = true)))
        }
        val holder = holder(repository, dispatcher)
        advanceUntilIdle()

        assertEquals(2, holder.state.value.items.size)
        assertEquals(listOf("Root"), holder.state.value.breadcrumbs.map { it.name })
        holder.clear()
    }

    @Test
    fun openingADirectoryUpdatesPathAndBreadcrumbs() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = FakeFileRepository().apply {
            listings[""] = DirListingDto(path = "")
            listings["photos"] = DirListingDto(path = "photos", items = listOf(entry("x.jpg")))
        }
        val holder = holder(repository, dispatcher)
        advanceUntilIdle()

        holder.open("photos")
        advanceUntilIdle()

        assertEquals("photos", holder.state.value.path)
        assertEquals(listOf("Root", "photos"), holder.state.value.breadcrumbs.map { it.name })
        assertEquals("x.jpg", holder.state.value.items.single().name)

        holder.up()
        advanceUntilIdle()
        assertEquals("", holder.state.value.path)
        holder.clear()
    }

    @Test
    fun loadMoreAppendsTheNextPage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = FakeFileRepository().apply {
            listings[""] = DirListingDto(path = "", items = listOf(entry("a.txt")), nextCursor = "next")
        }
        val holder = holder(repository, dispatcher)
        advanceUntilIdle()
        assertEquals(1, holder.state.value.items.size)

        // The second page replaces the cursor once consumed.
        repository.listings[""] = DirListingDto(path = "", items = listOf(entry("b.txt")))
        holder.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("a.txt", "b.txt"), holder.state.value.items.map { it.name })
        assertNull(holder.state.value.nextCursor)
        holder.clear()
    }

    @Test
    fun searchIsDebouncedAndApplied() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = FakeFileRepository().apply {
            listings[""] = DirListingDto(path = "")
            searchResults = SearchResultsDto(
                results = listOf(
                    SearchHitDto(
                        name = "notes.md",
                        path = "notes.md",
                        isDir = false,
                        size = 1,
                        modified = "2026-01-01T00:00:00Z",
                        mimeType = "text/markdown",
                    ),
                ),
                total = 1,
                query = "notes",
            )
        }
        val holder = holder(repository, dispatcher)
        advanceUntilIdle()

        holder.onSearchQueryChange("notes")
        advanceTimeBy(100)
        assertNull(holder.state.value.searchResults, "debounce must delay the search")

        advanceTimeBy(300)
        advanceUntilIdle()

        val results = holder.state.value.searchResults
        assertNotNull(results)
        assertEquals(1, results.size)
        assertEquals(1, holder.state.value.searchTotal)

        holder.clearSearch()
        assertNull(holder.state.value.searchResults)
        holder.clear()
    }

    @Test
    fun listingFailureIsSurfaced() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val holder = holder(FakeFileRepository(), dispatcher)
        advanceUntilIdle()

        val error = holder.state.value.error
        assertNotNull(error)
        assertTrue(error.contains("Not found"))
        holder.clear()
    }

    @Test
    fun mutationsCallTheRepositoryAndReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = FakeFileRepository().apply {
            listings[""] = DirListingDto(path = "")
            listings["photos"] = DirListingDto(path = "photos")
        }
        val holder = holder(repository, dispatcher)
        advanceUntilIdle()

        holder.createDirectory("newdir")
        advanceUntilIdle()
        assertEquals(listOf("newdir"), repository.createdDirectories)

        // Creation is relative to the currently open directory.
        holder.open("photos")
        advanceUntilIdle()
        holder.createDirectory("sub")
        advanceUntilIdle()
        assertEquals(listOf("newdir", "photos/sub"), repository.createdDirectories)

        holder.rename("photos/a.txt", "photos/b.txt")
        advanceUntilIdle()
        assertEquals(listOf("photos/a.txt" to "photos/b.txt"), repository.renamedPaths)

        holder.delete("photos/a.txt")
        advanceUntilIdle()
        assertEquals(listOf("photos/a.txt"), repository.deletedPaths)

        holder.clear()
    }
}
