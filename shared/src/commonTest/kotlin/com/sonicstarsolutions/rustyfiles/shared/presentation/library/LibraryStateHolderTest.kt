package com.sonicstarsolutions.rustyfiles.shared.presentation.library

import com.sonicstarsolutions.rustyfiles.shared.TestDispatchers
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.data.LibraryRepository
import com.sonicstarsolutions.rustyfiles.shared.network.dto.RecentEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.TrashEntryDto
import com.sonicstarsolutions.rustyfiles.shared.network.dto.VersionDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private class FakeLibraryRepository : LibraryRepository {
    var favoritesList = mutableListOf("a.txt")
    var recentList = listOf(RecentEntryDto("a.txt", "modified", 1))
    var trashList = mutableListOf(TrashEntryDto(1, "old.txt", false, 5, 1))
    var versionsList = listOf(VersionDto(10, "a.txt", 1, 3, 1))
    var failure: AppError? = null

    private fun <T> check(value: T): AppResult<T> =
        failure?.let { AppResult.Failure(it) } ?: AppResult.Success(value)

    override suspend fun favorites() = check(favoritesList.toList())
    override suspend fun addFavorite(path: String): AppResult<Unit> {
        favoritesList += path
        return check(Unit)
    }

    override suspend fun removeFavorite(path: String): AppResult<Unit> {
        favoritesList -= path
        return check(Unit)
    }

    override suspend fun recent(limit: Int) = check(recentList)
    override suspend fun trash() = check(trashList.toList())
    override suspend fun restoreTrash(id: Long, rename: Boolean): AppResult<String> {
        trashList.removeAll { it.id == id }
        return check("restored.txt")
    }

    override suspend fun purgeTrash(id: Long): AppResult<Unit> {
        trashList.removeAll { it.id == id }
        return check(Unit)
    }

    var versionsQuery: String? = null
    override suspend fun versions(path: String): AppResult<List<VersionDto>> {
        versionsQuery = path
        return check(versionsList)
    }
    override suspend fun restoreVersion(id: Long) = check("a.txt")
    override suspend fun downloadVersion(id: Long, targetPath: String) = check(Unit)
    override suspend fun diskSpace() = check(
        com.sonicstarsolutions.rustyfiles.shared.network.dto.DiskSpaceDto(100, 40),
    )
    var versionEntries = 1L
    override suspend fun systemStats() = check(
        com.sonicstarsolutions.rustyfiles.shared.network.dto.SystemStatsDto(
            files = 1,
            totalBytes = 42,
            versionEntries = versionEntries,
        ),
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryStateHolderTest {
    private fun holder(
        repository: FakeLibraryRepository,
        dispatcher: TestDispatcher,
    ) = LibraryStateHolder(repository, TestDispatchers(dispatcher))

    @Test
    fun refreshLoadsAllSections() = runTest {
        val holder = holder(FakeLibraryRepository(), StandardTestDispatcher(testScheduler))
        holder.refresh()
        advanceUntilIdle()

        val state = holder.state.value
        assertEquals(listOf("a.txt"), state.favorites)
        assertEquals(1, state.recent.size)
        assertEquals(1, state.trash.size)
        assertEquals(42, state.stats?.totalBytes)
        assertNull(state.error)
        holder.clear()
    }

    @Test
    fun toggleFavoriteAddsAndRemoves() = runTest {
        val holder = holder(FakeLibraryRepository(), StandardTestDispatcher(testScheduler))
        holder.refresh()
        advanceUntilIdle()

        holder.toggleFavorite("b.txt")
        advanceUntilIdle()
        assertEquals(listOf("a.txt", "b.txt"), holder.state.value.favorites)

        holder.toggleFavorite("a.txt")
        advanceUntilIdle()
        assertEquals(listOf("b.txt"), holder.state.value.favorites)
        holder.clear()
    }

    @Test
    fun restoreAndPurgeUpdateTrash() = runTest {
        val holder = holder(FakeLibraryRepository(), StandardTestDispatcher(testScheduler))
        holder.refresh()
        advanceUntilIdle()

        holder.purgeTrash(1)
        advanceUntilIdle()
        assertEquals(0, holder.state.value.trash.size)
        holder.clear()
    }

    @Test
    fun loadVersionsStoresThePathAndList() = runTest {
        val holder = holder(FakeLibraryRepository(), StandardTestDispatcher(testScheduler))

        holder.loadVersions("a.txt")
        advanceUntilIdle()

        assertEquals("a.txt", holder.state.value.versionsPath)
        assertEquals(1, holder.state.value.versions.size)
        holder.clear()
    }

    @Test
    fun loadVersionsStripsLeadingSlashes() = runTest {
        val repository = FakeLibraryRepository()
        val holder = holder(repository, StandardTestDispatcher(testScheduler))

        holder.loadVersions("//docs/readme.txt")
        advanceUntilIdle()

        assertEquals("docs/readme.txt", repository.versionsQuery)
        assertEquals("docs/readme.txt", holder.state.value.versionsPath)
        holder.clear()
    }

    @Test
    fun restoringAVersionRefreshesTheStats() = runTest {
        val repository = FakeLibraryRepository()
        val holder = holder(repository, StandardTestDispatcher(testScheduler))
        holder.refresh()
        advanceUntilIdle()

        repository.versionEntries = 2
        holder.restoreVersion(10)
        advanceUntilIdle()

        assertEquals(2, holder.state.value.stats?.versionEntries)
        holder.clear()
    }

    @Test
    fun failuresAreSurfaced() = runTest {
        val repository = FakeLibraryRepository().apply {
            failure = AppError.Http(500, "boom")
        }
        val holder = holder(repository, StandardTestDispatcher(testScheduler))

        holder.refresh()
        advanceUntilIdle()

        val error = holder.state.value.error
        assertNotNull(error)
        assertEquals("boom", error)
        holder.clear()
    }
}
