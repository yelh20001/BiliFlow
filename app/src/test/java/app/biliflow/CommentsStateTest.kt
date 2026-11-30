package app.biliflow

import kotlinx.coroutines.*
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
}
