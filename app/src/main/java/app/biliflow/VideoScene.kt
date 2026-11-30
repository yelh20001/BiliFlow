package app.biliflow

data class VideoScene(
    val detail: VideoDetail? = null,
    val fans: Long? = null,
    val interaction: VideoInteraction = VideoInteraction(),
    val comments: CommentsSnapshot = CommentsSnapshot(),
    val related: List<Video> = emptyList(),
    val relatedVisible: Int = 8,
    val selectedTab: Int = 0,
    val detailIndex: Int = 0,
    val detailOffset: Int = 0,
    val commentIndex: Int = 0,
    val commentOffset: Int = 0,
    val expandedDescription: Boolean = false
)

/** Metadata & scroll positions only; inactive destinations never retain a player, surface or screenshot. */
class VideoSceneCache {
    private val values = LinkedHashMap<String, VideoScene>()
    fun get(key: String): VideoScene = values[key] ?: VideoScene()
    fun put(key: String, scene: VideoScene) {
        values.remove(key); values[key] = scene
        while (values.size > 16) values.remove(values.keys.first())
    }
    fun clear() { values.clear() }
}
