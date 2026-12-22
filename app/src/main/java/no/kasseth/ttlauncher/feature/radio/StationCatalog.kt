package no.kasseth.ttlauncher.feature.radio

import no.kasseth.ttlauncher.core.model.RadioStation

/**
 * The built-in stations. Every address was checked on 2026-12-22 to answer with audio; see DECISIONS.md.
 * NRK's come from lyd.nrk.no, which allows private listening only. The others are the broadcasters' own servers.
 * Addresses change now and then; a station that stops working shows a connection error, never someone else's audio.
 */
object StationCatalog {
    private const val NRK = "https://lyd.nrk.no/icecast/aac/high/s0w7hwn47m"

    val stations: List<RadioStation> = listOf(
        RadioStation("nrk-p1-trondelag", "NRK P1 Trøndelag", "$NRK/p1_dk5"),
        RadioStation("nrk-p2", "NRK P2", "$NRK/p2"),
        RadioStation("nrk-p3", "NRK P3", "$NRK/p3"),
        RadioStation("nrk-mp3", "NRK mP3", "$NRK/mp3"),
        RadioStation("nrk-nyheter", "NRK Nyheter", "$NRK/nyheter"),
        RadioStation("nrk-klassisk", "NRK Klassisk", "$NRK/klassisk"),
        RadioStation("nrk-jazz", "NRK Jazz", "$NRK/jazz"),
        RadioStation("p4", "P4", "https://p4.p4groupaudio.com/P04_AH"),
        RadioStation("p5-hits", "P5 Hits", "https://p5.p4groupaudio.com/P05_AH"),
        RadioStation("nrj", "NRJ", "https://nrj.p4groupaudio.com/NRJ_AH"),
        RadioStation("radio-norge", "Radio Norge", "https://live-bauerno.sharp-stream.com/radionorge_no_aac"),
        RadioStation("radio-rock", "Radio Rock", "https://live-bauerno.sharp-stream.com/radiorock_no_aac"),
    )

    fun find(id: String?): RadioStation? = stations.find { it.id == id }
}
