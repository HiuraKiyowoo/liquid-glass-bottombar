/*
 * GlassPill — the canonical liquid-glass surface.
 *
 * Copy this file, change the package, and you have working glass.
 * The only thing you must supply is `backdrop` (see docs/02).
 *
 * Effect order is load-bearing: vibrancy → blur → lens.
 * `lens()` must be LAST or the blur smears the refraction away.
 */
package com.example.liquidglass.snippets

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy
import com.example.liquidglass.backdrop.highlight.Highlight
import com.example.liquidglass.backdrop.shadow.Shadow

/** Dark-theme fill. On light themes use Black @ 0.06. */
private val GlassFill = Color.White.copy(alpha = 0.10f)

/** The rim. Stays white in BOTH themes — glass catches light. */
private val GlassStroke = Color.White.copy(alpha = 0.24f)

/**
 * A frosted pill that samples [backdrop] with a white-lift tint and hairline rim.
 *
 * @param backdrop what is behind this surface — see docs/02-backdrop-capture.md
 * @param shape must be the SAME shape you pass to [Modifier.clip] here; the
 *        shader samples outside the silhouette otherwise and you get a fringe.
 */
@Composable
fun GlassPill(
    backdrop: Backdrop,
    shape: Shape,
    modifier: Modifier = Modifier,
    containerColor: Color = GlassFill,
    refractionHeight: Float = 20.dp.value,
    refractionAmount: Float = 18.dp.value,
    blurRadius: Float = 18.dp.value,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(shape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    // 1. lift colour BEFORE blurring: the contrast boost is
                    //    applied to distinct colours, so it reads as vibrancy
                    //    rather than as extra brightness.
                    vibrancy()

                    // 2. frost. Radius is in PX, hence .toPx() on a dp value.
                    blur(blurRadius.dp.toPx())

                    // 3. bend the rim. LAST, always. Cost is proportional to
                    //    the perimeter thanks to the shader's early-out, so a
                    //    big surface is not much worse than a small one.
                    lens(
                        refractionHeight = refractionHeight.dp.toPx(),
                        refractionAmount = refractionAmount.dp.toPx(),
                    )
                },
                // 0.5dp directional specular — not a border.
                highlight = { Highlight.Default },
                // Lighter than Material elevation: glass floats, it is not mounted.
                shadow = { Shadow(radius = 24.dp, alpha = 0.22f) },
                // 4. the tint. Never skip this: text needs a readable body.
                onDrawSurface = { drawRect(containerColor) },
            )
            // Hairline fallback rim. Visible on API < 33 where the highlight
            // shader is unavailable, and adds a crisp edge on all versions.
            .border(1.dp, GlassStroke, shape),
        content = content,
    )
}

/*
 * ── Variants ──────────────────────────────────────────────────────────────
 *
 * Light theme:
 *     containerColor = Color.Black.copy(alpha = 0.06f)
 *     highlight      = { Highlight.Default.copy(alpha = 0.8f) }
 *     shadow         = { Shadow(radius = 20.dp, alpha = 0.16f) }
 *
 * Cheapest (constantly animating chrome):
 *     use Modifier.drawPlainBackdrop(...) + Modifier.border(...)
 *     drop `highlight` and `shadow`, keep the border
 *
 * Small surface (chip, icon, 40dp puck) — scale everything down:
 *     refractionHeight = 8f.dp.toPx()
 *     refractionAmount = 10f.dp.toPx()
 *     blurRadius       = 10f.dp.toPx()
 *
 * Thick / pressed feel:
 *     innerShadow = { InnerShadow(radius = 6.dp, alpha = 0.4f) }
 */
