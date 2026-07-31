package dev.jodie.splitwatch.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.InputStream
import java.io.OutputStream

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object RouteLibrarySerializer : Serializer<RouteLibrary> {
    override val defaultValue = RouteLibrary()

    override suspend fun readFrom(input: InputStream): RouteLibrary =
        try {
            val stored = json.parseToJsonElement(input.readBytes().decodeToString())
            json.decodeFromJsonElement(
                RouteLibrary.serializer(),
                migrateLegacyPersonalBests(stored.jsonObject),
            )
        } catch (e: SerializationException) {
            throw CorruptionException("Could not read the saved route library", e)
        } catch (e: IllegalArgumentException) {
            // A `require` in Route, or a top-level value that is not an object at all, rejected
            // the stored data: treat it as corruption, not a crash.
            throw CorruptionException("Saved route library is inconsistent", e)
        }

    override suspend fun writeTo(t: RouteLibrary, output: OutputStream) {
        output.write(json.encodeToString(RouteLibrary.serializer(), t).encodeToByteArray())
    }
}

private val Context.routeLibraryStore: DataStore<RouteLibrary> by dataStore(
    fileName = "routes.json",
    serializer = RouteLibrarySerializer,
)

/** Reads and writes the saved routes. All writes are atomic reads-modify-writes via DataStore. */
class RouteRepository(context: Context) {
    private val store = context.applicationContext.routeLibraryStore

    val routes: Flow<List<Route>> = store.data.map { it.routes }

    fun route(id: RouteId): Flow<Route?> = store.data.map { library ->
        library.routes.firstOrNull { it.id == id }
    }

    suspend fun upsert(route: Route) {
        store.updateData { library ->
            val index = library.routes.indexOfFirst { it.id == route.id }
            if (index < 0) {
                library.copy(routes = library.routes + route)
            } else {
                library.copy(routes = library.routes.toMutableList().also { it[index] = route })
            }
        }
    }

    suspend fun delete(id: RouteId) {
        store.updateData { library ->
            library.copy(routes = library.routes.filterNot { it.id == id })
        }
    }

    /**
     * Applies [transform] to the stored copy of [id], so concurrent edits (e.g. a run finishing
     * while the route is open in the editor) compose instead of clobbering each other.
     */
    suspend fun update(id: RouteId, transform: (Route) -> Route) {
        store.updateData { library ->
            val index = library.routes.indexOfFirst { it.id == id }
            if (index < 0) {
                library
            } else {
                library.copy(
                    routes = library.routes.toMutableList()
                        .also { it[index] = transform(it[index]) },
                )
            }
        }
    }
}
