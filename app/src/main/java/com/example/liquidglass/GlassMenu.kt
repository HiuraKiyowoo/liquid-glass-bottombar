/*
 * Anchored context menu for a held glass tab.
 *
 * Behaviour ported from Convx's IosContextMenuOverlay: the menu grows out of
 * the tab that was held and hosts a list of shortcut actions (the destinations
 * that tab leads to but the bar has no room for).
 *
 * Note on glass: a Compose Popup lives in its own window, so it cannot sample
 * the app's LayerBackdrop (capture cannot cross windows). The menu therefore
 * uses a near-opaque surface + hairline rim instead of refraction. If you need
 * true glass here, render the menu inside the main composition instead of a
 * Popup — at the cost of hit-testing outside the parent's bounds.
 *
 * Dismissal: the Popup is focusable, so a tap anywhere outside it is delivered
 * as onDismissRequest. That is why there is no full-screen scrim Box: a scrim
 * would have to be screen-sized, and a screen-sized Popup body cannot also be
 * offset to the anchor.
 */
package com.example.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/** One shortcut inside a long-press menu. */
data class GlassMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/** Same shape as Convx's IosMenuSection: a group with an optional header. */
data class GlassMenuSection(
    val items: List<GlassMenuItem>,
    val header: String? = null,
)

private val MenuSurface = Color(0xFF14161C).copy(alpha = 0.97f)
private val MenuRim = Color.White.copy(alpha = 0.18f)
private const val MenuWidthDp = 228
private const val MenuGapDp = 10
private const val MenuRowDp = 44

/**
 * @param anchor window bounds of the tab that was held; null closes the menu
 * @param sections menu content; when empty nothing is shown
 */
@Composable
fun GlassContextMenu(
    anchor: Rect?,
    sections: List<GlassMenuSection>,
    onDismissRequest: () -> Unit,
) {
    if (anchor == null || sections.isEmpty()) return

    val density = LocalDensity.current
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    val menuWidthPx = with(density) { MenuWidthDp.dp.toPx() }
    val gapPx = with(density) { MenuGapDp.dp.toPx() }
    val marginPx = with(density) { 12.dp.toPx() }
    val rowPx = with(density) { MenuRowDp.dp.toPx() }
    val headerPx = with(density) { 30.dp.toPx() }

    // Fold with a Float accumulator: sumOf() is ambiguous here because the
    // section term is Float while `rowPx * 0.5` would widen to Double.
    val estimatedHeight = sections.fold(0f) { acc, section ->
        acc + section.items.size * rowPx + (if (section.header != null) headerPx else 0f)
    } + rowPx * 0.5f

    // Anchor above the tab when there is room, otherwise below it.
    val above = anchor.top - estimatedHeight - gapPx >= marginPx
    val rawX = anchor.center.x - menuWidthPx / 2f
    val x = rawX.coerceIn(marginPx, (screenWidthPx - menuWidthPx - marginPx).coerceAtLeast(marginPx))
    val y = if (above) anchor.top - estimatedHeight - gapPx else anchor.bottom + gapPx

    // Grow-in on its own Animatable: animateFloatAsState would start already at
    // its target on first composition and skip the morph entirely.
    val progress = remember(anchor) { Animatable(0f) }
    LaunchedEffect(anchor) {
        progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 650f))
    }

    Popup(
        offset = IntOffset(x.roundToInt(), y.roundToInt()),
        properties = PopupProperties(focusable = true),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            Modifier
                .width(MenuWidthDp.dp)
                .graphicsLayer {
                    // graphicsLayer, not Modifier.scale: we need a custom pivot so
                    // the menu grows out of the anchored edge of the tab.
                    val s = 0.90f + 0.10f * progress.value
                    scaleX = s
                    scaleY = s
                    alpha = progress.value
                    transformOrigin = if (above) TransformOrigin(0.5f, 1f) else TransformOrigin(0.5f, 0f)
                }
                .clip(RoundedCornerShape(20.dp))
                .background(MenuSurface)
                .border(1.dp, MenuRim, RoundedCornerShape(20.dp))
                .padding(vertical = 6.dp),
        ) {
            sections.forEachIndexed { sectionIndex, section ->
                if (sectionIndex > 0) {
                    MenuDivider()
                }
                section.header?.let { header ->
                    Text(
                        text = header.uppercase(),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 10.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                section.items.forEach { item ->
                    MenuRow(item = item, onDismissRequest = onDismissRequest)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(item: GlassMenuItem, onDismissRequest: () -> Unit) {
    val tint = if (item.destructive) Color(0xFFFF6B6B) else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .height(MenuRowDp.dp)
            .clickable {
                onDismissRequest()
                item.onClick()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (item.icon != null) {
            Icon(item.icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text = item.label, color = tint, fontSize = 14.sp)
    }
}

@Composable
private fun MenuDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.08f)),
    )
}
