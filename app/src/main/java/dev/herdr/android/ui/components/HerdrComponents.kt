package dev.herdr.android.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.herdr.android.protocol.AgentStateWord
import dev.herdr.android.ui.theme.HerdrColors
import dev.herdr.android.ui.theme.HerdrMotion
import dev.herdr.android.ui.theme.HerdrType
import dev.herdr.android.ui.theme.LocalReducedMotion

/** Shared corner radii and concentric inner-radius helpers. */
object HerdrShapes {
    val Card = RoundedCornerShape(16.dp)
    val Block = RoundedCornerShape(12.dp)
    val Control = RoundedCornerShape(10.dp)
    val Small = RoundedCornerShape(7.dp)
    val Pill = RoundedCornerShape(999.dp)

    fun concentricRadius(
        outer: Dp,
        padding: Dp,
    ): Dp = (outer - padding).coerceAtLeast(0.dp)

    fun concentric(
        outer: Dp,
        padding: Dp,
    ): RoundedCornerShape = RoundedCornerShape(concentricRadius(outer, padding))
}

/**
 * Shared rounded-cap left accent rail for callouts, markdown H3 headings, and collapsible workbench blocks.
 */
fun Modifier.herdrAccentRail(
    color: Color,
    width: Dp = 3.dp,
    insetVertical: Dp = 0.dp,
    cornerRadius: Dp = width / 2,
): Modifier =
    drawBehind {
        val railWidthPx = width.toPx()
        val insetPx = insetVertical.toPx().coerceAtMost(size.height / 2f)
        val railHeight = (size.height - insetPx * 2f).coerceAtLeast(0f)
        val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(railWidthPx, railHeight) / 2f)
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, insetPx),
            size = Size(railWidthPx, railHeight),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
    }

/** Non-color geometric silhouette for [StatusDot] so states remain distinguishable in grayscale. */
enum class StatusIndicatorShape {
    FILLED_CIRCLE,
    DOUBLE_RING,
    DIAMOND,
    TRIANGLE,
    CHECK_BADGE,
    HOLLOW_RING,
}

/** Semantic presentation of an agent state: color + short Chinese label + non-color geometric shape. */
data class StatusTone(
    val color: Color,
    val tint: Color,
    val label: String,
    val pulsing: Boolean,
    val shape: StatusIndicatorShape = StatusIndicatorShape.FILLED_CIRCLE,
)

fun statusToneOf(
    word: AgentStateWord,
    acknowledged: Boolean = false,
): StatusTone =
    when (word) {
        AgentStateWord.BLOCKED ->
            StatusTone(
                color = HerdrColors.Blocked,
                tint = HerdrColors.BlockedSubtle,
                label = "等你处理",
                pulsing = false,
                shape = StatusIndicatorShape.DIAMOND,
            )
        AgentStateWord.ERROR ->
            StatusTone(
                color = HerdrColors.Blocked,
                tint = HerdrColors.BlockedSubtle,
                label = "出错",
                pulsing = false,
                shape = StatusIndicatorShape.TRIANGLE,
            )
        AgentStateWord.DONE ->
            if (acknowledged) {
                StatusTone(
                    color = HerdrColors.Idle,
                    tint = HerdrColors.Raised,
                    label = "已阅",
                    pulsing = false,
                    shape = StatusIndicatorShape.HOLLOW_RING,
                )
            } else {
                StatusTone(
                    color = HerdrColors.Done,
                    tint = HerdrColors.DoneSubtle,
                    label = "已完成",
                    pulsing = false,
                    shape = StatusIndicatorShape.CHECK_BADGE,
                )
            }
        AgentStateWord.WORKING ->
            StatusTone(
                color = HerdrColors.Working,
                tint = HerdrColors.WorkingSubtle,
                label = "运行中",
                pulsing = true,
                shape = StatusIndicatorShape.DOUBLE_RING,
            )
        AgentStateWord.IDLE ->
            StatusTone(
                color = HerdrColors.Idle,
                tint = HerdrColors.Raised,
                label = "空闲",
                pulsing = false,
                shape = StatusIndicatorShape.HOLLOW_RING,
            )
        AgentStateWord.NONE ->
            StatusTone(
                color = HerdrColors.Idle,
                tint = HerdrColors.Raised,
                label = "未知",
                pulsing = false,
                shape = StatusIndicatorShape.HOLLOW_RING,
            )
    }

/** Short, human app label instead of shouting the raw wire name or Windows executable path. */
fun agentAppLabel(raw: String?): String {
    val norm =
        raw
            ?.trim()
            ?.substringAfterLast('\\')
            ?.substringAfterLast('/')
            ?.removeSuffix(".exe")
            ?.removeSuffix(".EXE")
            ?.lowercase()
    return when (norm) {
        null, "" -> "Shell"
        "antigravity", "agy" -> "Antigravity"
        "codex" -> "Codex"
        "claude", "claude-code", "claude_code" -> "Claude"
        "pi" -> "Pi"
        "gemini" -> "Gemini"
        "shell", "bash", "zsh", "fish", "sh", "pwsh", "powershell", "cmd", "nu" -> "Shell"
        else -> norm.replaceFirstChar { it.uppercase() }
    }
}

private const val DOUBLE_RING_STROKE_RATIO = 0.16f
private const val DOUBLE_RING_OUTER_ALPHA = 0.55f
private const val DOUBLE_RING_INNER_RADIUS_RATIO = 0.27f
private const val TRIANGLE_TOP_Y_RATIO = 0.06f
private const val TRIANGLE_BOTTOM_Y_RATIO = 0.92f
private const val TRIANGLE_LEFT_X_RATIO = 0.04f
private const val TRIANGLE_RIGHT_X_RATIO = 0.96f
private const val CHECK_STROKE_RATIO = 0.24f
private const val CHECK_MIN_STROKE_DP = 1.3f
private const val CHECK_START_X_RATIO = 0.12f
private const val CHECK_START_Y_RATIO = 0.54f
private const val CHECK_MID_X_RATIO = 0.40f
private const val CHECK_MID_Y_RATIO = 0.82f
private const val CHECK_END_X_RATIO = 0.90f
private const val CHECK_END_Y_RATIO = 0.20f
private const val HOLLOW_RING_STROKE_RATIO = 0.22f
private const val HOLLOW_RING_MIN_STROKE_DP = 1.2f

@Composable
fun StatusDot(
    color: Color,
    size: Dp = 8.dp,
    pulsing: Boolean = false,
    shape: StatusIndicatorShape = StatusIndicatorShape.FILLED_CIRCLE,
    contentDescription: String? = null,
) {
    val reducedMotion = LocalReducedMotion.current
    val shouldAnimatePulse = HerdrMotion.shouldPulse(pulsing, reducedMotion)
    val pulseState =
        if (shouldAnimatePulse) {
            val transition = rememberInfiniteTransition(label = "status-pulse")
            transition.animateFloat(
                initialValue = 1f,
                targetValue = 0.35f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "status-pulse-alpha",
            )
        } else {
            null
        }
    val semanticsModifier =
        if (contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else {
            Modifier
        }
    Box(
        modifier =
            Modifier
                .size(size)
                .then(semanticsModifier)
                .drawBehind {
                    drawStatusIndicatorShape(
                        shape = shape,
                        color = color,
                        alpha = pulseState?.value ?: 1f,
                    )
                },
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStatusIndicatorShape(
    shape: StatusIndicatorShape,
    color: Color,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val minDim = minOf(w, h)
    when (shape) {
        StatusIndicatorShape.FILLED_CIRCLE -> drawCircle(color = color, alpha = alpha)
        StatusIndicatorShape.DOUBLE_RING -> {
            val ringStroke = (minDim * DOUBLE_RING_STROKE_RATIO).coerceAtLeast(1.dp.toPx())
            drawCircle(
                color = color,
                radius = (minDim - ringStroke) / 2f,
                alpha = alpha * DOUBLE_RING_OUTER_ALPHA,
                style = Stroke(width = ringStroke),
            )
            drawCircle(color = color, radius = minDim * DOUBLE_RING_INNER_RADIUS_RATIO, alpha = alpha)
        }
        StatusIndicatorShape.DIAMOND -> {
            val path =
                Path().apply {
                    moveTo(w / 2f, 0f)
                    lineTo(w, h / 2f)
                    lineTo(w / 2f, h)
                    lineTo(0f, h / 2f)
                    close()
                }
            drawPath(path = path, color = color, alpha = alpha)
        }
        StatusIndicatorShape.TRIANGLE -> {
            val path =
                Path().apply {
                    moveTo(w / 2f, h * TRIANGLE_TOP_Y_RATIO)
                    lineTo(w * TRIANGLE_RIGHT_X_RATIO, h * TRIANGLE_BOTTOM_Y_RATIO)
                    lineTo(w * TRIANGLE_LEFT_X_RATIO, h * TRIANGLE_BOTTOM_Y_RATIO)
                    close()
                }
            drawPath(path = path, color = color, alpha = alpha)
        }
        StatusIndicatorShape.CHECK_BADGE -> {
            val strokePx = (minDim * CHECK_STROKE_RATIO).coerceAtLeast(CHECK_MIN_STROKE_DP.dp.toPx())
            val path =
                Path().apply {
                    moveTo(w * CHECK_START_X_RATIO, h * CHECK_START_Y_RATIO)
                    lineTo(w * CHECK_MID_X_RATIO, h * CHECK_MID_Y_RATIO)
                    lineTo(w * CHECK_END_X_RATIO, h * CHECK_END_Y_RATIO)
                }
            drawPath(
                path = path,
                color = color,
                alpha = alpha,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        StatusIndicatorShape.HOLLOW_RING -> {
            val ringStroke = (minDim * HOLLOW_RING_STROKE_RATIO).coerceAtLeast(HOLLOW_RING_MIN_STROKE_DP.dp.toPx())
            drawCircle(
                color = color,
                radius = (minDim - ringStroke) / 2f,
                alpha = alpha,
                style = Stroke(width = ringStroke),
            )
        }
    }
}

/** Dot + short label, e.g. "● 运行中". No pill background. */
@Composable
fun StatusLabel(
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StatusDot(tone.color, 7.dp, tone.pulsing, shape = tone.shape)
        Spacer(Modifier.width(6.dp))
        Text(text = tone.label, style = HerdrType.Caption, color = tone.color, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

enum class HerdrButtonKind { Primary, Tonal, Neutral, Ghost, Danger }

/**
 * Computes optical content padding for [HerdrButton]: when a leading icon is present, the start
 * padding is slightly tightened so the icon + label feel visually centered.
 */
fun herdrButtonContentPadding(
    compact: Boolean,
    hasIcon: Boolean,
): PaddingValues {
    val vertical = if (compact) 6.dp else 8.dp
    val end = if (compact) 12.dp else 16.dp
    val start =
        if (hasIcon) {
            if (compact) 10.dp else 12.dp
        } else {
            end
        }
    return PaddingValues(start = start, end = end, top = vertical, bottom = vertical)
}

@Composable
fun HerdrButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: HerdrButtonKind = HerdrButtonKind.Neutral,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val (bg, fg) =
        when (kind) {
            HerdrButtonKind.Primary -> HerdrColors.Accent to HerdrColors.OnAccent
            HerdrButtonKind.Tonal -> HerdrColors.AccentSubtle to HerdrColors.Accent
            HerdrButtonKind.Neutral -> HerdrColors.Raised to HerdrColors.Foreground
            HerdrButtonKind.Ghost -> Color.Transparent to HerdrColors.Muted
            HerdrButtonKind.Danger -> HerdrColors.BlockedSubtle to HerdrColors.Blocked
        }
    val contentPadding = herdrButtonContentPadding(compact = compact, hasIcon = icon != null)
    Row(
        modifier =
            modifier
                .heightIn(min = if (compact) HerdrType.MinHeight.FilterTab else HerdrType.MinHeight.SegmentedControl)
                .clip(HerdrShapes.Control)
                .background(if (enabled) bg else HerdrColors.Raised)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled) fg else HerdrColors.Dim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = HerdrType.Label,
            color = if (enabled) fg else HerdrColors.Dim,
            fontWeight = if (kind == HerdrButtonKind.Primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Adaptive primary/action button container enforcing a minimum height while expanding safely
 * under large system font scales. Pair with `Row(Modifier.height(IntrinsicSize.Min))` and
 * `.fillMaxHeight()` for side-by-side equal-height buttons.
 */
@Suppress("LongParameterList")
@Composable
fun HerdrActionButton(
    background: Color,
    modifier: Modifier = Modifier,
    minHeight: Dp = HerdrType.MinHeight.PrimaryButton,
    shape: Shape = RoundedCornerShape(11.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = minHeight)
                .clip(shape)
                .background(background)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Adaptive interactive pill/chip container using `.heightIn(min = ...)` and safe vertical padding.
 */
@Suppress("LongParameterList")
@Composable
fun HerdrAdaptiveChip(
    background: Color,
    modifier: Modifier = Modifier,
    minHeight: Dp = HerdrType.MinHeight.CompactChip,
    shape: Shape = HerdrShapes.Pill,
    borderWidth: Dp = 0.dp,
    borderColor: Color = Color.Transparent,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(5.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .heightIn(min = minHeight)
                .clip(shape)
                .background(background)
                .then(
                    if (borderWidth > 0.dp) {
                        Modifier.border(borderWidth, borderColor, shape)
                    } else {
                        Modifier
                    },
                ).then(
                    if (onClick != null) {
                        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ).padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
        content = content,
    )
}

/**
 * Adaptive single-line input box container using `.heightIn(min = ...)` and balanced vertical padding.
 */
@Suppress("LongParameterList")
@Composable
fun HerdrSingleLineInputContainer(
    modifier: Modifier = Modifier,
    minHeight: Dp = HerdrType.MinHeight.SingleLineInput,
    shape: Shape = HerdrShapes.Small,
    background: Color = HerdrColors.Raised,
    borderWidth: Dp = 0.dp,
    borderColor: Color = Color.Transparent,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = minHeight)
                .clip(shape)
                .background(background)
                .then(
                    if (borderWidth > 0.dp) {
                        Modifier.border(borderWidth, borderColor, shape)
                    } else {
                        Modifier
                    },
                ).padding(contentPadding),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

@Composable
fun HerdrIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = HerdrColors.Muted,
    background: Color = Color.Transparent,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val safeSize = size.coerceAtLeast(24.dp)
    Box(
        modifier =
            modifier
                .size(safeSize)
                .clip(CircleShape)
                .background(background)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/**
 * Accessible compact button wrapper that guarantees at least a 24x24 dp touch target
 * (or 48x48 dp when [expandTouchTarget] is enabled), explicit [Role.Button], and a non-null
 * [contentDescription] for TalkBack and Switch Access.
 */
@Composable
fun HerdrCompactActionTarget(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    expandTouchTarget: Boolean = false,
    minSize: Dp = if (expandTouchTarget) 48.dp else 24.dp,
    shape: Shape = CircleShape,
    background: Color = Color.Transparent,
    stateDescriptionText: String? = null,
    clearChildSemantics: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val effectiveMinSize = minSize.coerceAtLeast(24.dp)
    val semanticsModifier =
        if (clearChildSemantics) {
            Modifier.clearAndSetSemantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
                if (stateDescriptionText != null) {
                    this.stateDescription = stateDescriptionText
                }
            }
        } else {
            Modifier.semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                this.role = Role.Button
                if (stateDescriptionText != null) {
                    this.stateDescription = stateDescriptionText
                }
            }
        }
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = effectiveMinSize, minHeight = effectiveMinSize)
                .clip(shape)
                .background(background)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .then(semanticsModifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Accessible compact interactive chip supporting tap and optional long-press actions,
 * enforcing at least a 24.dp height (or 48.dp when [expandTouchTarget] is enabled).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HerdrCompactChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    contentDescription: String? = null,
    enabled: Boolean = true,
    expandTouchTarget: Boolean = false,
    minHeight: Dp = if (expandTouchTarget) 48.dp else 24.dp,
    shape: Shape = RoundedCornerShape(6.dp),
    background: Color = HerdrColors.Raised,
    contentPadding: PaddingValues = PaddingValues(horizontal = 7.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(4.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val effectiveMinHeight = minHeight.coerceAtLeast(24.dp)
    val semModifier =
        if (contentDescription != null) {
            Modifier.semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
        } else {
            Modifier.semantics(mergeDescendants = true) {}
        }
    Row(
        modifier =
            modifier
                .heightIn(min = effectiveMinHeight)
                .clip(shape)
                .background(background)
                .then(semModifier)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClickLabel,
                ).padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
        content = content,
    )
}

/** Elevated container with a hairline border across both light and dark themes. */
@Composable
fun HerdrCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Card)
                .background(HerdrColors.Surface)
                .border(
                    width = 0.75.dp,
                    color = HerdrColors.Border.copy(alpha = if (HerdrColors.IsLight) 0.9f else 0.7f),
                    shape = HerdrShapes.Card,
                ).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(contentPadding),
        content = content,
    )
}

/** Small uppercase-ish section label with an optional muted count: "需要处理  2". */
@Composable
fun SectionEyebrow(
    text: String,
    count: Int? = null,
    color: Color = HerdrColors.Muted,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { heading() }
                .padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, style = HerdrType.Caption, color = color, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$count",
                style = HerdrType.TabularCaption,
                color = HerdrColors.Dim,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** A text tab used for filters: selected = foreground text on raised capsule, others = muted text. */
@Suppress("LongParameterList")
@Composable
fun HerdrFilterTab(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    dotColor: Color? = null,
    dotShape: StatusIndicatorShape = StatusIndicatorShape.FILLED_CIRCLE,
    dotContentDescription: String? = null,
) {
    Row(
        modifier =
            Modifier
                .heightIn(min = HerdrType.MinHeight.FilterTab)
                .clip(HerdrShapes.Pill)
                .background(if (selected) HerdrColors.Raised else Color.Transparent)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null) {
            StatusDot(dotColor, 6.dp, shape = dotShape, contentDescription = dotContentDescription)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = HerdrType.Label,
            color = if (selected) HerdrColors.Foreground else HerdrColors.Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
        if (count != null && count > 0) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = "$count",
                style = HerdrType.TabularCaption,
                color = if (selected) HerdrColors.Muted else HerdrColors.Dim,
                maxLines = 1,
            )
        }
    }
}

/** Two-option segmented control (e.g. 阅读 | 终端). */
@Composable
fun HerdrSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(HerdrShapes.Small)
                .background(HerdrColors.Raised)
                .border(0.6.dp, HerdrColors.Border, HerdrShapes.Small)
                .selectableGroup()
                .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val itemShape = HerdrShapes.concentric(7.dp, 2.dp)
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier =
                    Modifier
                        .heightIn(min = HerdrType.MinHeight.SegmentedItem)
                        .clip(itemShape)
                        .background(if (selected) HerdrColors.Surface else Color.Transparent)
                        .then(
                            if (selected) {
                                Modifier.border(0.6.dp, HerdrColors.Border.copy(alpha = 0.7f), itemShape)
                            } else {
                                Modifier
                            },
                        ).selectable(selected = selected, role = Role.Tab, onClick = { onSelect(idx) })
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = HerdrType.Caption.copy(fontSize = 11.5.sp),
                    color = if (selected) HerdrColors.Foreground else HerdrColors.Muted,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Grouped list container (iOS inset-grouped style) with hairline dividers between rows. */
@Composable
fun HerdrGroupedList(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Card)
                .background(HerdrColors.Surface)
                .border(
                    width = 0.75.dp,
                    color = HerdrColors.Border.copy(alpha = if (HerdrColors.IsLight) 0.9f else 0.7f),
                    shape = HerdrShapes.Card,
                ),
        content = content,
    )
}

@Composable
fun HerdrDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = startIndent)
                .height(0.6.dp)
                .background(HerdrColors.Border.copy(alpha = 0.85f)),
    )
}

/** On/off switch in theme colors. */
@Composable
fun HerdrToggle(
    checked: Boolean,
    onClick: (() -> Unit)?,
) {
    Switch(
        checked = checked,
        onCheckedChange =
            if (onClick != null) {
                { onClick() }
            } else {
                null
            },
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = HerdrColors.OnAccent,
                checkedTrackColor = HerdrColors.Accent,
                checkedBorderColor = HerdrColors.Accent,
                uncheckedThumbColor = HerdrColors.Dim,
                uncheckedTrackColor = HerdrColors.Raised,
                uncheckedBorderColor = HerdrColors.InputBorder,
            ),
    )
}

/**
 * Accessible toggle row merging title, optional subtitle, and [HerdrToggle] into a single
 * [Role.Switch] semantic node. Optional [auxAction] renders outside the merged switch node so
 * secondary actions (such as battery-whitelist) remain independently focusable.
 */
@Composable
fun HerdrToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    auxAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .clip(HerdrShapes.Control)
                    .toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = { onToggle() },
                    ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    color = HerdrColors.Foreground,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = HerdrColors.Muted,
                        fontSize = 11.sp,
                    )
                }
            }
            if (auxAction == null) {
                HerdrToggle(checked = checked, onClick = null)
            }
        }
        if (auxAction != null) {
            auxAction()
            Box(
                modifier =
                    Modifier
                        .clip(HerdrShapes.Pill)
                        .toggleable(
                            value = checked,
                            role = Role.Switch,
                            onValueChange = { onToggle() },
                        ).semantics {
                            contentDescription = title
                        },
            ) {
                HerdrToggle(checked = checked, onClick = null)
            }
        }
    }
}

/**
 * Shared accessible modal bottom sheet wrapper built on Material 3 [ModalBottomSheet]
 * with [skipPartiallyExpanded = true] for reliable TalkBack focus trapping, Escape/Back dismissal,
 * and nested LazyColumn scroll handoff.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HerdrModalBottomSheet(
    onDismiss: () -> Unit,
    containerColor: Color = HerdrColors.Surface,
    shape: Shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    borderWidth: Dp = 0.75.dp,
    scrimColor: Color = Color.Black.copy(alpha = if (HerdrColors.IsLight) 0.36f else 0.56f),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        contentColor = HerdrColors.Foreground,
        scrimColor = scrimColor,
        dragHandle = null,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .border(borderWidth, HerdrColors.Border, shape)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

/** Single-line text with ellipsis, the default for metadata rows. */
@Composable
fun OneLine(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Row that spaces its children with the standard 8dp gap and centers them vertically. */
@Composable
fun HRow(
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

enum class AlertCalloutTone {
    BLOCKED,
    WORKING,
    DONE,
    ACCENT,
}

data class AlertCalloutSpec(
    val tone: AlertCalloutTone,
    val icon: ImageVector?,
    val label: String?,
)

fun resolveAlertCalloutSpec(alertKind: String?): AlertCalloutSpec =
    when (alertKind?.trim()?.uppercase()) {
        "CAUTION" -> AlertCalloutSpec(AlertCalloutTone.BLOCKED, HerdrIcons.AlertTriangle, "注意")
        "WARNING" -> AlertCalloutSpec(AlertCalloutTone.WORKING, HerdrIcons.AlertTriangle, "警告")
        "TIP" -> AlertCalloutSpec(AlertCalloutTone.DONE, HerdrIcons.Sparkle, "提示")
        "IMPORTANT" -> AlertCalloutSpec(AlertCalloutTone.ACCENT, HerdrIcons.InfoCircle, "重要")
        "NOTE" -> AlertCalloutSpec(AlertCalloutTone.ACCENT, HerdrIcons.InfoCircle, "说明")
        else -> AlertCalloutSpec(AlertCalloutTone.ACCENT, null, null)
    }

@Composable
fun HerdrAlertCalloutCard(
    alertKind: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = resolveAlertCalloutSpec(alertKind)
    val barColor =
        when (spec.tone) {
            AlertCalloutTone.BLOCKED -> HerdrColors.Blocked
            AlertCalloutTone.WORKING -> HerdrColors.Working
            AlertCalloutTone.DONE -> HerdrColors.Done
            AlertCalloutTone.ACCENT -> HerdrColors.Accent
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Small)
                .background(HerdrColors.Surface)
                .border(0.6.dp, HerdrColors.Border, HerdrShapes.Small)
                .herdrAccentRail(color = barColor)
                .padding(start = 13.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (spec.icon != null && spec.label != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = barColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = spec.label,
                    style = HerdrType.Caption,
                    color = barColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        content()
    }
}

@Composable
fun HerdrBottomSheetOverlay(
    onDismiss: () -> Unit,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = HerdrColors.Surface,
    borderWidth: Dp = 0.75.dp,
    scrimAlpha: Float = if (HerdrColors.IsLight) 0.36f else 0.56f,
    closeButtonSize: Dp = 30.dp,
    closeIconSize: Dp = 16.dp,
    closeContentDescription: String = "关闭",
    contentSpacing: Dp = 10.dp,
    headerSpacing: Dp = 0.dp,
    headerContent: @Composable RowScope.() -> Unit,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    aboveDividerContent: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetShape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
    HerdrModalBottomSheet(
        onDismiss = onDismiss,
        containerColor = containerColor,
        shape = sheetShape,
        borderWidth = borderWidth,
        scrimColor = Color.Black.copy(alpha = scrimAlpha),
        verticalArrangement = Arrangement.spacedBy(contentSpacing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(headerSpacing),
        ) {
            headerContent()
            headerTrailing?.invoke(this)
            Box(
                modifier =
                    Modifier
                        .size(closeButtonSize)
                        .clip(CircleShape)
                        .background(HerdrColors.Raised)
                        .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = closeContentDescription,
                    tint = HerdrColors.Muted,
                    modifier = Modifier.size(closeIconSize),
                )
            }
        }
        aboveDividerContent?.invoke(this)
        HerdrDivider()
        content()
    }
}
