# 09 — Convx: long-press on a glass tab bar

A detailed teardown of how
[Convx](https://github.com/cosmictasterdev-creator/Convx) (GPL-3.0) wires
**press-and-hold on a liquid-glass tab** into a real action.

> **Status: implemented in this demo.**
> As of AniGlass 0.5.0 the behaviour below is live, and written from scratch
> (no GPL code copied): `GlassMotion.kt` owns the hold timer and the
> `0→1` long-press progress, `GlassChrome.kt` draws a second `SelectionPuck`
> on the held tab, and `GlassMenu.kt` is the anchored menu. Read this doc as
> the map of the *Convx* original, and `docs/08` for the porting steps.

Read this if you want: hold a nav item → glass reacts → a context menu grows
out of *that specific tab*.

Source files (Convx paths):

| File | Role |
|---|---|
| `ui/component/floatingtabbar/FloatingTabBar.kt` | `tapClickable`, `onLongClick: ((Rect) -> Unit)?` |
| `ui/component/floatingtabbar/FloatingTabBarTabs.kt` | the pressed lens copy, `InteractiveHighlight` |
| `ui/component/FloatingNavBar.kt` | `heldTab` state, anchors the menu |
| `ui/ios/component/IosContextMenu.kt` | `IosContextMenuOverlay` |
| `ui/ios/component/IosMenu.kt` | `IosMenuItem` / `IosMenuSection` |
| `AppNavTabContextMenu.kt` | the actual menu contents |
| `ui/component/AppNavigation.kt` | the *other* long-press style (rail) |

---

## 1. Two completely different long-press implementations

Convx uses **two** techniques, and picking the right one matters.

### A. `combinedClickable` + bounds — the tab bar

```kotlin
@Composable
internal fun Modifier.tapClickable(
    indication: Indication?,
    onClick: () -> Unit,
    onLongClick: ((Rect) -> Unit)? = null,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    if (onLongClick == null) {
        return clickable(onClick = onClick, indication = indication, interactionSource = interactionSource)
    }
    // Hold-to-open needs to tell the caller WHERE it was held, so the context menu can grow
    // out of that tab rather than out of the middle of the bar. Written from layout, read
    // from the gesture callback: a plain array, never snapshot state, so reporting bounds
    // every layout pass costs no recomposition.
    val bounds = remember { arrayOf(Rect.Zero) }
    return onGloballyPositioned { bounds[0] = it.boundsInWindow() }
        .combinedClickable(
            onClick = onClick,
            onLongClick = { onLongClick(bounds[0]) },
            indication = indication,
            interactionSource = interactionSource,
        )
}
```

Three details worth stealing:

1. **The callback receives a `Rect`, not nothing.** A long-press that only says
   "tab 2 was held" can't anchor a popup — it'll appear in the middle of the
   screen. Passing `boundsInWindow()` lets the menu grow *out of the tab*.
2. **`remember { arrayOf(Rect.Zero) }`, not `mutableStateOf`.** Layout writes
   it; the gesture reads it. A snapshot-state write from layout would
   invalidate the layout that just produced the value — every frame. A plain
   array is invisible to Compose's snapshot system, so this costs nothing.
3. **`onClick` is release-triggered.** The comment above the function is
   explicit:

   > Firing on finger-DOWN (the old behaviour) meant any touch that turned into
   > a scroll or a puck drag still navigated first — "opens a screen even when I
   > didn't drop the puck". Release-fire lets Compose's touch-slop arbitration
   > cancel the tap when the gesture becomes a drag/scroll.

### B. `InteractionSource` + `delay` — the navigation rail

For the rail, the tab's click has to be *deferred* (long-press opens a menu,
short-press navigates), so `combinedClickable` isn't enough — both actions
would fire:

```kotlin
LaunchedEffect(interactionSource) {
    var isLongClick = false
    interactionSource.interactions.collectLatest { interaction ->
        when (interaction) {
            is PressInteraction.Press -> {
                isLongClick = false
                delay(viewConfiguration.longPressTimeoutMillis)   // system value, not a magic 500
                isLongClick = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onSearchLongClick.invoke()
            }
            is PressInteraction.Release -> {
                if (!isLongClick) onItemClick(screen, currentIsSelected)
            }
            is PressInteraction.Cancel -> isLongClick = false
        }
    }
}
```

**When to use which:**

| Need | Use |
|---|---|
| Long-press *in addition to* click, no mutual exclusion | `combinedClickable` |
| Long-press *replaces* click (menu vs navigate) | `InteractionSource` + `delay` |
| Long-press inside a custom gesture detector you already own | manual timer in the pointer loop |

`viewConfiguration.longPressTimeoutMillis` (not a hardcoded `500`) respects
user accessibility settings and OEM overrides.

---

## 2. The state that anchors the menu

```kotlin
// FloatingNavBar.kt
var heldTab by remember { mutableStateOf<Pair<Screens, Rect>?>(null) }
val heldSections = heldTab?.let { (screen, _) -> tabContextMenu?.invoke(screen) }.orEmpty()

IosContextMenuOverlay(
    sections = heldSections,
    anchor = heldTab?.second?.takeIf { heldSections.isNotEmpty() },
    onDismissRequest = { heldTab = null },
)
```

Then on each tab:

```kotlin
onLongClick = tabContextMenu?.let { { bounds: Rect -> heldTab = screen to bounds } },
```

Notes:

- **One nullable state holds both the identity and the geometry.** No separate
  `menuOpen: Boolean` — `heldTab != null` *is* "open". Two sources of truth is
  how you get a menu that animates in from a stale rect.
- **`takeIf { heldSections.isNotEmpty() }`** — a tab with no menu must not open
  an empty popup. The docs on `navTabContextMenu` say it outright: *"a menu
  entry that navigates nowhere is worse than no menu"*.
- **`onLongClick` is only attached when a menu exists** (`tabContextMenu?.let`).
  If the caller passed nothing, the modifier falls back to plain `clickable` —
  no long-press machinery is even installed.

---

## 3. The menu contents

```kotlin
@Composable
internal fun navTabContextMenu(screen: Screens, navController: NavController): List<IosMenuSection> {
    @Composable
    fun item(@StringRes titleId: Int, route: String) = IosMenuItem(
        title = stringResource(titleId),
        onClick = { navController.navigate(route) },
    )

    val items = when (screen) {
        Screens.Home -> listOf(item(R.string.history, "history"), item(R.string.stats, "stats"), ...)
        Screens.Library -> listOf(item(R.string.history, "history"), item(R.string.account, "account"))
        Screens.Search -> listOf(item(R.string.charts, "charts_screen"), ...)
        else -> emptyList()
    }
    return if (items.isEmpty()) emptyList() else listOf(IosMenuSection(items))
}
```

The model is deliberately dumb:

```kotlin
@Immutable
data class IosMenuItem(
    val title: String,
    val description: String? = null,     // second, dimmer line (iOS 26 style)
    val icon: (@Composable (Color) -> Unit)? = null,
    val role: IosButtonRole? = null,     // destructive styling
    val selected: Boolean = false,       // leading checkmark
    val enabled: Boolean = true,
    val onClick: () -> Unit = {},
)

@Immutable
data class IosMenuSection(
    val items: List<IosMenuItem>,
    val header: String? = null,
)
```

**The idea behind it:** a tab's long-press menu contains *the destinations that
tab leads to but the bar has no room for*. Home → History / Stats / Listen
Together. It's not a generic "more options" — it's a shortcut into the tab's
own subtree. That's why iOS tab bars do it, and why it feels natural.

---

## 4. What the glass does during the hold

> **Note:** the code below is the *legacy* `FloatingTabBarTabs` variant, which
> is the clearest teaching example of the hidden-copy trick. The live bar
> (`FoldingTabGroup`) builds the same idea as two stacked layers — see
> [10 — material parity](10-convx-material-parity.md) §4. This repo now ships
> the live two-layer structure.

This is the part most people miss: Convx's hold **does** grow a lens, but not
by re-tinting the tab. It composes a **hidden copy** of the tab row and
refracts *that*.

```kotlin
// FloatingTabBarTabs.kt (legacy)
// Compose the sampled tab row only while pressed to avoid an idle lens pass.
if (backdrop != null && pressed) {
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .alpha(0f)                       // invisible source
            .layerBackdrop(tabsBackdrop)     // but still a backdrop source
            .graphicsLayer { translationX = panelOffset }
            .padding(sizes.tabBarContentPadding)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shapes.tabBarShape },
                effects = {
                    vibrancy()
                    blur(4f.dp.toPx())
                    lens(24f.dp.toPx(), 24f.dp.toPx())
                },
                highlight = null,
                shadow = null,
                onDrawSurface = { drawRect(colors.backgroundColor) },
            )
            .then(interactiveHighlight.modifier)
            // After drawDrop: tints only the icons, not the glass sample.
            .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
    ) { /* the same tabs again, zoomed in sync */ }
}
```

Four things to copy:

1. **`if (pressed)`** — the whole sampled row is composed *only* while a finger
   is down. Idle cost is exactly zero. Same principle as our
   `refractionHeight * progress`.
2. **`.alpha(0f)` + `.layerBackdrop()`** — the copy is invisible but still
   rendered into a layer, so it can serve as a backdrop source. This is how you
   get "glass that refracts *itself*".
3. **`highlight = null, shadow = null`** — the sampled copy is a pure lens. Rim
   and shadow belong to the visible chrome, not the sample, or you get doubled
   edges.
4. **The tint goes *after* `drawBackdrop`**, via `graphicsLayer(colorFilter = ...)`,
   so it colours only the icons and not the refracted sample. The comment says
   it: *"After drawBackdrop: tints only the icons, not the glass sample."*

There's also a `blur(4.dp)` — much lower than the bar's own frost used to be,
because the lens is doing the work and the sample is meant to stay readable.
Small blur / big lens is the recurring rule: the moment blur exceeds the lens,
the refraction is smeared away and you are back to "just blur".

---

## 5. The menu's own animation

`IosContextMenuOverlay` is worth a look for how it handles *exit*:

```kotlin
// The popup has to stay composed through the exit animation, so the transition -- not
// the caller's anchor -- decides when it is really over.
val transition = updateTransition(targetState = anchor != null, label = "iosContextMenu")
// The last anchor is kept for that exit: the menu shrinks back toward the thing it came
// out of, which the caller has already forgotten about by then.
val lastAnchor = remember { arrayOf(Rect.Zero) }
if (anchor != null) lastAnchor[0] = anchor
val anchorRect = anchor ?: lastAnchor[0]
```

The caller sets `heldTab = null` on dismiss and immediately forgets the rect.
The overlay keeps the last anchor in a plain array so the menu can **shrink
back toward the tab it came from** instead of collapsing in place.

`booleanArrayOf(true)` does the same job for "did it land above or below the
anchor" — written during layout, read during draw of the same frame. Again: a
plain array, because an observable write from layout invalidates the layout.

Also note: `spring(0.78f, 700f)` on enter, `tween(150)` on exit. Menus open
with weight and close quickly — the reverse of the naive "same spec both ways".

---

## 6. Comparison, and what this demo implements

| | Convx | This demo (`liquid-glass-bottombar`) |
|---|---|---|
| Long-press | `combinedClickable` → `Rect` → anchored menu | **implemented** — hold timer in `GlassPress`, `boundsInWindow()` per tab |
| Hold feedback | hidden sampled row refracted (`lens 24dp`, blur 4dp) | second `SelectionPuck` on the held tab + haptic + sheen |
| Lens target | the whole tab row, refracting itself | page + bar surface fade + accent glyph copy (two layers) |
| Action | `IosContextMenuOverlay` anchored to the held tab | `GlassMenu` Popup anchored to the held tab's bounds |
| Press physics | `DampedDragAnimation` + `InteractiveHighlight` | `GlassPress` + additive sheen |

The difference is emphasis, not capability:

- **Convx** holds → *menu*; the lens is a by-product of the press.
- **This demo** holds → *menu, and the puck visibly swells into a lens on the
  held tab* — the lens is a first-class part of the gesture.

---

## 7. Porting it: the checklist

If you want long-press → lens + action in this repo's engine:

- [ ] **Gesture**: add `combinedClickable` (if click still fires) or an
      `InteractionSource` + `delay` collector (if long-press replaces click).
      Inside our existing `GlassPress` pointer loop, the third option is a
      timer in `awaitMoveOrUp`.
- [ ] **Cancel on drag**: a hold that becomes a drag must not fire. Convx gets
      this free from Compose's touch slop; a manual timer needs
      `if (travelled > TapSlopPx) cancel()`.
- [ ] **Haptic**: `HapticFeedbackType.LongPress` at the moment it fires, not on
      press-down.
- [ ] **Bounds**: capture `boundsInWindow()` via `onGloballyPositioned` into a
      plain array, pass the `Rect` out — never a `mutableStateOf`.
- [ ] **Lens**: reuse `SelectionPuck` with its own `Animatable` progress,
      positioned at `slot * holdIndex`. No engine change needed.
- [ ] **Menu anchor**: one nullable `Pair<Id, Rect>?` state; `null` means
      closed.
- [ ] **Empty menu = no long-press**: don't install the modifier if the tab has
      no actions.

---

## License note

Convx is **GPL-3.0**. The snippets above are quoted for study. If you copy
code from it into a project, that project inherits GPL-3.0 obligations — unlike
the vendored `backdrop/` engine here, which is Apache-2.0. Re-implementing the
*behaviour* (as this doc does) is not a derivative work; pasting the source is.

---

Next: [08 — Porting checklist](08-porting-checklist.md)
