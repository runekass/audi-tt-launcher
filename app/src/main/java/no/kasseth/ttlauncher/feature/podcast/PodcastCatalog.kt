package no.kasseth.ttlauncher.feature.podcast

import no.kasseth.ttlauncher.core.model.PodcastShow

/**
 * NRK podcasts offered for following. Each id was checked on 2026-12-22 to give episodes that NRK says can
 * be played. Pictures are fetched from NRK; the titles here are shown until then, or without a connection.
 */
object PodcastCatalog {
    val shows = listOf(
        PodcastShow("abels_taarn", "Abels tårn"),
        PodcastShow("loerdagsraadet", "Lørdagsrådet"),
        PodcastShow("radioresepsjonen", "Radioresepsjonen"),
        PodcastShow("tore_sagens_podkast", "Tore Sagens podkast"),
        PodcastShow("verdiboersen", "Verdibørsen"),
        PodcastShow("radiodokumentaren", "Historier fra virkeligheten"),
        PodcastShow("p3_dokumentar", "P3 Dokumentar"),
        PodcastShow("krimrommet", "Krimrommet"),
        PodcastShow("burde_vaert_pensum", "Burde vært pensum"),
        PodcastShow("smartere_paa_10_minutter", "Smartere på 10 minutter"),
        PodcastShow("desken_brenner", "Desken brenner"),
        PodcastShow("berrum_beyer_snakker_om_greier", "Berrum & Beyer snakker om greier"),
        PodcastShow("drivkraft", "Drivkraft"),
        PodcastShow("kongerekka", "Kongerekka"),
    )

    fun find(id: String?): PodcastShow? = shows.find { it.id == id }
}
