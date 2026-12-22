package no.kasseth.ttlauncher.feature.radio

import no.kasseth.ttlauncher.core.model.RadioStation

/**
 * The built-in stations. Every address was checked on 2026-12-22 to answer with audio; see DECISIONS.md.
 * NRK's come from lyd.nrk.no, which allows private listening only. The others are the broadcasters' own servers.
 * Addresses change now and then; a station that stops working shows a connection error, never someone else's audio.
 */
object StationCatalog {
    private const val NRK = "https://lyd.nrk.no/icecast/aac/high/s0w7hwn47m"
    private const val NRK_LOGO = "https://static.nrk.no/radio/dist/images/channel-logos/nrk-logo-nrk-"
    private const val BAUER_LOGO = "https://media.bauerradio.com/image/upload/c_crop,g_custom/"

    private fun nrk(id: String, name: String, stream: String, logo: String?, channel: String) = RadioStation(
        id = id,
        name = name,
        streamUrl = "$NRK/$stream",
        logoUrl = logo?.let { "$NRK_LOGO$it--stacked-color-light.svg" },
        logoAsset = logo?.let { "nrk-$it.svg" },
        nrkChannel = channel,
    )

    // NRK has no logo for P1 Trøndelag, so it uses P1's. NRK's online file for P3 showed the closed P13
    // on 2026-12-22, so P3 has only the bundled copy Rune supplied.
    val stations: List<RadioStation> = listOf(
        nrk("nrk-p1-trondelag", "NRK P1 Trøndelag", "p1_dk5", "p1", "p1_trondelag"),
        nrk("nrk-p2", "NRK P2", "p2", "p2", "p2"),
        nrk("nrk-p3", "NRK P3", "p3", null, "p3").copy(logoAsset = "nrk-p3.jpg"),
        nrk("nrk-mp3", "NRK mP3", "mp3", "mp3", "mp3"),
        nrk("nrk-nyheter", "NRK Nyheter", "nyheter", "nyheter", "nyheter"),
        nrk("nrk-klassisk", "NRK Klassisk", "klassisk", "klassisk", "klassisk"),
        nrk("nrk-jazz", "NRK Jazz", "jazz", "jazz", "jazz"),
        RadioStation(
            "p4", "P4", "https://p4.p4groupaudio.com/P04_AH",
            logoUrl = "https://www.p4.no/img/apple-touch-icon.png", logoAsset = "p4.png",
        ),
        // No online address found for P5 Hits' logo; the bundled copy is the one Rune supplied.
        RadioStation("p5-hits", "P5 Hits", "https://p5.p4groupaudio.com/P05_AH", logoAsset = "p5-hits.jpg"),
        RadioStation(
            "nrj", "NRJ", "https://nrj.p4groupaudio.com/NRJ_AH",
            logoUrl = "${BAUER_LOGO}v1733412560/brand_manager/stations/op6xarklazczsrwxi2ga.png", logoAsset = "nrj.png",
        ),
        RadioStation(
            "radio-norge", "Radio Norge", "https://live-bauerno.sharp-stream.com/radionorge_no_aac",
            logoUrl = "${BAUER_LOGO}v1730879627/brand_manager/stations/t6pnor81ygrlgvqabb7l.png",
            logoAsset = "radio-norge.png",
        ),
        RadioStation(
            "radio-rock", "Radio Rock", "https://live-bauerno.sharp-stream.com/radiorock_no_aac",
            logoUrl = "${BAUER_LOGO}v1765293556/brand_manager/stations/eborr8a5fauwsud47nlk.png",
            logoAsset = "radio-rock.png",
        ),
    )

    fun find(id: String?): RadioStation? = stations.find { it.id == id }
}
