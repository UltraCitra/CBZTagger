package com.cbztagger.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFolderTreeTest {

    private data class FakeBook(val name: String, val folder: String)

    @Test
    fun buildViewGroupsRootFoldersAndFilesInNaturalOrder() {
        val books = listOf(
            FakeBook("root.cbz", ""),
            FakeBook("op1.cbz", "시리즈 10"),
            FakeBook("op2.cbz", "시리즈 2"),
            FakeBook("b1.cbz", "액션/블리치"),
            FakeBook("b2.cbz", "액션/블리치"),
            FakeBook("n1.cbz", "액션/나루토/1부"),
            FakeBook("a0.cbz", "액션"),
        )

        val root = LibraryFolderTree.buildView(books, "") { it.folder }
        assertEquals("", root.currentPath)
        assertEquals(emptyList<Pair<String, String>>(), root.breadcrumbs)
        assertEquals(listOf("root.cbz"), root.files.map { it.name })
        assertEquals(
            listOf("시리즈 2", "시리즈 10", "액션"),
            root.folders.map { it.displayName },
        )
        val actionNode = root.folders.first { it.displayName == "액션" }
        assertEquals(4, actionNode.bookCount)
        assertEquals(2, actionNode.subfolderCount)

        val actionView = LibraryFolderTree.buildView(books, "액션") { it.folder }
        assertEquals("액션", actionView.currentPath)
        assertEquals(listOf("액션" to "액션"), actionView.breadcrumbs)
        assertEquals(listOf("a0.cbz"), actionView.files.map { it.name })
        assertEquals(listOf("나루토", "블리치"), actionView.folders.map { it.displayName })
        assertEquals(1, actionView.folders.first { it.displayName == "나루토" }.subfolderCount)
        assertEquals(0, actionView.folders.first { it.displayName == "블리치" }.subfolderCount)
        assertEquals(2, actionView.folders.first { it.displayName == "블리치" }.bookCount)

        val deepView = LibraryFolderTree.buildView(books, "액션/나루토/1부") { it.folder }
        assertEquals(
            listOf("액션" to "액션", "액션/나루토" to "나루토", "액션/나루토/1부" to "1부"),
            deepView.breadcrumbs,
        )
        assertEquals(listOf("n1.cbz"), deepView.files.map { it.name })
        assertEquals("액션/나루토", LibraryFolderTree.parentPath(deepView.currentPath))
    }

    @Test
    fun buildViewFallsBackToValidAncestorWhenCurrentFolderBecomesEmpty() {
        val books = listOf(
            FakeBook("a0.cbz", "액션"),
            FakeBook("r0.cbz", ""),
        )

        val view = LibraryFolderTree.buildView(books, "액션/삭제된폴더/하위") { it.folder }
        assertEquals("액션", view.currentPath)
        assertEquals(listOf("a0.cbz"), view.files.map { it.name })

        val missingRoot = LibraryFolderTree.buildView(books, "없는폴더") { it.folder }
        assertEquals("", missingRoot.currentPath)
        assertEquals(listOf("r0.cbz"), missingRoot.files.map { it.name })
    }

    @Test
    fun paginateByHeightPacksFoldersAndBooksSeparatelyWithoutShrinkingFolderPages() {
        // 10 folders (70px each) + 2 CBZs (100px each), spacing 8px, available height fits 8 folders (8*70 + 7*8 = 616px)
        val entries = (1..10).map { "F$it" } + listOf("B1", "B2")
        val pages = LibraryFolderTree.paginateByHeight(
            items = entries,
            availableHeightPx = 616f,
            spacingPx = 8f,
        ) { name ->
            if (name.startsWith("F")) 70f else 100f
        }

        assertEquals(2, pages.size)
        assertEquals((1..8).map { "F$it" }, pages[0])
        assertEquals(listOf("F9", "F10", "B1", "B2"), pages[1])
    }
}
