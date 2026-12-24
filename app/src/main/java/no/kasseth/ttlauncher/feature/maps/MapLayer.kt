package no.kasseth.ttlauncher.feature.maps

import com.google.android.gms.maps.GoogleMap
import com.google.maps.android.compose.MapType
import no.kasseth.ttlauncher.R

/**
 * The kind of map, chosen with the map's layers button and kept for both the live map and guidance.
 * Google's terrain map is deprecated in the Maps SDK, so it is not offered.
 */
enum class MapLayer(val label: Int) {
    DEFAULT(R.string.map_layer_default),

    /** Photos with road names on top, as Google Maps' own satellite view. */
    SATELLITE(R.string.map_layer_satellite),
    ;

    val composeType: MapType
        get() = when (this) {
            DEFAULT -> MapType.NORMAL
            SATELLITE -> MapType.HYBRID
        }

    /** For Google's own map, as in the guidance view. */
    val googleType: Int
        get() = when (this) {
            DEFAULT -> GoogleMap.MAP_TYPE_NORMAL
            SATELLITE -> GoogleMap.MAP_TYPE_HYBRID
        }
}

/** The stored layer; an unknown or missing one is the default map. */
fun mapLayerOf(stored: String?): MapLayer = MapLayer.entries.firstOrNull { it.name == stored } ?: MapLayer.DEFAULT
