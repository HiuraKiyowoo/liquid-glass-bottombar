/*
 * Liquid-glass bottom chrome: a folding tab bar with an integrated "now playing"
 * pill and a standalone search circle that morphs into a search field. Ported in
 * behaviour from cosmictaserdev-creator/Convx (FloatingTabBar + FoldGeometry +
 * AppFloatingNavBar + NavBarSearchInputBar) and re-skinned to Convx's iOS-26
 * glass tokens (near-black page, white-lift glass, red system accent).
 *
 * Self-contained: only depends on the vendored Kyant0/backdrop engine in
 * com.example.liquidglass.backdrop.
 *
 * Fold = 0 expanded:
 *   [ now-playing pill ...................... ]
 *   [ Home  Schedule  Profile ]  ( search )
 * Fold = 1 collapsed (scrolled down):
 *   [ Home ] [ ....... now-playing ....... ]
 * Search open:
 *   [ Home ] [ <  cari anime ..........  x ]
 */
package com.example.liquidglass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.liquidglass.backdrop.Backdrop
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy

private val Capsule = RoundedCornerShape(percent = 50)
private val RowHeight = 56.dp
private val ChromeGap = 8.dp

/** iOS systemRed (dark) — the Convx accent. */
internal val GlassAccent = Color(0xFFFF453A)

/** White lift over near-black, not a dark smoke (Convx BaseSurfaceOpacityDark ~0.15). */
private val GlassFill = Color(0x29FFFFFF)
private val GlassStroke = Color(0x26FFFFFF)
private val Puck = Color(0x3A000000)

data class GlassTab(
    val label: String,
    val icon: ImageVector,
)

data class NowPlaying(
    val title: String,
    val subtitle: String,
    /** 0f..1f playback progress drawn along the bottom of the pill. */
    val progress: Float,
    val thumbnail: List<Color>,
)

/** A frosted pill that samples [backdrop] with Convx's white-lift + hairline rim. */
@Composable
private fun GlassPill(
    backdrop: Backdrop,
    shape: Shape,
    modifier: Modifier,
    containerColor: Color = GlassFill,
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
                    blur(18f.dp.toPx())
                    lens(20f.dp.toPx(), 18f.dp.toPx())
                },
                onDrawSurface = { drawRect(containerColor) },
            )
            .border(1.dp, GlassStroke, shape),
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
    searchPlaceholder: String = "Cari anime...",
    onSearchQuery: (String) -> Unit = {},
    onSubmitSearch: (String) -> Unit = {},
) {
    val fold by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "chromeFold",
    )

    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val search by animateFloatAsState(
        targetValue = if (searchActive) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "chromeSearch",
    )

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Opening search always brings the chrome back to its expanded row.
    LaunchedEffect(searchActive) {
        if (searchActive) {
            onExpandRequest()
            focusRequester.requestFocus()
        }
    }
    BackHandler(enabled = searchActive) {
        focusManager.clearFocus()
        keyboard?.hide()
        searchActive = false
    }

    val s = search.coerceIn(0f, 1f)
    val p = fold.coerceIn(0f, 1f)
    // Search collapses the row exactly like the fold does.
    val q = maxOf(p, s)
    val selected = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    BoxWithConstraints(modifier.imePadding()) {
        val fullWidth = maxWidth
        val circle = RowHeight
        val navExpandedWidth = (fullWidth - circle - ChromeGap).coerceAtLeast(circle)

        val playerWidth = lerp(fullWidth, navExpandedWidth, q)
        val playerX = lerp(0.dp, circle + ChromeGap, q)
        val navWidth = lerp(navExpandedWidth, circle, q)
        val navY = lerp(RowHeight + ChromeGap, 0.dp, q)
        val totalHeight = lerp(RowHeight * 2 + ChromeGap, RowHeight, q)

        val circleX = fullWidth - circle
        val searchWidth = lerp(circle, navExpandedWidth, s)
        val searchX = lerp(circleX, circle + ChromeGap, s)

        Box(Modifier.fillMaxWidth().height(totalHeight)) {
            if (nowPlaying != null) {
                NowPlayingPill(
                    backdrop = backdrop,
                    nowPlaying = nowPlaying,
                    modifier = Modifier
                        .offset(x = playerX, y = 0.dp)
                        .width(playerWidth)
                        .height(RowHeight)
                        .alpha((1f - s).coerceIn(0f, 1f)),
                )
            }

            NavPill(
                backdrop = backdrop,
                tabs = tabs,
                selectedIndex = selected,
                onSelect = onSelect,
                fold = q,
                expandedWidth = navExpandedWidth,
                onExpandRequest = onExpandRequest,
                modifier = Modifier
                    .offset(x = 0.dp, y = navY)
                    .width(navWidth)
                    .height(RowHeight),
            )

            // Standalone search circle (Convx keeps search out of the tab group).
            SearchCircle(
                backdrop = backdrop,
                onClick = { searchActive = true },
                modifier = Modifier
                    .offset(x = circleX, y = navY)
                    .size(circle)
                    .alpha(((1f - s) * (1f - p)).coerceIn(0f, 1f)),
            )

            // Search field grows out of the search circle into the row.
            if (s > 0.01f) {
                SearchField(
                    backdrop = backdrop,
                    query = query,
                    onQueryChange = {
                        query = it
                        onSearchQuery(it)
                    },
                    placeholder = searchPlaceholder,
                    focusRequester = focusRequester,
                    onSubmit = { onSubmitSearch(query) },
                    onClose = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        searchActive = false
                    },
                    modifier = Modifier
                        .offset(x = searchX, y = 0.dp)
                        .width(searchWidth)
                        .height(RowHeight)
                        .alpha(s),
                )
            }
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
    expandedWidth: Dp,
    onExpandRequest: () -> Unit,
    modifier: Modifier,
) {
    val tabsAlpha = (1f - fold * 1.6f).coerceIn(0f, 1f)
    val leftAlpha = ((fold - 0.42f) * 1.7f).coerceIn(0f, 1f)
    val noRipple = remember { MutableInteractionSource() }

    GlassPill(backdrop, Capsule, modifier) {
        // Expanded: every tab across the full width.
        Row(
            Modifier
                .width(expandedWidth)
                .fillMaxHeight()
                .alpha(tabsAlpha)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            tabs.forEachIndexed { index, tab ->
                ChromeTab(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                )
            }
        }

        // Collapsed / searching: only the selected tab, centred in the capsule.
        val leftTab = tabs.getOrNull(selectedIndex) ?: tabs.firstOrNull()
        Box(
            Modifier
                .fillMaxSize()
                .alpha(leftAlpha)
                .clickable(
                    interactionSource = noRipple,
                    indication = null,
                    enabled = fold > 0.5f,
                    onClick = onExpandRequest,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (leftTab != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(leftTab.icon, leftTab.label, tint = Color.White, modifier = Modifier.size(24.dp))
                    Text(leftTab.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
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
) {
    val tint = if (selected) Color.White else Color.White.copy(alpha = 0.62f)
    Column(
        modifier = Modifier
            .clip(Capsule)
            .background(if (selected) Puck else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(22.dp))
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
private fun SearchCircle(
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    GlassPill(backdrop, Capsule, modifier) {
        Box(
            Modifier.fillMaxSize().clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Search, "Cari", tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun SearchField(
    backdrop: Backdrop,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    GlassPill(backdrop, Capsule, modifier) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(Capsule)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.ArrowBack, "Tutup pencarian", tint = Color.White)
            }
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(placeholder, color = Color.White.copy(alpha = 0.55f), fontSize = 16.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(Capsule)
                        .clickable { onQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, "Bersihkan", tint = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun NowPlayingPill(
    backdrop: Backdrop,
    nowPlaying: NowPlaying,
    modifier: Modifier,
) {
    GlassPill(backdrop, Capsule, modifier) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(36.dp).clip(Capsule).clickable { },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Putar",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(36.dp).clip(Capsule).clickable { },
                contentAlignment = Alignment.Center,
            ) {
                SkipNextIcon(Color.White)
            }
        }

        if (nowPlaying.progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(nowPlaying.progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(GlassAccent),
                )
            }
        }
    }
}

/** Two triangles + a bar, drawn locally (material-icons-core has no SkipNext). */
@Composable
private fun SkipNextIcon(tint: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.42f, h * 0.5f)
            lineTo(0f, h)
            close()
            moveTo(w * 0.42f, 0f)
            lineTo(w * 0.84f, h * 0.5f)
            lineTo(w * 0.42f, h)
            close()
        }
        drawPath(path, color = tint)
        drawRect(color = tint, topLeft = Offset(w * 0.88f, 0f), size = Size(w * 0.12f, h))
    }
}
