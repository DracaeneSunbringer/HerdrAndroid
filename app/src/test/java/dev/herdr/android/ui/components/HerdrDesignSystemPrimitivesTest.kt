package dev.herdr.android.ui.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.herdr.android.ui.HerdrToastLevel
import dev.herdr.android.ui.HerdrToastMessage
import dev.herdr.android.ui.QueuedDispatchMode
import dev.herdr.android.ui.inferToastLevel
import dev.herdr.android.ui.theme.HerdrType
import dev.herdr.android.ui.theme.withTabularNums
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HerdrDesignSystemPrimitivesTest {
    @Test
    fun tabularTextStylesEnableTnumFeature() {
        assertEquals("tnum", HerdrType.TabularLabel.fontFeatureSettings)
        assertEquals("tnum", HerdrType.TabularCaption.fontFeatureSettings)
        assertEquals("tnum", HerdrType.TabularMono.fontFeatureSettings)
        assertEquals("tnum", TextStyle.Default.withTabularNums().fontFeatureSettings)
    }

    @Test
    fun minHeightTokensPreserveBaselineVisualDensity() {
        assertEquals(46.dp, HerdrType.MinHeight.PrimaryButton)
        assertEquals(40.dp, HerdrType.MinHeight.SegmentedControl)
        assertEquals(36.dp, HerdrType.MinHeight.SingleLineInput)
        assertEquals(34.dp, HerdrType.MinHeight.FilterTab)
        assertEquals(32.dp, HerdrType.MinHeight.HeaderBar)
        assertEquals(30.dp, HerdrType.MinHeight.ToolChip)
        assertEquals(28.dp, HerdrType.MinHeight.CompactChip)
    }

    @Test
    fun concentricRadiusMatchesInnerEqualsOuterMinusPadding() {
        // HerdrSegmented: outer 9.dp - padding 4.dp = 5.dp
        assertEquals(5.dp, HerdrShapes.concentricRadius(outer = 9.dp, padding = 4.dp))
        // PresetTargetCard: outer 12.dp - padding 4.dp = 8.dp
        assertEquals(8.dp, HerdrShapes.concentricRadius(outer = 12.dp, padding = 4.dp))
        // Clamps safely at 0.dp when padding exceeds outer.
        assertEquals(0.dp, HerdrShapes.concentricRadius(outer = 4.dp, padding = 8.dp))
    }

    @Test
    fun buttonContentPaddingAppliesOpticalBalanceWhenIconPresent() {
        val compactWithIcon = herdrButtonContentPadding(compact = true, hasIcon = true)
        assertTrue(
            compactWithIcon.calculateLeftPadding(LayoutDirection.Ltr) <
                compactWithIcon.calculateRightPadding(LayoutDirection.Ltr),
        )

        val compactNoIcon = herdrButtonContentPadding(compact = true, hasIcon = false)
        assertEquals(
            compactNoIcon.calculateLeftPadding(LayoutDirection.Ltr),
            compactNoIcon.calculateRightPadding(LayoutDirection.Ltr),
        )

        val regularWithIcon = herdrButtonContentPadding(compact = false, hasIcon = true)
        assertTrue(
            regularWithIcon.calculateLeftPadding(LayoutDirection.Ltr) <
                regularWithIcon.calculateRightPadding(LayoutDirection.Ltr),
        )

        val regularNoIcon = herdrButtonContentPadding(compact = false, hasIcon = false)
        assertEquals(
            regularNoIcon.calculateLeftPadding(LayoutDirection.Ltr),
            regularNoIcon.calculateRightPadding(LayoutDirection.Ltr),
        )
    }

    @Test
    fun statusIndicatorShapesProvideDistinctNonColorGeometry() {
        assertEquals(6, StatusIndicatorShape.entries.toSet().size)
    }

    @Test
    fun toastMessageInferenceAndDispatchBadgesAvoidDecorativeEmojis() {
        val forbiddenSymbols = listOf("⏳", "📌", "⚠️", "✓", "⚡", "📎")
        QueuedDispatchMode.entries.forEach { mode ->
            forbiddenSymbols.forEach { symbol ->
                assertFalse(
                    "QueuedDispatchMode.${mode.name} badgeText should not contain $symbol",
                    mode.badgeText.contains(symbol),
                )
            }
        }

        assertEquals(HerdrToastLevel.ERROR, inferToastLevel("发送失败：网络中断"))
        assertEquals(HerdrToastLevel.WARNING, inferToastLevel("请先连接服务端"))
        assertEquals(HerdrToastLevel.SUCCESS, inferToastLevel("已同步终端列表"))
        assertEquals(HerdrToastLevel.INFO, inferToastLevel("正在刷新终端列表"))

        val msg = HerdrToastMessage(text = "测试提示", level = HerdrToastLevel.QUEUE_AUTO, id = 1L)
        assertEquals("测试提示", msg.text)
        assertEquals(HerdrToastLevel.QUEUE_AUTO, msg.level)
    }
}
