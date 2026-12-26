package com.example.video

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoMimeTypeTest {

    @Test
    fun mapsCommonAndExtendedContainersToExpectedMimeTypes() {
        assertEquals("video/mp4", VideoLibraryRepository.mimeTypeForExtension("clip.mp4"))
        assertEquals("video/mp4", VideoLibraryRepository.mimeTypeForExtension("/storage/Movies/sample.M4V"))
        assertEquals("video/mp4", VideoLibraryRepository.mimeTypeForExtension("stream.f4v"))
        assertEquals("video/x-matroska", VideoLibraryRepository.mimeTypeForExtension("movie.mkv"))
        assertEquals("video/webm", VideoLibraryRepository.mimeTypeForExtension("video.webm"))
        assertEquals("video/quicktime", VideoLibraryRepository.mimeTypeForExtension("iphone.MOV"))
        assertEquals("video/x-msvideo", VideoLibraryRepository.mimeTypeForExtension("retro.avi"))
        assertEquals("video/x-msvideo", VideoLibraryRepository.mimeTypeForExtension("rip.divx"))
        assertEquals("video/x-flv", VideoLibraryRepository.mimeTypeForExtension("legacy.flv"))
        assertEquals("video/x-ms-wmv", VideoLibraryRepository.mimeTypeForExtension("windows.wmv"))
        assertEquals("video/x-ms-asf", VideoLibraryRepository.mimeTypeForExtension("clip.asf"))
        assertEquals("video/3gpp", VideoLibraryRepository.mimeTypeForExtension("phone.3gp"))
        assertEquals("video/3gpp2", VideoLibraryRepository.mimeTypeForExtension("phone.3g2"))
        assertEquals("video/mp2t", VideoLibraryRepository.mimeTypeForExtension("broadcast.ts"))
        assertEquals("video/mp2t", VideoLibraryRepository.mimeTypeForExtension("camcorder.mts"))
        assertEquals("video/mp2t", VideoLibraryRepository.mimeTypeForExtension("bluray.m2ts"))
        assertEquals("video/mpeg", VideoLibraryRepository.mimeTypeForExtension("dvd.vob"))
        assertEquals("video/mpeg", VideoLibraryRepository.mimeTypeForExtension("home.mpg"))
        assertEquals("video/ogg", VideoLibraryRepository.mimeTypeForExtension("open.ogv"))
        assertEquals("application/mxf", VideoLibraryRepository.mimeTypeForExtension("master.mxf"))
        assertEquals("application/x-mpegURL", VideoLibraryRepository.mimeTypeForExtension("live.m3u8"))
        assertEquals("application/dash+xml", VideoLibraryRepository.mimeTypeForExtension("manifest.mpd"))
        assertEquals("application/vnd.rn-realmedia", VideoLibraryRepository.mimeTypeForExtension("old.rmvb"))
    }

    @Test
    fun fallsBackToWildcardVideoMimeTypeWhenUnknownOrMissingExtension() {
        assertEquals("video/*", VideoLibraryRepository.mimeTypeForExtension("noextension"))
        assertEquals("video/*", VideoLibraryRepository.mimeTypeForExtension("weird.xyz"))
        assertEquals("video/*", VideoLibraryRepository.mimeTypeForExtension(""))
    }
}
