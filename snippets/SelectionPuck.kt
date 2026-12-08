/*
 * SelectionPuck — a glass lens that only exists while you are touching it.
 *
 * This is the highest-value pattern in the repo. It shows three things at once:
 *
 *   1. Pressure-driven morphology: one `pressProgress` float drives lens
 *      height, rim alpha, shadow alpha, inner shadow and surface tint.
 *   2. Zero cost at rest: at progress 0 the lens height is 0, `lens()`
 *      early-returns, so an idle puck does no shader work at all.
 *   3. The tint flip: white tint fades OUT as the lens fades IN, otherwise
 *      the pressed glass looks like a grey pill sitting on glass.
 *
 * Reference implementation: app/.../GlassChrome.kt :: SelectionPuck
 */
package com.example.liquidglass.snippets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy
import com.example.liquidglass.backdrop.highlight.Highlight
import com.example.liquidglass.backdrop.shadow.InnerShadow
import com.example.liquidglass.backdrop.shadow.Shadow

/**
 * A capsule. Compose has no built-in one for arbitrary sizes — 50% corner
 * radius gives a perfect stadium/pill at any aspect ratio.
 */
private val Capsule = RoundedCornerShape(percent = 50)

/**
 * @param pressProgress 0 = at rest, 1 = fully pressed. Animate this with a
 *        soft spring (`spring(dampingRatio = 0.5f, stiffness = 300f)`).
 */
@Composable
fun SelectionPuck(
    backdrop: Backdrop,
    pressProgress: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(Capsule)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule },
                effects = {
                    val p = pressProgress
                    vibrancy()
                    // The lens scales with pressure. At p = 0 both values are 0
                    // and lens() early-returns — no shader, no cost.
                    lens(
                        refractionHeight = 12.dp.toPx() * p,
                        refractionAmount = 16.dp.toPx() * p,
                        // Only on a small surface, and only while pressed.
                        // 3x texture samples: fine here, never on a full bar.
                        chromaticAberration = true,
                    )
                },
                // Rim strengthens with pressure: the surface "lights up".
                highlight = {
                    Highlight.Default.copy(alpha = 0.35f + 0.65f * pressProgress)
                },
                // Sinks rather than floats.
                shadow = {
                    Shadow(radius = 10.dp, alpha = 0.35f * pressProgress)
                },
                // Thickness cue — small objects only, it fights the rim on bars.
                innerShadow = {
                    InnerShadow(radius = 6.dp, alpha = 0.5f * pressProgress)
                },
                onDrawSurface = {
                    // THE IMPORTANT BIT: cross-fade white → black as the lens
                    // takes over. Without this the pressed puck reads as a
                    // grey lozenge sitting on top of the glass.
                    drawRect(Color.White.copy(alpha = 0.10f * (1f - pressProgress)))
                    drawRect(Color.Black.copy(alpha = 0.06f * pressProgress))
                },
            ),
    )
}

/*
 * ── Wiring it up ──────────────────────────────────────────────────────────
 *
 *   val scope = rememberCoroutineScope()
 *   val press = remember { Animatable(0f) }
 *
 *   SelectionPuck(
 *       backdrop   = backdrop,
 *       pressProgress = press.value,
 *       modifier = Modifier.pointerInput(Unit) {
 *           awaitEachGesture {
 *               awaitFirstDown()
 *               scope.launch {
 *                   press.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
 *               }
 *               waitForUpOrCancellation()
 *               scope.launch {
 *                   press.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f))
 *               }
 *           }
 *       },
 *   )
 *
 * For drag-to-move behaviour see GlassMotion.kt — the key trick is that the
 * tab index is a FLOAT, so the puck can be parked between two tabs while the
 * finger is down.
 */
