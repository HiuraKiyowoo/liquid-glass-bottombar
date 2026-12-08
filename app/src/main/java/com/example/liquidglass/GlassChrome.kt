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
            )
            // Dark rim AFTER the glass: it must draw over the surface edge, but
            // under the content. Half the stroke stays outside the bounds.
            .outerDarkRim(
                shape = shape,
                width = GlassSpec.OuterRimWidth,
                alpha = GlassSpec.OuterRimAlpha,
                angle = GlassSpec.OuterRimAngle,
            ),
    ) {
        // Children are clipped to the silhouette. The rim and shadow are drawn
        // by drawBackdrop OUTSIDE this box, so they stay unclipped — which is
        // the point: a soft shadow that stops at the edge is not a shadow.
        Box(Modifier.fillMaxSize().clip(shape), content = content)
    }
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

    // Two recording layers, both fed by the bar itself:
    //  - surfaceBackdrop: the bar's own glass, faded into the puck on press;
    //  - tabsBackdrop: the accent-tinted glyphs, refracted inside the puck.
    // The puck is nothing but these two + the page. That is the whole trick.
    val tabsBackdrop = rememberLayerBackdrop()
    val surfaceBackdrop = rememberLayerBackdrop()
    val puckBackdrop = remember(backdrop, surfaceBackdrop, press) {
        SurfaceFadeBackdrop(backdrop, surfaceBackdrop) { press.pressProgress }
    }

    // The puck is a SIBLING of the glass, not a child: the glass engine masks
    // itself to the capsule, and a masked puck could not swell past the bar
    // edge. The bar itself does NOT scale — growing the whole bar would zoom
    // its own backdrop sample; only the selection slot grows.
    Box(modifier) {
        // 0 — the nav surface. It is recorded BEFORE any glyph is drawn, so the
        //     puck's "surface fade" layer holds glass only. The reference does
        //     the same: its surface layer is the shell, the tabs are a separate
        //     layer. Recording the glyphs here would double them inside the puck.
        Box(
            Modifier
                .fillMaxSize()
                // The shell deforms with the finger; the glyph row below does
                // not. Apply this BEFORE the recording so both the on-screen
                // glass and the puck's surface sample share the same transform.
                .graphicsLayer(
                    elasticStretchLayer(
                        progress = { press.pressProgress },
                        offset = { press.finger },
                        magnitude = 2f,
                    )
                )
                .layerBackdrop(surfaceBackdrop),
        ) {
            GlassPill(backdrop, Capsule, Modifier.fillMaxSize()) {
                // Additive finger sheen: part of the material, not the glyphs.
                Box(Modifier.fillMaxSize().then(press.sheen))
            }
        }

        // 1 — visible tabs. Clipped to the pill so the press zoom stays inside.
        Box(Modifier.fillMaxSize().clip(Capsule)) {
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
                                // Every cell grows with the press, not just the
                                // selected one — the whole row leans in toward
                                // the finger. Glyphs are not backdrop, so a layer
                                // scale is safe here.
                                val scale = 1f + 0.2f * press.pressProgress
                                scaleX = scale
                                scaleY = scale
                            }
                            .onGloballyPositioned { tabBounds[index] = it.boundsInWindow() },
                    )
                }
            }
        }

        // 2 — collapsed / searching: only the selected tab, centred.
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

        // 3 — hidden accent copy of the row. Glyphs only, no surface, so the
        //     tint maps 1:1 onto the icons. alpha(0f) hides it but layerBackdrop
        //     still records it: this is what the puck's second layer refracts.
        //     Composed unconditionally — alpha 0 does not stop recording.
        Row(
            Modifier
                .width(expandedWidth)
                .fillMaxHeight()
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(tabsBackdrop)
                .padding(horizontal = 4.dp)
                .graphicsLayer { colorFilter = ColorFilter.tint(GlassAccent) },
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
                            // Match the visible row's zoom exactly, so the
                            // refracted glyph sits under the one you can see.
                            val scale = 1f + 0.2f * press.pressProgress
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
        }

        // 4 — the puck, over the labels. Two layers, see SelectionPuck.
        Box(
            Modifier
                .fillMaxSize()
                .alpha(tabsAlpha)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            SelectionPuck(
                backdrop = puckBackdrop,
                tabsBackdrop = tabsBackdrop,
                pressProgress = press.pressProgress,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(slot)
                    // Grow in LAYOUT, not with graphicsLayer: a layer scale
                    // would zoom the backdrop sample. Velocity stretch uses the
                    // same numbers as the reference.
                    .pressGrow(
                        widthScale = press.scaleX /
                            (1f - (press.velocity / 10f * 0.75f).coerceIn(-0.2f, 0.2f)),
                        heightScale = press.scaleY *
                            (1f - (press.velocity / 10f * 0.25f).coerceIn(-0.2f, 0.2f)),
                    )
                    .graphicsLayer { translationX = (slot * press.value).toPx() },
            )

            // Long-press lens: a second puck on whichever tab is held, driven by
            // its own 0→1 progress so it can appear on a tab that is NOT selected.
            val heldIndex = press.heldIndex
            if (heldIndex != null && press.longPressProgress > 0.01f) {
                SelectionPuck(
                    backdrop = puckBackdrop,
                    tabsBackdrop = tabsBackdrop,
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
 * The selection puck, built from two stacked layers:
 *
 *  A. the glass body — the page, with the bar's own surface faded in by press,
 *     frosted at rest (8dp blur) and optically sharp + lensed while pressed;
 *  B. the bar's accent-tinted glyphs, recorded separately, put through the same
 *     lens — this is what makes the icon bend inside the pill.
 *
 * Layer B is the one people forget. Refracting only the page makes the puck look
 * like a blurry disc; refracting the UI that sits under it is what reads as glass.
 */
@Composable
private fun SelectionPuck(
    backdrop: Backdrop,
    tabsBackdrop: Backdrop,
    pressProgress: Float,
    modifier: Modifier,
) {
    val progress = pressProgress.coerceIn(0f, 1f)

    Box(modifier) {
        // Layer A — the glass body: the page (with the bar's surface faded in
        // as you press), frosted at rest, optically sharp and lensed on press.
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule },
                    effects = {
                        vibrancy()
                        // Blur fades to zero while the lens grows: frosted at
                        // rest, sharp refraction under the finger.
                        blur(GlassSpec.PuckRestBlur.toPx() * (1f - progress))
                        lens(
                            refractionHeight = GlassSpec.PuckLensHeight.toPx() * progress,
                            refractionAmount = GlassSpec.PuckLensAmount.toPx() * progress,
                            chromaticAberration = true,
                            chromaticAberrationAmount = GlassSpec.PuckAberration,
                        )
                    },
                    highlight = { Highlight.Default.copy(alpha = progress) },
                    shadow = { Shadow(alpha = progress) },
                    innerShadow = {
                        InnerShadow(radius = GlassSpec.PuckInnerShadowRadius * progress, alpha = progress)
                    },
                    onDrawSurface = {
                        // The rest wash clears as the lens takes over; a hint of
                        // shade keeps the glyph beneath readable through glass.
                        drawRect(Color.White.copy(alpha = GlassSpec.PuckRestWash * (1f - progress)))
                        drawRect(Color.Black.copy(alpha = GlassSpec.PuckPressedShade * progress))
                    },
                ),
        )

        // Layer B — the bar's own glyphs, accent-tinted and recorded, refracted
        // by the same lens. This is the layer that makes the icon bend inside
        // the pill; without it the puck is just a blurry disc.
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = tabsBackdrop,
                    shape = { Capsule },
                    effects = {
                        lens(
                            refractionHeight = GlassSpec.PuckLensHeight.toPx() * progress,
                            refractionAmount = GlassSpec.PuckLensAmount.toPx() * progress,
                            chromaticAberration = true,
                            chromaticAberrationAmount = GlassSpec.PuckAberration,
                        )
                    },
                    highlight = null,
                    shadow = null,
                ),
        )
    }
}

@Composable
private fun ChromeTab(
    tab: GlassTab,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    // Selected is the accent, unselected ~82% white — the reference's values.
    // Inside the puck the accent copy re-draws this anyway, but the fold state
    // shows the cell without a puck, and it must still read as selected.
    val tint = if (selected) GlassAccent else Color.White.copy(alpha = 0.82f)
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
