package com.schneidermayer.reset

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class CelebratedStoreTest {
    private val first = UUID.fromString("7b0a3c52-5c1e-4c58-9d3f-0c1a2b3c4d5e")
    private val second = UUID.fromString("0e9d8c7b-6a5f-4e3d-8c2b-1a0f9e8d7c6b")

    @Test
    fun nothingStoredIsAnEmptyMap() {
        assertEquals(emptyMap<UUID, Long>(), decodeCelebrated(null))
        assertEquals(emptyMap<UUID, Long>(), decodeCelebrated(emptySet()))
    }

    @Test
    fun malformedEntriesAreSkipped() {
        val entries = setOf(
            "$first:43200",
            "",
            ":",
            "43200",
            "$second",
            "$second:",
            "$second:soon",
            "$second:12.5",
            "not-a-session:86400",
            ":86400",
        )

        assertEquals(mapOf(first to 43_200L), decodeCelebrated(entries))
    }

    @Test
    fun theHighestValueOfASessionCounts() {
        // In either order: a set does not promise one.
        val entries = listOf("$first:604800", "$first:43200", "$first:259200", "$second:86400")

        assertEquals(mapOf(first to 604_800L, second to 86_400L), decodeCelebrated(LinkedHashSet(entries)))
        assertEquals(mapOf(first to 604_800L, second to 86_400L), decodeCelebrated(LinkedHashSet(entries.asReversed())))
    }

    @Test
    fun encodingAndDecodingRoundTrip() {
        val celebrated = mapOf(first to 43_200L, second to 157_680_000L)

        assertEquals(setOf("$first:43200", "$second:157680000"), encodeCelebrated(celebrated))
        assertEquals(celebrated, decodeCelebrated(encodeCelebrated(celebrated)))
        assertEquals(emptySet<String>(), encodeCelebrated(emptyMap()))
    }
}
