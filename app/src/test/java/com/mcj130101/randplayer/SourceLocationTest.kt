package com.mcj130101.randplayer

import com.mcj130101.randplayer.util.SourceLocation.readable
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceLocationTest {
    private val tree = "content://com.android.externalstorage.documents/tree/"

    @Test fun nestedFolderIsDecoded() =
        assertEquals("Internal storage/Movies/Landscapes", readable(tree + "primary%3AMovies%2FLandscapes"))

    @Test fun rootsAndMemoryCards() {
        assertEquals("Internal storage", readable(tree + "primary%3A"))
        assertEquals("Memory card/Films", readable(tree + "12AB-34CD%3AFilms"))
        assertEquals("Internal storage/Documents/Clips", readable(tree + "home%3AClips"))
    }

    @Test fun specialCharactersSurvive() {
        assertEquals("Internal storage/A+B 100%", readable(tree + "primary%3AA%2BB%20100%25"))
        assertEquals("Internal storage/A+B", readable(tree + "primary%3AA+B"))
        assertEquals("Internal storage/गाने", readable(tree + "primary%3A%E0%A4%97%E0%A4%BE%E0%A4%A8%E0%A5%87"))
    }

    @Test fun downloadsProvider() {
        val d = "content://com.android.providers.downloads.documents/tree/"
        assertEquals("Downloads", readable(d + "downloads"))
        assertEquals("Internal storage/Download/Clips", readable(d + "raw%3A%2Fstorage%2Femulated%2F0%2FDownload%2FClips"))
        assertEquals("Folder on this device", readable(d + "msd%3A42"))
    }

    @Test fun networkAddressesStay() = assertEquals("192.168.1.5/Films", readable("192.168.1.5/Films"))
}
