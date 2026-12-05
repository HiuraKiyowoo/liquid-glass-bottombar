/*
 * Liquid-glass bottom chrome: a folding tab bar with an integrated "now playing"
 * pill, ported in behaviour from cosmictaserdev-creator/Convx
 * (FoldingTabBar + FoldGeometry + AppFloatingNavBar).
 *
 * Self-contained: only depends on the vendored Kyant0/backdrop engine in
 * com.example.liquidglass.backdrop.
 *
 * Fold = 0 expanded:
 *   [ now-playing pill ......................... ]
 *   [ Home   Explore   Schedule   Profile        ]
 * Fold = 1 collapsed (scrolled down):
 *   [ Home ] [ ........ now-playing .......... ]
 * Tapping the collapsed tab circle scrolls content back to the top, which
 * expands the bar again.
 */
package com.example.liquidglass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy

private val Capsule = RoundedCornerShape(percent = 50)
private val RowHeight = 64.dp
private val ChromeGap = 10.dp
private val Accent = Color(0xFF8AB4FF)

data class GlassTab(val label: String, val icon: ImageVector)

data class NowPlaying(
    val title: String,
    val subtitle: String,
    /** 0f..1f playback progress drawn along the bottom of the pill. */
    val progress: Float,
    val thumbnail: List<Color>,
)

/** A frosted pill that samples [backdrop]. */
@Composable
private fun GlassPill(
    backdrop: Backdrop,
    shape: Shape,
    modifier: Modifier,
    containerColor: Color = Color(0x2E000000),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(shape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(20f.dp.toPx())
                    lens(22f.dp.toPx(), 22f.dp.toPx())
                },
                onDrawSurface = { drawRect(containerColor) },
            ),
        content = content,
    )
}

@Composable
fun LiquidGlassChrome(
    backdrop: Backdrop,
    tabs: List<GlassTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    collapsed: Boolean,
    onExpandRequest: () -> Unit,
    modifier: Modifier = Modifier,
    nowPlaying: NowPlaying? = null,
    /**
     * Optional explicit fold driver. When null the chrome folds when [collapsed]
     * flips; otherwise supply a 0..1 value (already animated by the caller).
     */
    foldOverride: (() -> Float)? = null,
) {
    val target = if (collapsed) 1f else 0f
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "chromeFold",
    )
    val fold = foldOverride?.invoke() ?: animated
    val p = fold.coerceIn(0f, 1f)

    BoxWithConstraints(modifier) {
        val fullWidth = maxWidth
        val circle = RowHeight
        val playerWidth = lerp(fullWidth, (fullWidth - circle - ChromeGap).coerceAtLeast(circle), p)
        val playerX = lerp(0.dp, circle + ChromeGap, p)
        val navWidth = lerp(fullWidth, circle, p)
        val navY = lerp(RowHeight + ChromeGap, 0.dp, p)
        val totalHeight = lerp(RowHeight * 2 + ChromeGap, RowHeight, p)

        Box(Modifier.fillMaxWidth().height(totalHeight)) {
            if (nowPlaying != null) {
                NowPlayingPill(
                    backdrop = backdrop,
                    nowPlaying = nowPlaying,
                    compact = p,
                    modifier = Modifier
                        .offset(x = playerX, y = 0.dp)
                        .width(playerWidth)
                        .height(RowHeight),
                )
            }

            NavPill(
                backdrop = backdrop,
                tabs = tabs,
                selectedIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
                onSelect = onSelect,
                fold = p,
                fullWidth = fullWidth,
                onExpandRequest = onExpandRequest,
                modifier = Modifier
                    .offset(x = 0.dp, y = navY)
                    .width(navWidth)
                    .height(RowHeight),
            )
        }
    }
}

@Composable
private fun NavPill(
    backdrop: Backdrop,
    tabs: List<GlassTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    fold: Float,
    fullWidth: androidx.compose.ui.unit.Dp,
    onExpandRequest: () -> Unit,
    modifier: Modifier,
) {
    val expandedAlpha = (1f - fold * 1.6f).coerceIn(0f, 1f)
    val foldedAlpha = ((fold - 0.42f) * 1.7f).coerceIn(0f, 1f)
    val noRipple = remember { MutableInteractionSource() }

    GlassPill(backdrop, Capsule, modifier) {
        // Expanded: every tab across the full width.
        Row(
            Modifier
                .width(fullWidth)
                .fillMaxHeight()
                .alpha(expandedAlpha)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                ChromeTab(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        // Collapsed: only the selected tab, centred in the shrinking capsule.
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .alpha(foldedAlpha)
                .clickable(
                    interactionSource = noRipple,
                    indication = null,
                    onClick = onExpandRequest,
                ),
            contentAlignment = Alignment.Center,
        ) {
            tabs.getOrNull(selectedIndex)?.let { tab ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(tab.icon, tab.label, tint = Color.White, modifier = Modifier.size(24.dp))
                    Text(tab.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ChromeTab(
    tab: GlassTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val tint = if (selected) Accent else Color.White.copy(alpha = 0.72f)
    Column(
        modifier = modifier
            .clip(Capsule)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (selected) {
            Box(
                Modifier
                    .size(width = 46.dp, height = 26.dp)
                    .clip(Capsule)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(20.dp))
            }
        } else {
            Box(Modifier.size(width = 46.dp, height = 26.dp), contentAlignment = Alignment.Center) {
                Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = tab.label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NowPlayingPill(
    backdrop: Backdrop,
    nowPlaying: NowPlaying,
    compact: Float,
    modifier: Modifier,
) {
    GlassPill(backdrop, Capsule, modifier) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(nowPlaying.thumbnail)),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    nowPlaying.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    nowPlaying.subtitle,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .size(38.dp)
                    .clip(Capsule)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Progress line pinned to the bottom inside the capsule.
        if (nowPlaying.progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.18f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(nowPlaying.progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(Accent),
                )
            }
        }
    }
}
