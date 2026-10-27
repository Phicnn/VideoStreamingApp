package com.yourname.app.data.catalog

import org.junit.Assert.*
import org.junit.Test

class LocalDemoCatalogRepositoryTest {
    private val repository = LocalDemoCatalogRepository()

    @Test fun catalogueHasUniqueStableIdentitiesAndBothContentTypes() {
        val items = repository.getItems()
        assertEquals(12, items.size)
        assertEquals(items.size, items.map { it.id }.toSet().size)
        assertEquals(setOf(CatalogType.MOVIE, CatalogType.SERIES), items.map { it.type }.toSet())
        assertTrue(items.all { it.id.isNotBlank() && it.title.isNotBlank() && it.summary.isNotBlank() })
    }

    @Test fun lookupUsesIdentityRatherThanTitleOrPosition() {
        val reverseOrder = repository.getItems().reversed()
        reverseOrder.forEach { assertEquals(it, repository.findById(it.id)) }
        assertNull(repository.findById(reverseOrder.first().title))
    }

    @Test fun unavailableIdentitiesReturnNull() {
        listOf("", " ", "unknown-id").forEach { assertNull(repository.findById(it)) }
    }

    @Test fun metadataHasTypeAppropriateLengthWithoutPlaybackLocations() {
        repository.getItems().forEach {
            assertTrue(it.year in 1900..2100)
            assertTrue(it.genre.isNotBlank())
            if (it.type == CatalogType.MOVIE) {
                assertTrue(it.durationMinutes!! > 0)
                assertNull(it.seasonCount)
            } else {
                assertTrue(it.seasonCount!! > 0)
                assertNull(it.durationMinutes)
            }
        }
        assertEquals(
            setOf("id", "title", "type", "year", "genre", "summary", "durationMinutes", "seasonCount"),
            CatalogItem::class.java.declaredFields.filterNot { it.isSynthetic }.map { it.name }.toSet()
        )
    }

    @Test fun callerCannotMutateSharedFixtures() {
        val before = repository.getItems().toList()
        try {
            (repository.getItems() as MutableList<CatalogItem>).clear()
            fail("Fixtures must not be mutable by callers")
        } catch (expected: UnsupportedOperationException) {
            assertEquals(before, LocalDemoCatalogRepository().getItems())
        }
    }
}
