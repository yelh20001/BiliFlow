package app.biliflow

import org.junit.Assert.*
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun phoneRespectsUserPreferenceWhileTabletExpandsToAvailableWidth() {
        assertEquals(1, feedColumns(411, false))
        assertEquals(2, feedColumns(411, true))
        assertEquals(2, feedColumns(600, false))
        assertEquals(3, feedColumns(900, false))
        assertEquals(4, feedColumns(1280, true))
        assertEquals(6, feedColumns(2400, false))
    }
    @Test fun detailUsesTwoPanesOnlyWhenBothWidthAndOrientationAllowIt() {
        assertFalse(useSideBySidePlayer(411, 891))
        assertFalse(useSideBySidePlayer(800, 1280))
        assertFalse(useSideBySidePlayer(800, 600))
        assertTrue(useSideBySidePlayer(1280, 800))
        assertFalse(useSideBySidePlayer(1280, 1400))
    }

    @Test fun landscapeMultiColumnFeedLoadsNextPageNearOrAtBottom() {
        // 4-column landscape tablet with 24 videos: 12 cards visible at top (indices 0..11) -> 3 rows below fold
        assertFalse(
            shouldLoadNextFeedPage(
                loading = false, hasError = false, hasMore = true,
                videoCount = 24, totalItemsCount = 24, lastVisibleItemIndex = 11,
                canScrollForward = true, columns = 4
            )
        )
        // Scrolling down one row brings index 15 into view -> triggers next page even though firstVisibleItemIndex is only 4
        assertTrue(
            shouldLoadNextFeedPage(
                loading = false, hasError = false, hasMore = true,
                videoCount = 24, totalItemsCount = 24, lastVisibleItemIndex = 15,
                canScrollForward = true, columns = 4
            )
        )
        // All 12 items fit on a wide 4-column landscape screen (cannot scroll forward) -> triggers next page
        assertTrue(
            shouldLoadNextFeedPage(
                loading = false, hasError = false, hasMore = true,
                videoCount = 12, totalItemsCount = 12, lastVisibleItemIndex = 11,
                canScrollForward = false, columns = 4
            )
        )
        // Unmeasured grid, loading, error, or no more pages never trigger spurious fetches
        assertFalse(
            shouldLoadNextFeedPage(
                loading = false, hasError = false, hasMore = true,
                videoCount = 20, totalItemsCount = 0, lastVisibleItemIndex = -1,
                canScrollForward = false, columns = 4
            )
        )
        assertFalse(
            shouldLoadNextFeedPage(
                loading = true, hasError = false, hasMore = true,
                videoCount = 20, totalItemsCount = 20, lastVisibleItemIndex = 19,
                canScrollForward = false, columns = 4
            )
        )
        assertFalse(
            shouldLoadNextFeedPage(
                loading = false, hasError = true, hasMore = true,
                videoCount = 20, totalItemsCount = 20, lastVisibleItemIndex = 19,
                canScrollForward = false, columns = 4
            )
        )
        assertFalse(
            shouldLoadNextFeedPage(
                loading = false, hasError = false, hasMore = false,
                videoCount = 20, totalItemsCount = 20, lastVisibleItemIndex = 19,
                canScrollForward = false, columns = 4
            )
        )
    }

    @Test fun liveAndDynamicAdaptToTabletLandscapeWidths() {
        assertEquals(1, liveColumns(411))
        assertEquals(2, liveColumns(600))
        assertEquals(4, liveColumns(1200))
        assertEquals(5, liveColumns(1600))

        assertEquals(1, dynamicColumns(411))
        assertEquals(1, dynamicColumns(800))
        assertEquals(2, dynamicColumns(900))
        assertEquals(2, dynamicColumns(1280))
    }

    @Test fun tabletFullscreenNeverForcesPortraitForVerticalVideo() {
        assertNull(fullscreenPortraitLock(smallestScreenWidthDp = 600, videoWidth = 1080, videoHeight = 1920))
        assertNull(fullscreenPortraitLock(smallestScreenWidthDp = 800, videoWidth = 1920, videoHeight = 1080))
        assertEquals(true, fullscreenPortraitLock(smallestScreenWidthDp = 411, videoWidth = 1080, videoHeight = 1920))
        assertEquals(false, fullscreenPortraitLock(smallestScreenWidthDp = 411, videoWidth = 1920, videoHeight = 1080))
    }

    @Test fun biliThumbUrlRequestsWebpThumbnailOnlyOnRawBfsUrls() {
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/sample.jpg@672w_378h_1c.webp",
            biliThumbUrl("http://i0.hdslb.com/bfs/archive/sample.jpg", 672, 378)
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/archive/sample.jpg@320w.webp",
            biliThumbUrl("https://i0.hdslb.com/bfs/archive/sample.jpg@320w.webp", 672, 378)
        )
        assertEquals(
            "https://example.com/image.png",
            biliThumbUrl("https://example.com/image.png", 672, 378)
        )
        // Animated GIFs must NOT be converted to static WebP thumbnails
        assertTrue(isAnimatedGifUrl("http://i0.hdslb.com/bfs/new_dyn/meme.GIF?auth=1"))
        assertEquals(
            "https://i0.hdslb.com/bfs/new_dyn/meme.gif",
            biliThumbUrl("http://i0.hdslb.com/bfs/new_dyn/meme.gif", 320, 320)
        )
    }
}
