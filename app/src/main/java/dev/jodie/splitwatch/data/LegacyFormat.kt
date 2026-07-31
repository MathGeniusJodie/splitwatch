package dev.jodie.splitwatch.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Reads a library written before split times moved onto the segments themselves.
 *
 * The old format kept a run's clock readings in a `personalBest` object beside the segments, one
 * cumulative time per split; the current one keeps what each split measured on the segment it
 * belongs to. Converting on the way in is what stops the upgrade from costing anyone the personal
 * best they already have. Unrecognised shapes are left alone for the decoder to reject.
 *
 * This can go once no device is still holding a file in the old format.
 */
internal fun migrateLegacyPersonalBests(library: JsonObject): JsonObject {
    val routes = library["routes"] as? JsonArray ?: return library
    return JsonObject(library + ("routes" to JsonArray(routes.map(::migrateRoute))))
}

private fun migrateRoute(route: JsonElement): JsonElement {
    val fields = route as? JsonObject ?: return route
    val segments = fields["segments"] as? JsonArray ?: return route
    val splits = (fields["personalBest"] as? JsonObject)?.get("splits") as? JsonArray ?: return route
    // A ragged pairing was rejected by the old model too, so there is nothing to carry over.
    if (splits.size != segments.size) return route

    val spans = cumulativeToSpans(splits)
    val migrated = segments.mapIndexed { index, segment ->
        val segmentFields = segment as? JsonObject ?: return route
        JsonObject(segmentFields + ("pbMs" to spans[index]))
    }
    return JsonObject(fields + ("segments" to JsonArray(migrated)))
}

/**
 * Turns clock readings into the span each split measured, which is the same arithmetic the timer
 * now does live: a skipped split measured nothing, and the next timed one measures from the last
 * reading there was.
 */
private fun cumulativeToSpans(splits: JsonArray): List<JsonElement> {
    var previous = 0L
    return splits.map { split ->
        val cumulative = (split as? JsonPrimitive)?.longOrNull ?: return@map JsonNull
        val span = cumulative - previous
        previous = cumulative
        JsonPrimitive(span)
    }
}
