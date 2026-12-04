package app.biliflow

import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CommentsStateTest {
    private fun comment(id: Long) = Comment(id, "name", "", "$id", 0, 0, 0)
    @Test fun paginationDeduplicatesPinnedCommentsAndRefreshReplacesPages() = runBlocking {
        var generation = 0
        val state = CommentsState(this) { page ->
            if (generation == 1) CommentPage(listOf(comment(9)), false, 1)
            else CommentPage(if (page == 1) listOf(comment(1), comment(2)) else listOf(comment(1), comment(3)), page == 1, 3)
        }
        state.load(); yield(); state.load(); yield()
        assertEquals(listOf(1L, 2L, 3L), state.items.map { it.id }); assertEquals(2, state.page)
        generation = 1; state.load(true); yield()
        assertEquals(listOf(9L), state.items.map { it.id }); assertEquals(1, state.page); assertFalse(state.more)
    }
    @Test fun refreshingDuringPageLoadRejectsOldResponse() = runBlocking {
        val old = CompletableDeferred<CommentPage>(); var calls = 0
        val state = CommentsState(this) { calls++; if (calls == 1) withContext(NonCancellable) { old.await() } else CommentPage(listOf(comment(9)), false, 1) }
        state.load(); yield(); state.load(true); yield()
        old.complete(CommentPage(listOf(comment(1)), true, 2)); yield()
        assertEquals(listOf(9L), state.items.map { it.id }); assertFalse(state.loading)
    }

    @Test fun buildReplyTreeReconstructsNestedChainAndGuides() {
        val root = Comment(100L, "迹月bird", "", "学习中", 0, 1, 4)
        val r1 = Comment(101L, "Vesper_希", "", "汇报进度", 0, 2, 0, parent = 100L, root = 100L)
        val r2 = Comment(102L, "迹月bird", "", "回复 @Vesper_希 :就不能叫你也来吗", 0, 3, 0, parent = 101L, root = 100L)
        val r3 = Comment(103L, "Vesper_希", "", "回复 @迹月bird :抽查还没取消", 0, 4, 0, parent = 102L, root = 100L)
        val r4 = Comment(104L, "路人", "", "加油", 0, 5, 0, parent = 100L, root = 100L)

        val tree = buildReplyTree(root, listOf(r1, r2, r3, r4), maxDepth = 3)
        assertEquals(listOf(101L, 102L, 103L, 104L), tree.map { it.comment.id })
        assertEquals(listOf(0, 1, 2, 0), tree.map { it.depth })
        assertEquals(listOf(false, true, true, true), tree.map { it.isLastSibling })
        assertEquals(listOf(true, true, false, false), tree.map { it.hasChild })
        assertEquals(listOf(emptyList(), listOf(true), listOf(true, false), emptyList()), tree.map { it.ancestorGuides })
        assertEquals("就不能叫你也来吗", stripReplyPrefix(r2.text, tree[1].parentName))
    }

    @Test fun buildReplyTreeFallsBackToMentionPrefixAndClampsDepthSafely() {
        val root = Comment(1L, "Root", "", "root", 0, 1, 5)
        val a = Comment(2L, "Alice", "", "hi", 0, 2, 0)
        val b = Comment(3L, "Bob", "", "回复 @Alice :hello", 0, 3, 0)
        val c = Comment(4L, "Carol", "", "回复 @Bob :yo", 0, 4, 0)
        val d = Comment(5L, "Dave", "", "回复 @Carol :deep", 0, 5, 0)
        val e = Comment(6L, "Eve", "", "回复 @Dave :deeper", 0, 6, 0)

        val tree = buildReplyTree(root, listOf(a, b, c, d, e), maxDepth = 2)
        assertEquals(listOf(2L, 3L, 4L, 5L, 6L), tree.map { it.comment.id })
        assertEquals(listOf(0, 1, 2, 2, 2), tree.map { it.depth })
        assertEquals(listOf(true, true, false, false, true), tree.map { it.isLastSibling })
        assertEquals(listOf(true, true, false, false, false), tree.map { it.hasChild })
        assertEquals("Dave", tree[4].parentName)
    }

    @Test fun buildReplyTreeHandlesCyclicParentIdsWithoutDroppingItems() {
        val root = Comment(1L, "Root", "", "root", 0, 1, 2)
        val a = Comment(2L, "A", "", "a", 0, 2, 0, parent = 3L, root = 1L)
        val b = Comment(3L, "B", "", "b", 0, 3, 0, parent = 2L, root = 1L)

        val tree = buildReplyTree(root, listOf(a, b))
        assertEquals(setOf(2L, 3L), tree.map { it.comment.id }.toSet())
    }

    @Test fun formatReplyMessagePrefixesOnlySubRepliesWithoutDuplicating() {
        assertEquals("写得真好", formatReplyMessage("  写得真好  ", "小明", isSubReply = false))
        assertEquals("回复 @小明 :确实不错", formatReplyMessage(" 确实不错 ", "小明", isSubReply = true))
        assertEquals("回复 @小明 :已经有了", formatReplyMessage("回复 @小明 :已经有了", "小明", isSubReply = true))
    }

    @Test fun parsePostedCommentHandlesServerReplyAndFallbackPayload() {
        val server = parsePostedComment(
            data = JSONObject("""{"success_toast":"发送成功","rpid":501,"root":10,"parent":20,"reply":{"rpid":501,"root":10,"parent":20,"ctime":1700000000,"like":0,"rcount":0,"member":{"uname":"测试用户","avatar":"//i0.hdslb.com/u.jpg"},"content":{"message":"回复 @乙 :收到"}}}"""),
            fallbackMessage = "回复 @乙 :收到",
            fallbackAccount = Account(1L, "备用", ""),
            root = 10L,
            parent = 20L
        )
        assertEquals(501L, server.comment.id)
        assertEquals("测试用户", server.comment.name)
        assertEquals("https://i0.hdslb.com/u.jpg", server.comment.avatar)
        assertEquals(10L, server.comment.root)
        assertEquals(20L, server.comment.parent)
        assertEquals("发送成功", server.toast)

        val fallback = parsePostedComment(
            data = JSONObject("""{"rpid":888}"""),
            fallbackMessage = "新评论",
            fallbackAccount = Account(2L, "本地账号", "https://example.com/a.png"),
            root = 0L,
            parent = 0L,
            nowSec = 1710000000L
        )
        assertEquals(888L, fallback.comment.id)
        assertEquals("本地账号", fallback.comment.name)
        assertEquals("新评论", fallback.comment.text)
        assertEquals("评论已发送", fallback.toast)
    }

    @Test fun localPrependAndReplySurviveReplicaLagOnRefresh() = runBlocking {
        val state = CommentsState(this) {
            CommentPage(listOf(comment(1), comment(2)), false, 2)
        }
        state.load(true); yield()
        val posted = Comment(99L, "我", "", "刚发的评论", 0, 10, 0)
        state.prepend(posted)
        assertEquals(listOf(99L, 1L, 2L), state.items.map { it.id })
        assertEquals(3, state.count)

        val reply = Comment(100L, "我", "", "回复1", 0, 11, 0, parent = 1L, root = 1L)
        state.recordReply(1L, reply)
        assertEquals(1, state.items.first { it.id == 1L }.replies)
        assertEquals(listOf(100L), state.items.first { it.id == 1L }.preview.map { it.id })

        // Even if server page 1 hasn't replicated comment 99 yet, refresh preserves it without duplicating
        state.load(true); yield()
        assertEquals(listOf(99L, 1L, 2L), state.items.map { it.id })
    }

    @Test fun inlineRepliesStoreExpandsAndRetainsNewlySubmittedReply() = runBlocking {
        val root = Comment(10L, "楼主", "", "主评论", 0, 1, 1)
        val existing = Comment(11L, "路人", "", "已有回复", 0, 2, 0, parent = 10L, root = 10L)
        val mine = Comment(12L, "我", "", "回复 @路人 :同意", 0, 3, 0, parent = 11L, root = 10L)
        val store = InlineRepliesStore(this) { _, _ ->
            CommentPage(listOf(existing), false, 1)
        }

        store.expandAndAddReply(root, mine)
        assertTrue(store.isExpanded(root.id))
        assertEquals(listOf(12L), store.stateFor(root.id)?.items?.map { it.id })
        yield()
        assertEquals(listOf(11L, 12L), store.stateFor(root.id)?.items?.map { it.id })
    }

    @Test fun mentionQueryDetectionInsertionAndCandidateOrdering() {
        assertEquals(MentionQuery(0, 1, ""), findActiveMentionQuery("@", 1))
        assertEquals(MentionQuery(3, 6, "小明"), findActiveMentionQuery("你好 @小明", 6))
        assertNull(findActiveMentionQuery("你好 @小明 哈哈", 9))

        val query = findActiveMentionQuery("看看 @小", 5)!!
        val (inserted, cursor) = applyMentionSelection("看看 @小", query, "小明同学")
        assertEquals("看看 @小明同学 ", inserted)
        assertEquals(inserted.length, cursor)

        val merged = mergeMentionCandidates(
            recent = listOf(MentionCandidate(1L, "最近好友", "", "最近")),
            friends = listOf(MentionCandidate(1L, "最近好友", "", "好友"), MentionCandidate(2L, "互关小明", "", "好友")),
            followed = listOf(FollowedAuthor(3L, "关注UP", "", false)),
            videoAuthor = MentionCandidate(4L, "视频作者", "", "UP主"),
            commenters = listOf(Comment(5L, "评论路人", "", "hi", 0, 0, 0)),
            query = ""
        )
        assertEquals(listOf("最近好友", "互关小明", "视频作者", "关注UP", "评论路人"), merged.map { it.name })
        assertEquals("最近", merged.first().tag)

        val filtered = mergeMentionCandidates(
            recent = listOf(MentionCandidate(1L, "最近好友", "", "最近")),
            friends = listOf(MentionCandidate(2L, "互关小明", "", "好友")),
            followed = emptyList(),
            videoAuthor = null,
            commenters = emptyList(),
            query = "小明"
        )
        assertEquals(listOf("互关小明"), filtered.map { it.name })
    }
}
