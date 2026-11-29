package com.example.filtering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelsRouteMatcherTest {

    @Test
    fun `recognizes direct reel and reels paths`() {
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reel/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reel/C9xYz123/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reels"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reels/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reels/videos/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reels/audio/123456/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/clips/AbC123/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/audio/998877/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/explore/reels/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/reel/C9xYz123/?utm_source=ig_web"))
    }

    @Test
    fun `recognizes profile-scoped reels tab and reel item`() {
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/alex_photo/reels/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/alex_photo/clips/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyPath("/alex_photo/reel/AbC123/"))
    }

    @Test
    fun `extracts single reel id and direct message context`() {
        assertEquals("c9xyz123", ReelsRouteMatcher.extractSingleReelId("/reel/C9xYz123/"))
        assertEquals("abc123", ReelsRouteMatcher.extractSingleReelId("/alex_photo/reel/AbC123/?igsh=1"))
        assertNull(ReelsRouteMatcher.extractSingleReelId("/reels/"))
        assertNull(ReelsRouteMatcher.extractSingleReelId("/reels/audio/123/"))
        assertTrue(ReelsRouteMatcher.isDirectMessagePath("/direct/t/12345/"))
        assertTrue(ReelsRouteMatcher.isDirectMessagePath("/direct/inbox/"))
        assertFalse(ReelsRouteMatcher.isDirectMessagePath("/explore/"))
    }

    @Test
    fun `preserves ordinary posts stories search profiles and direct messages`() {
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/p/ImgPost123/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/p/VidPost456/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/stories/alex_photo/123456/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/explore/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/explore/search/keyword/?q=mountains"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/direct/inbox/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/direct/t/987654/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/accounts/login/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/alex_photo/"))
    }

    @Test
    fun `does not false positive on usernames starting with reel or reels`() {
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/reel_creator/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/reels_archive/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyPath("/reel_creator/followers/"))
    }

    @Test
    fun `parses full instagram URLs safely`() {
        assertTrue(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/reel/AbCdEf/"))
        assertTrue(ReelsRouteMatcher.isReelsOnlyUrl("https://instagram.com/reels/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl("https://www.instagram.com/p/AbCdEf/"))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl(""))
        assertFalse(ReelsRouteMatcher.isReelsOnlyUrl(null))
    }
}
