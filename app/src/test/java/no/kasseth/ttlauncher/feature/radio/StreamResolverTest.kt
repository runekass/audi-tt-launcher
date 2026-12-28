package no.kasseth.ttlauncher.feature.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolverTest {
    @Test
    fun `a PLS playlist gives its files in order`() {
        val pls = "﻿[playlist]\nNumberOfEntries=2\nFile1=https://a.example/live.mp3\nTitle1=A\nFile2 = http://b.example/live\nLength1=-1\nVersion=2\n"
        assertEquals(listOf("https://a.example/live.mp3", "http://b.example/live"), playlistEntries(pls))
    }

    @Test
    fun `an M3U playlist gives its addresses and skips comments`() {
        val m3u = "#EXTM3U\r\n#EXTINF:-1,Radio\r\nhttps://a.example/live.aac\r\n\r\nnot an address\r\nhttps://b.example/x\r\n"
        assertEquals(listOf("https://a.example/live.aac", "https://b.example/x"), playlistEntries(m3u))
    }

    @Test
    fun `only http addresses count as entries`() {
        assertEquals(emptyList<String>(), playlistEntries("rtsp://a.example/live\nftp://b.example/x"))
    }

    @Test
    fun `playlists are known by type, or by address when the type says nothing`() {
        assertTrue(isPlaylist("audio/x-scpls", "https://a.example/listen"))
        assertTrue(isPlaylist("audio/x-mpegurl; charset=utf-8", "https://a.example/listen"))
        assertTrue(isPlaylist(null, "https://a.example/listen.pls"))
        assertTrue(isPlaylist("text/plain", "https://a.example/listen.m3u"))
        assertFalse(isPlaylist("audio/mpeg", "https://a.example/listen.pls"))
        assertFalse(isPlaylist("application/vnd.apple.mpegurl", "https://a.example/index.m3u8"))
        assertFalse(isPlaylist(null, "https://a.example/live.mp3"))
    }
}
