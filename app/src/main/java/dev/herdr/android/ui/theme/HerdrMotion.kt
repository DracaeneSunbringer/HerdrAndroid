package dev.herdr.android.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * CompositionLocal propagating system reduced-motion preference derived from
 * [Settings.Global.ANIMATOR_DURATION_SCALE].
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * Sanitizes an animator duration scale value, falling back to `1f` when the value is non-finite.
 */
fun sanitizeAnimatorDurationScale(scale: Float): Float = if (scale.isFinite()) scale else 1f

/**
 * Returns `true` when system animator duration scale indicates reduced motion (`<= 0f`).
 * Non-finite values fall back to `1f` (reduced motion disabled).
 */
fun isReducedMotionEnabled(scale: Float): Boolean = sanitizeAnimatorDurationScale(scale) <= 0f

/**
 * Safely reads [Settings.Global.ANIMATOR_DURATION_SCALE], returning `1f` if reading fails
 * (e.g. restricted ROM or unit test environment) or yields a non-finite value.
 */
@Suppress("TooGenericExceptionCaught")
fun readAnimatorDurationScale(context: Context): Float =
    try {
        val raw =
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        sanitizeAnimatorDurationScale(raw)
    } catch (_: Throwable) {
        1f
    }

/**
 * Reads system reduced-motion preference and refreshes whenever the host lifecycle resumes.
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reducedMotion by remember(context) {
        mutableStateOf(isReducedMotionEnabled(readAnimatorDurationScale(context)))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    reducedMotion = isReducedMotionEnabled(readAnimatorDurationScale(context))
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return reducedMotion
}

/**
 * Shared asymmetric motion presets and reduced-motion degradation helpers.
 * Exit durations are intentionally shorter than enter durations so dismissals feel crisp.
 */
object HerdrMotion {
    const val EXPAND_ENTER_DURATION_MS: Int = 200
    const val EXPAND_EXIT_DURATION_MS: Int = 120
    const val FLOATING_ENTER_DURATION_MS: Int = 180
    const val FLOATING_EXIT_DURATION_MS: Int = 110

    fun shouldPulse(
        pulsing: Boolean,
        reducedMotion: Boolean,
    ): Boolean = pulsing && !reducedMotion

    fun expandEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(
                animationSpec =
                    tween(
                        durationMillis = EXPAND_ENTER_DURATION_MS,
                        easing = FastOutSlowInEasing,
                    ),
            ) +
                expandVertically(
                    animationSpec =
                        tween(
                            durationMillis = EXPAND_ENTER_DURATION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                )
        }

    fun expandExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(
                animationSpec =
                    tween(
                        durationMillis = EXPAND_EXIT_DURATION_MS,
                        easing = FastOutLinearInEasing,
                    ),
            ) +
                shrinkVertically(
                    animationSpec =
                        tween(
                            durationMillis = EXPAND_EXIT_DURATION_MS,
                            easing = FastOutLinearInEasing,
                        ),
                )
        }

    fun floatingEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            fadeIn(
                animationSpec =
                    tween(
                        durationMillis = FLOATING_ENTER_DURATION_MS,
                        easing = FastOutSlowInEasing,
                    ),
            ) +
                slideInVertically(
                    animationSpec =
                        tween(
                            durationMillis = FLOATING_ENTER_DURATION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    initialOffsetY = { it / 3 },
                )
        }

    fun floatingExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            fadeOut(
                animationSpec =
                    tween(
                        durationMillis = FLOATING_EXIT_DURATION_MS,
                        easing = FastOutLinearInEasing,
                    ),
            ) +
                slideOutVertically(
                    animationSpec =
                        tween(
                            durationMillis = FLOATING_EXIT_DURATION_MS,
                            easing = FastOutLinearInEasing,
                        ),
                    targetOffsetY = { it / 3 },
                )
        }
}

/**
 * Shared [AnimatedVisibility] wrapper that respects [LocalReducedMotion] and uses asymmetric
 * enter/exit curves (shorter exit than enter).
 */
@Composable
fun HerdrAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    label: String = "herdr-visibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val enter =
        if (floating) {
            HerdrMotion.floatingEnter(reducedMotion)
        } else {
            HerdrMotion.expandEnter(reducedMotion)
        }
    val exit =
        if (floating) {
            HerdrMotion.floatingExit(reducedMotion)
        } else {
            HerdrMotion.expandExit(reducedMotion)
        }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        label = label,
        content = content,
    )
}
