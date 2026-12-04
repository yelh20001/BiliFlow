package app.biliflow

fun feedColumns(widthDp: Int, doubleColumn: Boolean): Int =
    if (widthDp >= 600) (widthDp / 280).coerceIn(2, 6) else if (doubleColumn) 2 else 1

fun liveColumns(widthDp: Int): Int =
    if (widthDp >= 600) (widthDp / 280).coerceIn(2, 5) else 1

fun dynamicColumns(widthDp: Int): Int =
    if (widthDp >= 900) 2 else 1

fun useSideBySidePlayer(widthDp: Int, heightDp: Int): Boolean = widthDp >= 840 && widthDp > heightDp

/**
 * Returns the desired fullscreen orientation lock mode:
 * - Tablets (`smallestScreenWidthDp >= 600`) keep free/current orientation (`null`) so fullscreening
 *   a portrait video on a landscape tablet never violently forces portrait mode.
 * - Phones lock portrait for vertical videos (`true`) and sensor-landscape for horizontal videos (`false`).
 */
fun fullscreenPortraitLock(smallestScreenWidthDp: Int, videoWidth: Int, videoHeight: Int): Boolean? =
    if (smallestScreenWidthDp >= 600) null else videoHeight > videoWidth

/**
 * Determines whether the video feed should fetch the next page.
 * Uses the bottommost visible item index and [canScrollForward] rather than only
 * `firstVisibleItemIndex`, so wide landscape multi-column grids (3-6 columns where 10+ cards
 * fit on screen simultaneously) always load more when scrolled near or to the bottom.
 */
fun shouldLoadNextFeedPage(
    loading: Boolean,
    hasError: Boolean,
    hasMore: Boolean,
    videoCount: Int,
    totalItemsCount: Int,
    lastVisibleItemIndex: Int,
    canScrollForward: Boolean,
    columns: Int
): Boolean {
    if (loading || hasError || !hasMore || videoCount <= 0 || totalItemsCount <= 0 || lastVisibleItemIndex < 0) {
        return false
    }
    val preloadBuffer = (columns * 2).coerceAtLeast(6)
    return !canScrollForward || lastVisibleItemIndex >= totalItemsCount - 1 - preloadBuffer
}
