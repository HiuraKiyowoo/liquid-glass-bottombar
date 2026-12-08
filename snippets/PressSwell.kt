/*
 * PressSwell — the entire press physics in ~40 lines.
 *
 * Trimmed from app/.../GlassMotion.kt. Drops the drag handling, keeps what
 * makes a press feel physical:
 *
 *   - parallel springs with DIFFERENT specs per property (that's the trick;
 *     a single spring on a single scale looks like a zoom, not a swell)
 *   - X and Y swell at different rates (~squash)
 *   - an additive radial sheen under the finger
 *
 * Exposed as three values you can feed straight into drawBackdrop.
 */
package com.example.liquidglass.snippets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Convx's 78/56 — a ~39% swell under the finger. */
private const val PressedScale = 78f / 56f

@Stable
class PressSwell internal constructor(private val scope: CoroutineScope) {

    // One spring per property, each tuned for a different perceived mass.
    // The press itself is critically damped and fast: the glass must appear
    // on touch, not ease in over ~300ms. Only the scale springs bounce.
    private val pressSpec = spring<Float>(1f, 1000f, 0.001f)
    // The sheen lands a beat later than the press, on its own soft spring.
    private val sheenSpec = spring<Float>(0.5f, 300f, 0.001f)
    private val scaleXSpec = spring<Float>(0.6f, 250f, 0.001f)
    private val scaleYSpec = spring<Float>(0.7f, 250f, 0.001f) // softer → hint of gravity

    private val pressAnim = Animatable(0f, 0.001f)
    private val sheenAnim = Animatable(0f, 0.001f)
    private val scaleXAnim = Animatable(1f, 0.001f)
    private val scaleYAnim = Animatable(1f, 0.001f)
    private val fingerAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startFinger = Offset.Zero

    /** 0..1 — feed to lens height, rim alpha, shadow alpha. */
    val progress: Float get() = pressAnim.value
    val scaleX: Float get() = scaleXAnim.value
    val scaleY: Float get() = scaleYAnim.value

    /** Finger position relative to where it went down. */
    val finger: Offset get() = fingerAnim.value - startFinger

    val modifier: Modifier = Modifier.pointerInput(this) {
        awaitEachGesture {
            // Initial pass + requireUnconsumed=false: nothing can hide the
            // stream from us, and we never consume, so scrolling still works.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            startFinger = down.position
            scope.launch {
                // Each in its own coroutine so they run CONCURRENTLY with
                // different specs. A single chain would serialise them.
                launch { pressAnim.animateTo(1f, pressSpec) }
                launch { sheenAnim.animateTo(1f, sheenSpec) }
                launch { scaleXAnim.animateTo(PressedScale, scaleXSpec) }
                launch { scaleYAnim.animateTo(PressedScale, scaleYSpec) }
                launch { fingerAnim.snapTo(startFinger) } // snap: sheen must not lag
            }

            // Walk the stream manually so a second finger doesn't count as a press.
            var pointer = down.id
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                if (change.changedToUpIgnoreConsumed()) {
                    val otherDown = event.changes.firstOrNull { it.pressed }
                    if (otherDown == null) break else pointer = otherDown.id
                } else if (change.previousPosition != change.position) {
                    scope.launch { fingerAnim.snapTo(change.position) }
                }
            }

            scope.launch {
                launch { pressAnim.animateTo(0f, pressSpec) }
                launch { sheenAnim.animateTo(0f, sheenSpec) }
                launch { scaleXAnim.animateTo(1f, scaleXSpec) }
                launch { scaleYAnim.animateTo(1f, scaleYSpec) }
                launch { fingerAnim.animateTo(startFinger, spring(0.5f, 300f, Offset.VisibilityThreshold)) }
            }
        }
    }

    /**
     * Additive sheen drawn OVER the glass so the surface reads as lighting up
     * where it is touched, not merely scaling.
     */
    val sheen: Modifier = Modifier.drawWithContent {
        val p = sheenAnim.value
        if (p > 0f) {
            drawRect(Color.White.copy(alpha = 0.08f * p), blendMode = BlendMode.Plus)
            val pos = fingerAnim.value - startFinger
            val spot = Color.White.copy(alpha = 0.15f * p)
            drawRect(
                brush = Brush.radialGradient(
                    // Flat from 0→0.5 then fade: a two-stop gradient gives a
                    // bright pinpoint instead of a soft pool.
                    colorStops = arrayOf(0f to spot, 0.5f to spot, 1f to Color.White.copy(alpha = 0f)),
                    center = Offset(pos.x.coerceIn(0f, size.width), pos.y.coerceIn(0f, size.height)),
                    radius = (size.minDimension * 1.5f).coerceAtLeast(1f),
                ),
                blendMode = BlendMode.Plus, // additive: lights up, doesn't wash out
            )
        }
        drawContent()
    }
}

@Composable
fun rememberPressSwell(): PressSwell {
    val scope = rememberCoroutineScope()
    return remember(scope) { PressSwell(scope) }
}

/*
 * ── Usage ─────────────────────────────────────────────────────────────────
 *
 *   val press = rememberPressSwell()
 *
 *   Box(
 *       press.modifier
 *           .drawBackdrop(
 *               backdrop = puckBackdrop,          // page + bar surface fade
 *               shape = { Capsule },
 *               effects = {
 *                   vibrancy()
 *                   blur(RestBlur.toPx() * (1f - press.progress))
 *                   lens(
 *                       refractionHeight = 10.dp.toPx() * press.progress,
 *                       refractionAmount = 14.dp.toPx() * press.progress,
 *                       chromaticAberration = true,
 *                       chromaticAberrationAmount = 0.5f,
 *                   )
 *               },
 *               highlight  = { Highlight.Default.copy(alpha = press.progress) },
 *               shadow     = { Shadow(alpha = press.progress) },
 *               innerShadow = { InnerShadow(radius = 8.dp * press.progress, alpha = press.progress) },
 *               onDrawSurface = {
 *                   drawRect(Color.White.copy(alpha = 0.10f * (1f - press.progress)))
 *                   drawRect(Color.Black.copy(alpha = 0.03f * press.progress))
 *               },
 *               layerBlock = { scaleX = press.scaleX; scaleY = press.scaleY },
 *           )
 *           .then(press.sheen)                     // sheen sits ON the glass
 *   )
 *
 * The second layer (the refracted glyphs) lives in SelectionPuck.kt; this
 * snippet only covers the physics + sheen.
 */
