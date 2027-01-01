package dev.herdr.android.ui.workbench

import androidx.compose.ui.graphics.Color
import dev.herdr.android.ui.terminal.ConversationTurn
import dev.herdr.android.ui.terminal.MarkdownDocumentParser
import dev.herdr.android.ui.terminal.TerminalSemanticBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkbenchPerformanceTest {

    private fun testPalette() = CodeHighlightPalette(
        keyword = Color(0xFF7C3AED),
        string = Color(0xFF15803D),
        comment = Color(0xFF6B7280),
        number = Color(0xFFB45309),
        type = Color(0xFF0369A1),
        annotation = Color(0xFFBE185D),
        diffAddFg = Color(0xFF166534),
        diffAddBg = Color(0xFFECFDF3),
        diffAddStrongBg = Color(0xFFBBF7D0),
        diffAddBar = Color(0xFF22C55E),
        diffDelFg = Color(0xFF991B1B),
        diffDelBg = Color(0xFFFEF2F2),
        diffDelStrongBg = Color(0xFFFECACA),
        diffDelBar = Color(0xFFEF4444),
        diffHunkFg = Color(0xFF1D4ED8),
        diffMetaFg = Color(0xFF4B5563)
    )

    private fun markdownBlock(markdown: String): TerminalSemanticBlock.MarkdownDocumentBlock {
        return TerminalSemanticBlock.MarkdownDocumentBlock(
            rawMarkdown = markdown,
            nodes = MarkdownDocumentParser.parse(markdown)
        )
    }

    private fun sampleTurn(index: Int, extraLine: String = ""): ConversationTurn {
        val md = buildString {
            appendLine("## Turn $index")
            appendLine()
            appendLine("First paragraph for turn $index.")
            appendLine()
            appendLine("```kotlin")
            appendLine("fun compute$index(x: Int): Int = x * 2")
            appendLine("```")
            appendLine()
            appendLine("Second paragraph for turn $index.")
            if (extraLine.isNotEmpty()) {
                appendLine()
                appendLine(extraLine)
            }
        }
        return ConversationTurn(
            turnIndex = index,
            stableId = "turn_$index",
            userPrompt = TerminalSemanticBlock.UserPromptBlock("Prompt $index"),
            responseBlocks = listOf(markdownBlock(md))
        )
    }

    @Test
    fun turnSliceCache_streamingDeltaOnlyReslicesModifiedTurn() {
        var sliceCalls = 0
        val cache = TurnSliceCache { blocks ->
            sliceCalls++
            sliceTurnResponseBlocks(blocks)
        }

        val initialTurns = (0 until 20).map { sampleTurn(it) }
        val firstPass = cache.sliceTurns(initialTurns)
        assertEquals(20, sliceCalls)
        assertEquals(20, firstPass.size)

        // Streaming delta modifies only the last turn; all previous 19 turns stay unchanged.
        sliceCalls = 0
        val updatedTurns = initialTurns.dropLast(1) + sampleTurn(19, extraLine = "Appended streaming line.")
        val secondPass = cache.sliceTurns(updatedTurns)

        assertEquals(
            "Streaming delta on last turn should only re-slice the modified turn",
            1,
            sliceCalls
        )
        for (i in 0 until 19) {
            val key = "turn_$i"
            assertSame(
                "Unchanged turn $key should reuse cached slice list instance",
                firstPass[key],
                secondPass[key]
            )
        }
        assertTrue(secondPass["turn_19"] != firstPass["turn_19"])

        // Switching to another terminal's turns should prune old entries and slice the new ones.
        sliceCalls = 0
        val otherTerminalTurns = listOf(
            sampleTurn(0).copy(stableId = "other_turn_0"),
            sampleTurn(1).copy(stableId = "other_turn_1")
        )
        val thirdPass = cache.sliceTurns(otherTerminalTurns)
        assertEquals(2, sliceCalls)
        assertEquals(setOf("other_turn_0", "other_turn_1"), thirdPass.keys)

        // Returning to original turn_0 proves old entry was pruned.
        sliceCalls = 0
        cache.sliceTurns(listOf(initialTurns.first()))
        assertEquals(1, sliceCalls)
    }

    @Test
    fun computeTurnStartItemIndices_matchesCollapsedAndExpandedLayouts() {
        val turns = listOf(sampleTurn(0), sampleTurn(1), sampleTurn(2))
        val cache = TurnSliceCache()
        val sliced = cache.sliceTurns(turns)

        val (startIndices, totalCount) = computeTurnStartItemIndices(
            hasCwdHeader = true,
            hasLoadEarlierBanner = false,
            hasSessionHeader = true,
            turns = turns,
            slicedByTurnKey = sliced,
            collapsedTurnKeys = setOf("turn_1"),
            hasLiveWorkingActivity = true,
            hasPendingReceiptItem = false,
            queuedPromptCount = 2
        )

        // Header items: cwdHeader(1) + sessionHeader(1) = 2
        assertEquals(2, startIndices["turn_0"])
        val turn0Items = 1 /* turnHeader */ + 1 /* userPrompt */ + sliced.getValue("turn_0").size
        assertEquals(2 + turn0Items, startIndices["turn_1"])
        // turn_1 is collapsed -> occupies 1 item
        assertEquals(2 + turn0Items + 1, startIndices["turn_2"])
        val turn2Items = 1 /* turnHeader */ + 1 /* userPrompt */ + sliced.getValue("turn_2").size
        val expectedTotal = 2 + turn0Items + 1 + turn2Items + 1 /* liveWorking */ + 2 /* queued */
        assertEquals(expectedTotal, totalCount)
    }

    @Test
    fun syntaxHighlightAndUnifiedDiff_asyncDefaultDispatcherMatchesSyncResult() {
        val palette = testPalette()
        val largeCode = buildString {
            repeat(80) { i ->
                appendLine("// Comment line $i")
                appendLine("@Suppress(\"UNUSED\")")
                appendLine("fun processItem$i(input: String): Int {")
                appendLine("    val count = ${i + 1}")
                appendLine("    return input.length + count")
                appendLine("}")
            }
        }
        val syncHighlighted = CodeSyntaxHighlighter.highlight(largeCode, "kotlin", palette)
        val asyncHighlighted = runBlocking(Dispatchers.Default) {
            CodeSyntaxHighlighter.highlight(largeCode, "kotlin", palette)
        }
        assertEquals(syncHighlighted.text, asyncHighlighted.text)
        assertEquals(syncHighlighted.spanStyles, asyncHighlighted.spanStyles)
        assertTrue("Expected syntax spans to be generated", asyncHighlighted.spanStyles.isNotEmpty())

        val largeDiff = buildString {
            appendLine("diff --git a/Example.kt b/Example.kt")
            appendLine("--- a/Example.kt")
            appendLine("+++ b/Example.kt")
            appendLine("@@ -1,32 +1,32 @@")
            repeat(32) { i ->
                when (i % 4) {
                    0 -> appendLine(" val keep$i = $i")
                    1 -> appendLine("-val oldVal$i = \"before_$i\"")
                    2 -> appendLine("+val newVal$i = \"after_$i\"")
                    else -> appendLine(" println(keep${i - 3})")
                }
            }
        }

        val fallback = buildPlainUnifiedDiffFallback(largeDiff)
        assertTrue(fallback.isCollapsible)
        assertEquals(0, fallback.addCount)
        assertEquals(0, fallback.delCount)
        assertTrue(fallback.visibleLines.isEmpty())
        assertTrue(fallback.codeAnnotated.text.isNotEmpty())

        val gutterFg = Color(0xFF9CA3AF)
        val syncCollapsed = buildRenderedUnifiedDiff(largeDiff, expanded = false, palette = palette, gutterDefaultFg = gutterFg)
        val asyncCollapsed = runBlocking(Dispatchers.Default) {
            buildRenderedUnifiedDiff(largeDiff, expanded = false, palette = palette, gutterDefaultFg = gutterFg)
        }
        assertEquals(syncCollapsed.totalLines, asyncCollapsed.totalLines)
        assertEquals(syncCollapsed.addCount, asyncCollapsed.addCount)
        assertEquals(syncCollapsed.delCount, asyncCollapsed.delCount)
        assertEquals(syncCollapsed.isCollapsible, asyncCollapsed.isCollapsible)
        assertEquals(syncCollapsed.gutterAnnotated.text, asyncCollapsed.gutterAnnotated.text)
        assertEquals(syncCollapsed.gutterAnnotated.spanStyles, asyncCollapsed.gutterAnnotated.spanStyles)
        assertEquals(syncCollapsed.codeAnnotated.text, asyncCollapsed.codeAnnotated.text)
        assertEquals(syncCollapsed.codeAnnotated.spanStyles, asyncCollapsed.codeAnnotated.spanStyles)
        assertEquals(20, asyncCollapsed.visibleLines.size)

        val asyncExpanded = runBlocking(Dispatchers.Default) {
            buildRenderedUnifiedDiff(largeDiff, expanded = true, palette = palette, gutterDefaultFg = gutterFg)
        }
        assertEquals(asyncExpanded.totalLines, asyncExpanded.visibleLines.size)
        assertTrue(asyncExpanded.addCount > 0 && asyncExpanded.delCount > 0)
    }
}
