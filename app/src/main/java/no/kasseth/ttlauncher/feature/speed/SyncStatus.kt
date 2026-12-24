package no.kasseth.ttlauncher.feature.speed

import no.kasseth.ttlauncher.feature.maps.PositionStatus

/** The bolt on the speed sign. */
enum class SyncStatus {
    /** The limit is known for the road the car is on. */
    LIVE,

    /** Finding the limit: the next limits are loading, the position is uncertain, or the road is not clear. */
    SYNCING,

    /** No signal: no GPS position, or NVDB cannot be reached for limits not already on the unit. */
    NO_SIGNAL,
}

/**
 * [live] is whether the limit is known for this road. Limits already on the unit keep it green without a
 * network, since they still hold; the network only matters when they have to be fetched ([unreachable]).
 */
fun syncStatus(live: Boolean, position: PositionStatus, unreachable: Boolean): SyncStatus = when {
    live -> SyncStatus.LIVE
    position == PositionStatus.OFF || position == PositionStatus.SEARCHING || unreachable -> SyncStatus.NO_SIGNAL
    else -> SyncStatus.SYNCING
}
