package dev.jodie.splitwatch.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Checks that upgrading the app does not cost anyone the times already on their device. */
class LegacyFormatTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun read(stored: String): RouteLibrary = json.decodeFromJsonElement(
        RouteLibrary.serializer(),
        migrateLegacyPersonalBests(json.parseToJsonElement(stored).jsonObject),
    )

    @Test
    fun `a personal best saved as clock readings comes back as segment times`() {
        val library = read(
            """
            {"routes":[{
              "id":"r1","name":"Old Route","attempts":12,"completed":3,
              "segments":[{"name":"Bridge","goldMs":9000},{"name":"Castle"},{"name":"Boss"}],
              "personalBest":{"splits":[10000,25000,30000],"totalMs":30000}
            }]}
            """,
        )
        val route = library.routes.single()

        assertEquals(listOf<Long?>(10_000, 15_000, 5_000), route.segments.map { it.pbMs })
        assertEquals(30_000L, route.personalBestMs)
        // Everything else about the route survives the trip untouched.
        assertEquals(9_000L, route.segments[0].goldMs)
        assertEquals(12, route.attempts)
        assertEquals(3, route.completed)
    }

    @Test
    fun `a split the old run skipped stays untimed, and the next one covers it`() {
        val route = read(
            """
            {"routes":[{
              "id":"r1","name":"Old Route",
              "segments":[{"name":"Bridge"},{"name":"Castle"},{"name":"Boss"}],
              "personalBest":{"splits":[10000,null,30000],"totalMs":30000}
            }]}
            """,
        ).routes.single()

        assertEquals(listOf<Long?>(10_000, null, 20_000), route.segments.map { it.pbMs })
        assertEquals(30_000L, route.personalBestMs)
    }

    @Test
    fun `a route that never finished a run keeps its golds and gains no times`() {
        val route = read(
            """
            {"routes":[{
              "id":"r1","name":"Old Route","attempts":4,
              "segments":[{"name":"Bridge","goldMs":9000},{"name":"Boss"}]
            }]}
            """,
        ).routes.single()

        assertEquals(listOf<Long?>(null, null), route.segments.map { it.pbMs })
        assertNull(route.personalBestMs)
        assertEquals(9_000L, route.segments[0].goldMs)
    }

    @Test
    fun `a library already in the current format is left as it is`() {
        val route = read(
            """
            {"routes":[{
              "id":"r1","name":"Route",
              "segments":[{"name":"Bridge","pbMs":10000},{"name":"Boss","pbMs":5000}]
            }]}
            """,
        ).routes.single()

        assertEquals(listOf<Long?>(10_000, 5_000), route.segments.map { it.pbMs })
        assertEquals(15_000L, route.personalBestMs)
    }
}
