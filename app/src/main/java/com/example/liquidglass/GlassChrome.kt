/*
 * Liquid-glass bottom chrome: a folding tab bar with an integrated "now playing"
 * pill and a search circle that morphs into a search field. Ported in behaviour
 * from cosmictaserdev-creator/Convx (FoldingTabBar + FoldGeometry +
 * AppFloatingNavBar + NavBarSearchInputBar).
 *
 * Self-contained: only depends on the vendored Kyant0/backdrop engine in
 * com.example.liquidglass.backdrop.
 *
 * Fold = 0 expanded:
 *   [ now-playing pill .......................... ]
 *   [ Home   Explore(search)   Schedule   Profile ]
 * Fold = 1 collapsed (scrolled down):
 *   [ Home ] [ ........ now-playing .......... ]
 * Search open:
 *   [ Home ] [ <  cari anime ..............  x ]
 */
package com.example.liquidglass

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
private val RowHeight = 64.dp
private val ChromeGap = 10.dp
private val Accent = Color(0xFF8AB4FF)

data class GlassTab(
    val label: String,
    val icon: ImageVector,
    /** Tapping this tab opens the morphing search field instead of selecting it. */
    val isSearch: Boolean = false,
)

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
    searchPlaceholder: String = "Cari anime...",
    onSearchQuery: (String) -> Unit = {},
    onSubmitSearch: (String) -> Unit = {},
) {
    val animated by animateFloatAsState(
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
    // Search freezes the fold open.
    val p = (animated * (1f - s)).coerceIn(0f, 1f)

    val searchTabIndex = tabs.indexOfFirst { it.isSearch }
    val selected = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    BoxWithConstraints(modifier.imePadding()) {
        val fullWidth = maxWidth
        val circle = RowHeight
        val tabWidth = (fullWidth - 8.dp) / tabs.size.coerceAtLeast(1)

        val playerWidth = lerp(fullWidth, (fullWidth - circle - ChromeGap).coerceAtLeast(circle), p)
        val playerX = lerp(0.dp, circle + ChromeGap, p)
        val navWidth = lerp(fullWidth, circle, p.coerceAtLeast(s))
        val navY = lerp(RowHeight + ChromeGap, 0.dp, p)
        val totalHeight = lerp(RowHeight * 2 + ChromeGap, RowHeight, p)

        // Search field grows out of the search tab slot into the right-hand space.
        val searchSlotX = if (searchTabIndex >= 0) 4.dp + tabWidth * searchTabIndex else fullWidth - circle
        val searchWidth = lerp(circle, (fullWidth - circle - ChromeGap).coerceAtLeast(circle), s)
        val searchX = lerp(searchSlotX, circle + ChromeGap, s)

        Box(Modifier.fillMaxWidth().height(totalHeight)) {
            if (nowPlaying != null) {
                NowPlayingPill(
                    backdrop = backdrop,
                    nowPlaying = nowPlaying,
                    modifier = Modifier
                        .offset(x = playerX, y = 0.dp)
                        .width(playerWidth)
                        .height(RowHeight)
                        .alpha((1f - s * 1.8f).coerceIn(0f, 1f)),
                )
            }

            NavPill(
                backdrop = backdrop,
                tabs = tabs,
                selectedIndex = selected,
                onSelect = onSelect,
                onOpenSearch = { searchActive = true },
                fold = p,
                search = s,
                fullWidth = fullWidth,
                onExpandRequest = onExpandRequest,
                modifier = Modifier
                    .offset(x = 0.dp, y = navY)
                    .width(navWidth)
                    .height(RowHeight),
            )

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
    onOpenSearch: () -> Unit,
    fold: Float,
    search: Float,
    fullWidth: Dp,
    onExpandRequest: () -> Unit,
    modifier: Modifier,
) {
    val tabsAlpha = ((1f - fold * 1.6f) * (1f - search * 1.8f)).coerceIn(0f, 1f)
    val foldedAlpha = (((fold - 0.42f) * 1.7f) * (1f - search)).coerceIn(0f, 1f)
    val leftAlpha = maxOf(foldedAlpha, search)
    val noRipple = remember { MutableInteractionSource() }

    GlassPill(backdrop, Capsule, modifier) {
        // Expanded: every tab across the full width.
        Row(
            Modifier
                .width(fullWidth)
                .fillMaxHeight()
                .alpha(tabsAlpha)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                ChromeTab(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { if (tab.isSearch) onOpenSearch() else onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        // Collapsed / searching: only the selected tab, centred in the capsule.
        val leftTab = tabs.getOrNull(selectedIndex) ?: tabs.firstOrNull()
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .alpha(leftAlpha)
                .clickable(
                    interactionSource = noRipple,
                    indication = null,
                    enabled = search < 0.5f,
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
        Box(
            Modifier
                .size(width = 46.dp, height = 26.dp)
                .clip(Capsule)
                .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(20.dp))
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
    GlassPill(backdrop, Capsule, modifier, containerColor = Color(0x40000000)) {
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
