/*
 * Liquid-glass bottom chrome: a folding tab bar with an integrated "now playing"
 * pill and a standalone search circle that morphs into a search field.
 *
 * Behaviour ported from cosmictaserdev-creator/Convx (FloatingTabBar +
 * AppFloatingNavBar + NavBarSearchInputBar) and re-skinned to its iOS-26 glass
 * tokens. The press/drag physics live in GlassMotion.kt and follow Convx's
 * `LiquidBottomTabs`: a floating selection puck whose own lens grows under the
 * finger (chromatic aberration included), a whole-pill swell, and horizontal
 * drag to throw the puck between tabs.
 *
 * Self-contained: only depends on the vendored Kyant0/backdrop engine in
 * com.example.liquidglass.backdrop.
 *
 * Fold = 0 expanded:
 *   [ now-playing pill ...................... ]
 *   [ Beranda   Jadwal   Profil ]  ( search )
 * Fold = 1 collapsed (scrolled down):
 *   [ Beranda ] [ ...... now-playing ...... ]
 * Search open:
 *   [ Beranda ] [ <  cari anime ........  x ]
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.example.liquidglass.backdrop.backdrops.layerBackdrop
import com.example.liquidglass.backdrop.backdrops.rememberCombinedBackdrop
import com.example.liquidglass.backdrop.backdrops.rememberLayerBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.colorControls
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy
import com.example.liquidglass.backdrop.highlight.HighlightStyle
import com.example.liquidglass.backdrop.highlight.Highlight
import com.example.liquidglass.backdrop.shadow.InnerShadow
import com.example.liquidglass.backdrop.shadow.Shadow

private val Capsule = RoundedCornerShape(percent = 50)
private val RowHeight = 56.dp
private val ChromeGap = 8.dp

/** iOS systemRed (dark) — the Convx accent. */
internal val GlassAccent = Color(0xFFFF453A)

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

/** A frosted pill: saturation lift → small blur → full-surface lens, plus a directional rim. */
@Composable
private fun GlassPill(
    backdrop: Backdrop,
    shape: Shape,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            // Dark hairline first: it sits half outside the surface, under the
            // bright rim the glass engine paints inside.
            .outerRim(
                shape = shape,
                width = GlassSpec.OuterRimWidth,
                color = Color.Black.copy(alpha = GlassSpec.OuterRimAlpha),
            )
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    // Order is load-bearing: colour first, then blur, lens last.
                    colorControls(saturation = GlassSpec.Saturation)
                    blur(GlassSpec.BarBlur.toPx())
                    lens(GlassSpec.BarLensHeight.toPx(), GlassSpec.BarLensAmount.toPx())
                },
                highlight = {
                    Highlight(
                        width = GlassSpec.BarRimWidth,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = GlassSpec.BarRimAlpha),
                            angle = GlassSpec.BarRimAngle,
                        ),
                    )
                },
                shadow = { Shadow.Default },
                onDrawSurface = {
                    drawRect(Color.White.copy(alpha = GlassSpec.BarBaseLift))
                },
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
    tabMenu: ((Int, GlassTab) -> List<GlassMenuSection>)? = null,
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

    val scope = rememberCoroutineScope()
    val press = remember(scope) {
        GlassPress(
            scope = scope,
            initialValue = selected.toFloat(),
            range = 0f..(tabs.size - 1).coerceAtLeast(0).toFloat(),
        )
    }
    press.onSettled = { index -> onSelect(index.toInt().coerceIn(0, tabs.size - 1)) }
    press.onTap = { index -> onSelect(index.coerceIn(0, tabs.size - 1)) }
    // External selection (tap, or a change from elsewhere) drives the puck.
    LaunchedEffect(selected) {
        press.animateToValue(selected.toFloat())
    }

    // Long-press: one nullable state holds both the tab and its window bounds,
    // so "menu open" needs no second source of truth.
    var heldTab by remember { mutableStateOf<Pair<Int, Rect>?>(null) }
    val heldSections = heldTab
        ?.let { (index, _) -> tabMenu?.invoke(index, tabs.getOrNull(index) ?: return@let null) }
        .orEmpty()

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

        // Tab slot width feeds the drag's pixels-per-tab mapping.
        val density = LocalDensity.current
        val tabCount = tabs.size.coerceAtLeast(1)
        val slotPx = with(density) { ((navExpandedWidth - 8.dp) / tabCount).toPx() }
        LaunchedEffect(slotPx) { press.pxPerTab = slotPx }
        LaunchedEffect(p, s) { press.enabled = p < 0.5f && s < 0.5f }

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
                press = press,
                onExpandRequest = onExpandRequest,
                onTabLongPress = if (tabMenu == null) {
                    null
                } else {
                    { index, bounds -> heldTab = index to bounds }
                },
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

    GlassContextMenu(
        anchor = heldTab?.second,
        sections = heldSections,
        onDismissRequest = { heldTab = null },
    )
}

@Composable
private fun NavPill(
    backdrop: Backdrop,
    tabs: List<GlassTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    fold: Float,
    expandedWidth: Dp,
    press: GlassPress,
    onExpandRequest: () -> Unit,
    onTabLongPress: ((Int, Rect) -> Unit)?,
    modifier: Modifier,
) {
    val tabsAlpha = (1f - fold * 1.6f).coerceIn(0f, 1f)
    val leftAlpha = ((fold - 0.42f) * 1.7f).coerceIn(0f, 1f)
    val noRipple = remember { MutableInteractionSource() }
    val tabCount = tabs.size.coerceAtLeast(1)
    val slot = (expandedWidth - 8.dp) / tabCount

    // Window bounds per tab, written from layout and read by the long-press
    // callback so the menu can grow out of the tab that was actually held.
    val tabBounds = remember(tabCount) { Array(tabCount) { Rect.Zero } }
    val haptics = LocalHapticFeedback.current
    SideEffect {
        press.onLongPressHaptic = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        press.onLongPress = onTabLongPress?.let { callback ->
            { index -> callback(index, tabBounds.getOrElse(index) { Rect.Zero }) }
        }
    }

    // Records the bar's own tab row (glyphs over a glass sample). The puck
    // refracts page + row together; sampling only the page is exactly what
    // makes a selection pill look like a blurred blob instead of glass.
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val pressed by remember(press) {
        derivedStateOf { press.pressProgress > 0f || press.longPressProgress > 0f }
    }

    // The puck is a SIBLING of the glass, not a child: the glass engine masks
    // itself to the capsule, and a masked puck cannot swell past the bar edge.
    // That spill is the "bar grows while you hold it" read in the reference.
    Box(
        modifier.graphicsLayer {
            // Whole-bar swell: +16dp of width at full press.
            val p = press.pressProgress
            val w = size.width.coerceAtLeast(1f)
            val grow = 1f + (16.dp.toPx() / w) * p
            scaleX = grow
            scaleY = 1f + (grow - 1f) * 0.5f
        },
    ) {
        GlassPill(backdrop, Capsule, Modifier.fillMaxSize()) {
            // Additive finger sheen over the whole surface (glass lighting up
            // where it is touched), drawn above the material, below the glyphs.
            Box(Modifier.fillMaxSize().then(press.sheen))

            Row(
                Modifier
                    .width(expandedWidth)
                    .fillMaxHeight()
                    .alpha(tabsAlpha)
                    .padding(horizontal = 4.dp)
                    .then(press.modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    ChromeTab(
                        tab = tab,
                        selected = index == selectedIndex,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                // Selected glyph grows with the press, in sync
                                // with the puck, so it reads as one object.
                                val s = if (index == selectedIndex) {
                                    1f + 0.12f * press.pressProgress
                                } else {
                                    1f
                                }
                                scaleX = s
                                scaleY = s
                            }
                            .onGloballyPositioned { tabBounds[index] = it.boundsInWindow() },
                    )
                }
            }

            // Hidden copy of the same row, drawn over its own glass sample and
            // tinted with the accent. alpha(0f) hides it; layerBackdrop still
            // records every pixel into [tabsBackdrop] for the puck to refract.
            // Only composed while pressed — an idle lens pass is wasted work.
            if (pressed) {
                Row(
                    Modifier
                        .width(expandedWidth)
                        .fillMaxHeight()
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .padding(horizontal = 4.dp)
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule },
                            effects = {
                                vibrancy()
                                blur(GlassSpec.CopyBlur.toPx())
                                lens(GlassSpec.CopyLensHeight.toPx(), GlassSpec.CopyLensAmount.toPx())
                            },
                            highlight = null,
                            shadow = null,
                        )
                        // After drawBackdrop: tints the glyphs, not the sample.
                        .graphicsLayer { colorFilter = ColorFilter.tint(GlassAccent) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        ChromeTab(
                            tab = tab,
                            selected = index == selectedIndex,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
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

        // Puck over the labels: its fill is ~10% white so the selected glyph
        // stays readable through it, as in Convx.
        Box(
            Modifier
                .fillMaxSize()
                .alpha(tabsAlpha)
                .padding(horizontal = 4.dp, vertical = 5.dp),
        ) {
            SelectionPuck(
                backdrop = backdrop,
                combinedBackdrop = combinedBackdrop,
                pressProgress = press.pressProgress,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(slot)
                    .graphicsLayer {
                        translationX = (slot * press.value).toPx()
                        // Press swell plus velocity stretch: dragging fast
                        // squashes the puck along its travel, like liquid.
                        val v = press.velocity / 10f
                        scaleX = press.scaleX / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
                        scaleY = press.scaleY * (1f - (v * 0.25f).coerceIn(-0.2f, 0.2f))
                    },
            )

            // Long-press lens: a second puck on whichever tab is held, driven by
            // its own 0→1 progress so it can appear on a tab that is NOT selected.
            val heldIndex = press.heldIndex
            if (heldIndex != null && press.longPressProgress > 0.01f) {
                SelectionPuck(
                    backdrop = backdrop,
                    combinedBackdrop = combinedBackdrop,
                    pressProgress = press.longPressProgress,
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(slot)
                        .graphicsLayer { translationX = (slot * heldIndex).toPx() },
                )
            }
        }
    }
}

/**
 * The selection puck: its own glass layer so it can grow a *lens* under the
 * finger, exactly like Convx's LiquidBottomTabs indicator — refraction plus
 * chromatic aberration, both scaled by press progress, plus a soft shadow and
 * an inner shadow that only exist while pressed.
 */
@Composable
private fun SelectionPuck(
    backdrop: Backdrop,
    combinedBackdrop: Backdrop,
    pressProgress: Float,
    modifier: Modifier,
) {
    // At rest: a flat wash. Pressed: the lens appears, sampling BOTH the page
    // and the bar's own tinted tab row (combinedBackdrop), so the glyphs under
    // the puck bend — that is the part that reads as glass.
    if (pressProgress <= 0.01f) {
        Box(
            modifier.drawWithCache {
                val outline = Capsule.createOutline(size, layoutDirection, this)
                onDrawBehind {
                    drawOutline(outline, Color.White.copy(alpha = GlassSpec.PuckRestWash))
                }
            },
        )
        return
    }

    val progress = pressProgress.coerceIn(0f, 1f)
    Box(
        modifier.drawBackdrop(
            backdrop = combinedBackdrop,
            shape = { Capsule },
            effects = {
                lens(
                    refractionHeight = GlassSpec.PuckLensHeight.toPx() * progress,
                    refractionAmount = GlassSpec.PuckLensAmount.toPx() * progress,
                    // depthEffect bends along the surface normal as well as the
                    // SDF gradient — without it the warp is a flat smear.
                    depthEffect = true,
                    chromaticAberration = true,
                    chromaticAberrationAmount = GlassSpec.PuckAberration,
                )
            },
            highlight = {
                Highlight(width = GlassSpec.PuckRimWidth, alpha = progress)
            },
            shadow = null,
            innerShadow = {
                InnerShadow(
                    radius = GlassSpec.PuckInnerShadowRadius * progress,
                    color = Color.Black.copy(alpha = GlassSpec.PuckInnerShadowAlpha),
                    alpha = progress,
                )
            },
            onDrawSurface = {
                // The rest wash fades out while the lens takes over; a hint of
                // shade keeps the glyph beneath readable through the glass.
                drawRect(Color.White.copy(alpha = GlassSpec.PuckRestWash * (1f - progress)))
                drawRect(Color.Black.copy(alpha = GlassSpec.PuckPressedShade * progress))
            },
        ),
    )
}

@Composable
private fun ChromeTab(
    tab: GlassTab,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) Color.White else Color.White.copy(alpha = 0.62f)
    Column(
        modifier = modifier.padding(vertical = 6.dp),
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
