# 10 — Convx nav bar: the full trace, and why ours looked like "just blur"

A line-by-line trace of how the reference app's bottom navigation is actually
put together, what each layer contributes, and the exact parameter changes that
took this demo from *"kek blur doang"* to the real thing.

Everything here is a **behaviour description**. The reference is GPL-3.0, so no
source was copied into this MIT repo — only numbers, orderings, and structure,
which are not copyrightable expression. The shader engine both apps use
(Kyant0/backdrop) is Apache-2.0 and is vendored here in `backdrop/`.

---

## 0. The 60-second answer

A nav bar that "looks like blur only" is almost always missing **four of these
five** things:

| # | What is missing | What it costs you |
|---|---|---|
| 1 | **Saturation boost before blur** | colours behind the bar turn grey; no "glass", just frosted plastic |
| 2 | **Small blur (3–8dp, not 18dp+)** | you destroy the detail the lens is supposed to bend → nothing to refract |
| 3 | **The UI *under* the bar is not in the backdrop** | the puck refracts the page, never the icons; it reads as a blurry disc |
| 4 | **No directional specular rim** | a uniform 1dp border reads as a painted stroke, not a lit edge |
| 5 | **The lens never sharpens on press** | the surface doesn't "come into focus" under the finger, so the press has no optical payoff |

This demo had **1, 2, 3, 4** wrong and no press-sharpening. All five are fixed.

---

## 1. File map (the real one)

The reference app has three generations of the same idea in-tree. Only one is
live for the phone bottom bar.

| Path | Lines | Live? | Role |
|---|---|---|---|
| `ui/component/FloatingNavBar.kt` | 665 | **yes** | wires everything; decides `useGlass`, builds the glass modifier |
| `ui/component/GlassEffect.kt` | 700+ | **yes** | `Modifier.liquidGlass` — the actual material |
| `ui/theme/GlassTintTokens.kt` | ~200 | **yes** | every colour constant in the material |
| `floatingtabbar/FoldingTabBar.kt` | 299 | **yes** | one `Layout` that folds the whole bar by one number |
| `floatingtabbar/FoldingTabGroup.kt` | 350 | **yes** | the tab row + the selection puck (two layers) |
| `floatingtabbar/FoldingTabGroup.kt:_` | — | — | `FoldingTabCell` = one tab, `combinedClickable` + bounds |
| `floatingtabbar/AccessoryHost.kt` | 199 | **yes** | flies the mini-player between fold states |
| `floatingtabbar/FoldGeometry.kt` | 59 | **yes** | all fold x/y/width from one `fold` float |
| `floatingtabbar/BarMotion.kt` | 217 | **yes** | collapse/expand spring + delay tokens |
| `floatingtabbar/FloatingTabBarBars.kt` | 498 | *legacy* | the pre-fold `InlineBar`/`ExpandedBar` pair |
| `floatingtabbar/FloatingTabBarTabs.kt` | 632 | *legacy* | `ExpandedTabs` — the older single-backdrop puck |
| `catalog/components/LiquidBottomTabs.kt` | 312 | *catalog* | Kyant0's demo component, vendored; used by search screens |
| `catalog/utils/DampedDragAnimation.kt` | 194 | **yes** | press/drag/velocity physics (Apache-2.0) |
| `catalog/utils/InteractiveHighlight.kt` | 131 | **yes** | finger sheen + spot (Apache-2.0) |

**Read this first:** `ExpandedTabs` (the version most people find when they
search "liquid glass bottom bar") is *not* what the app ships. The live version
is `FoldingTabGroup`, and its puck is built differently — two stacked layers
instead of one combined backdrop. Getting this wrong is why a copy can look
close but still not right.

---

## 2. The layer stack (bottom to top)

```
 ┌─ page content (the list) ──────────────────────────────────────────┐
 │                                                                    │
 │  ╔═ 1. nav shell (recorded) ══════════════════════════════════╗  │
 │  ║  elastic: +4dp grow, tanh pull toward the finger             ║  │
 │  ║  liquidGlass: saturation → blur 3dp → lens 28.8/33.1dp       ║  │
 │  ║  + directional rim 0.8dp white 30% @45°                    ║  │
 │  ║  + Shadow.Default                                            ║  │
 │  ║  + surface: white 15% lift (dark) / 40% (light)              ║  │
 │  ║  + dark rim: 1.6dp black 32%, two diagonal gradients, ON TOP ║  │
 │  ╚══════════════════════════════════════════════════════════════╝  │
 │                                                                    │
 │  ┌─ 2. tab row (visible) ───────────────────────────────────────┐  │
 │  │  icons + labels; selected 1.0, unselected white @ 62%        │  │
 │  │  EVERY cell scales 1 → 1.2 with press (the row leans in)     │  │
 │  └──────────────────────────────────────────────────────────────┘  │
 │                                                                    │
 │  ┌─ 3. hidden accent copy (alpha 0, recorded) ──────────────────┐  │
 │  │  same icons at the same 1 → 1.2 zoom, no surface             │  │
 │  │  ColorFilter.tint(accent) → feeds tabsBackdrop               │  │
 │  │  always composed; alpha 0 does not stop layer recording      │  │
 │  └──────────────────────────────────────────────────────────────┘  │
 │                                                                    │
 │  ╔═ 4. puck layer A: glass body ════════════════════════════════╗  │
 │  ║  backdrop = page + (surface × pressProgress)                 ║  │
 │  ║  vibrancy → blur 8dp×(1−p) → lens 10dp·p / 14dp·p (disperse) ║  │
 │  ║  Highlight.Default × p, Shadow × p, InnerShadow 8dp·p        ║  │
 │  ║  surface: white 10%×(1−p) + black 3%·p                       ║  │
 │  ╚══════════════════════════════════════════════════════════════╝  │
 │                                                                    │
 │  ┌─ 5. puck layer B: refracted glyphs ──────────────────────────┐  │
 │  │  backdrop = tabsBackdrop, same lens, no rim, no shadow       │  │
 │  └──────────────────────────────────────────────────────────────┘  │
 └────────────────────────────────────────────────────────────────────┘
```

Layer **3 + 5** are the whole difference between "glass" and "blurry pill".

---

## 3. `Modifier.liquidGlass` — the material

The bar's own surface comes from one modifier. Defaults for the nav bar:

| Knob | Value | Note |
|---|---|---|
| `vibrancy` | `2.0` | mapped to `saturation = 1 + 0.5 × vibrancy = 2.0` |
| `blurRadius` | `3.dp` | yes, three. The lens does the work, not the blur |
| `lensHeight` | `0.60 × 48dp = 28.8dp` | fraction of `LENS_MAX_DP = 48` |
| `lensAmount` | `0.69 × 48dp = 33.12dp` | |
| `depthEffect` | `false` (bar), `true` (puck in the older variant) | |
| `chromaticAberration` | `false` on the bar, `true` on the puck | |
| `highlight` | `width 0.8dp`, `HighlightStyle.Default(color=white 0.30, angle=45°)` | directional gradient |
| `highlightOpacity` | `0.30` dark / `0.40` light | hero screens: `0.48` / `0.55` |
| `shadow` | `Shadow.Default` (radius 24dp, black 10%) | |
| `baseSurfaceOpacity` | `0.15` dark / `0.40` light | the white lift, not a dark smoke |
| `neutralTint` | dark: `#EBEBF5 @ 0%`; light: `#3C3C43 @ 5%` | dark glass tints nothing |
| dark outer rim | `1.6dp @ 32%`, angle 45° | paired with the bright rim inside |
| capture scale | `glassResolutionScale(3dp) = 0.30` | blur ≤ 2.5dp keeps full res |

Effect order is `colorControls(saturation)` → `blur` → `lens`. The lens **must**
be last: it samples the already-processed layer, so putting it before the blur
smears the refraction away.

> This demo uses `blur = 3dp`, `saturation = 2.0`, `lens = 24/28dp` (the same
> *proportion* at our 56dp row height), rim `0.8dp @ 30% @ 45°`,
> `Shadow.Default`, and a 15% lift. See `GlassMaterial.kt`.

---

## 4. The puck (live version, `FoldingTabGroup`)

Two `drawBackdrop` boxes, same shape, stacked:

### Layer A — the body

```kotlin
drawBackdrop(
    backdrop = pagePlusSurface,     // page, then bar surface at alpha = p
    shape = { Capsule },
    effects = {
        vibrancy()
        blur(8.dp.toPx() * (1f - p))              // frost fades out
        lens(10.dp.toPx() * p, 14.dp.toPx() * p,  // refraction fades in
             chromaticAberration = true)
    },
    highlight = { Highlight.Default.copy(alpha = p) },
    shadow = { Shadow(alpha = p) },
    innerShadow = { InnerShadow(radius = 8.dp * p, alpha = p) },
    onDrawSurface = {
        drawRect(white(0.10f), alpha = 1f - p)    // flat wash at rest
        drawRect(black(0.03f), alpha = p)         // slight shade when pressed
    },
)
```

`pagePlusSurface` is a custom `Backdrop`: draw the page, then composite the
bar's own recorded `LayerBackdrop` on top at `alpha = pressProgress`. That is
why the pressed puck looks like a *thicker slice of the bar* rather than a lens
floating above it. Implementation here: `SurfaceFadeBackdrop` in
`GlassMaterial.kt` (a `saveLayer` with a scaled `Paint`).

### Layer B — the glyphs

```kotlin
drawBackdrop(
    backdrop = tabsBackdrop,        // the alpha-0 tinted copy of the tab row
    shape = { Capsule },
    effects = { lens(10.dp.toPx() * p, 14.dp.toPx() * p, chromaticAberration = true) },
    highlight = null,
    shadow = null,
)
```

At rest `p = 0`, so `lens()` returns immediately and this layer simply draws the
accent-tinted glyphs clipped to the puck — the selected icon shows in the accent
colour inside the pill. As you press, the glyphs stretch and separate into
colour fringes. **This is the "glass" read.** Skip layer B and no parameter
tuning will save you.

### Why two layers instead of `rememberCombinedBackdrop`

`CombinedBackdrop` draws both sources into one image, then lenses the composite
once. It works, but:
- you cannot fade the bar surface in by press progress;
- the glyph copy and the page are baked together, so the dispersion applies to
  both at equal strength and the icons look muddy.

Two passes give independent control and match the live app.

---

## 5. Geometry and motion tokens

| Token | Value |
|---|---|
| expanded row height | `68dp` |
| inline row height | `48dp` |
| search row height | `48dp` |
| content padding | `4dp` all sides |
| tab width | `88dp` fixed (equal cells) |
| tab spacing | `0dp` |
| component spacing (pill ↔ search circle) | `8dp` |
| press scale | `78/56 = 1.3929` |
| slot growth | **re-measured in layout**, not `graphicsLayer` scale |
| cell growth | every tab `1 → 1.2`, via `LocalLiquidBottomTabScale` |
| press spring | `spring(1f, 1000f, 0.001f)` — critically damped, snappy |
| scaleX/Y springs | `spring(0.6f, 250f)`, `spring(0.7f, 250f)` |
| value spring | `spring(1f, 1000f, 0.001f)` |
| velocity stretch | `scaleX /= 1 − (v·0.75)`; `scaleY *= 1 − (v·0.25)` |
| panel tug | `4dp · sign(f) · EaseOut(|f|)`, `f = drag/totalWidth` |
| shell stretch | `lerp(1, 1 + 4dp/h, p)` + tanh pull toward the finger, shell only |
| cell content scale | `1 → 1.2` for every cell, in sync with the slot |
| elastic translation | `m · minDim · tanh(0.05 · finger / minDim)`, `m = 2` on pills |
| collapse | `317ms`, morph `560ms` |
| expand | `251ms`, morph `470ms` |
| gooey blur pulse | `12dp` peak, `0 → 1 @ 50% → 0` over the transition |
| backdrop freeze tail | `120ms` after scrolling stops |
| sheen | `white 8%` overall + `white 15%` radial spot, `r = 1.5 × minDim` |

Our demo keeps its own fold geometry (56dp rows, two-row chrome) but adopts the
press spring, scale, velocity stretch, panel tug, swell, content scale, sheen
and the whole material. `GlassSpec` holds every number.

---

## 6. What was wrong here, concretely

`git show` of the pre-fix `GlassChrome.kt`:

| | before | after |
|---|---|---|
| saturation | none | `colorControls(saturation = 2f)` |
| bar blur | `18dp` | `3dp` |
| bar lens | `20dp / 18dp`, no rim | `24dp / 28dp`, directional rim + shadow |
| bar fill | flat `white 16%` | `white 15%` lift + rim + shadow |
| puck backdrop | page only | page **+ bar surface fade** + glyph copy |
| puck at rest | rim at `0.35 alpha` | flat wash, blur `8dp` |
| puck lens | `12/16dp`, no dispersion | `10/14dp`, dispersion, blur→0 |
| puck rim | `Highlight.Default × (0.35+0.65p)` | `× p` |
| press spring | `spring(0.5f, 300f)` (slow, bouncy) | `spring(1f, 1000f)` |
| finger sheen | implemented, never attached | drawn over the surface |
| glyph scale | static | all cells `1 → 1.2` with press |
| slot growth | `graphicsLayer` scale (zoomed the sample) | `layout` re-measure, 1:1 sample |
| surface layer | included the icons | shell only; icons are a separate layer |
| dark rim | uniform 1.2dp stroke drawn behind | 1.6dp, two diagonal gradient passes over the glass |
| shell motion | none | 4dp growth + tanh pull toward the finger |
| sheen spring | same spring as the press | its own slower spring (0.5 / 300) |
| hold lens | none | second puck on the held tab |

The single most visible change is `blur 18dp → 3dp` plus layer B. The bar stops
looking like frosted plastic and starts bending the text under it.

---

## 7. Port checklist

1. `colorControls(saturation = 2f)` **before** `blur` **before** `lens`.
2. Blur ≤ 8dp. If the bar is over a busy list, 3dp is correct.
3. Record the bar **shell**, not the row: `Box(Modifier.layerBackdrop(surface)) { glass }`
   with the tabs drawn as a *sibling* of that box. If the glyphs are inside the
   recorded box they are refracted twice and the puck shows the icons twice.
4. Compose a second, `alpha(0f)` copy of the tab row, `layerBackdrop(tabs)`,
   then `graphicsLayer { colorFilter = ColorFilter.tint(accent) }`.
5. Puck = two `drawBackdrop`s, same shape: body over `page+surface·p`, glyphs
   over `tabs`.
6. The shell's elastic layer (`graphicsLayer`) goes on the shell only — never
   wrap the glyph row in it, or the icons slide with the surface.
7. `blur × (1−p)` and `lens × p` in the same effects block.
8. Grow the slot with a `layout` re-measure (`Constraints.fixed(grownW, grownH)`),
   never `graphicsLayer { scaleX = … }` — scaling the layer magnifies the
   backdrop sample and the refraction stops matching the content.
9. Rim/shadow/inner shadow alpha multiplied by `p`; surface wash by `(1−p)`.
10. Press spring critically damped at stiffness 1000; scale springs may bounce.
11. Verify on device: hold a tab — you must see the glyph *bend and fringe*, not
    just a soft circle. If it doesn't, layer B or the lens is missing.

### Smoke test (what "correct" looks like)

- At rest: the bar shows the page through it, colours slightly punchier, a
  bright top-left rim, a soft shadow, and the selected glyph in the accent
  colour inside the pill.
- Light press: the pill's frost disappears, the glyph under it stretches ~1.39×
  and its edges split into colour fringes (dispersion).
- Drag: the whole bar shifts a few dp against the drag direction; the pill
  squashes along travel.
- Release: everything settles in one spring, no bounce past ~4%.

---

## 8. Licence note

- `backdrop/` here — Apache-2.0 (Kyant0). Vendored, notices kept.
- The reference app — GPL-3.0. Its *values and layer structure* are described
  above; its *code* was not copied. Do not paste its `.kt` files into a
  non-GPL project.
- `GlassPool.kt` in this repo is the one GPL-derived file; it is isolated and
  documented in `LICENSE`.

---

## 9. Residual differences (deliberate)

These are the only places this demo is not pixel-identical, and why:

| Difference | Why it is acceptable |
|---|---|
| Silhouette is a plain `Capsule`, the reference uses a *continuous* capsule (squircle-curvature) | At a full-round cap the two differ by well under 1px at bar scale. Implementing continuous curvature is worth it for cards/sheets, not a stadium. |
| Backdrop capture runs at full resolution; the reference drops to ~0.30 for a 3dp blur | Full resolution is sharper and this demo is not shipping a music player on mid-range hardware. `backdropScale` is documented in docs/06 if you need the saving. |
| Fold/collapse timings (`317ms` / `251ms`, gooey pulse) are not copied | They belong to the reference's two-state chrome, which this demo replaced with a different fold geometry. The glass does not depend on them. |
| No search circle / mini-player flight parity | Out of scope: the material is the subject of this repo, not the whole app shell. |

Everything that makes the *material* read as glass — saturation, blur, lens,
rim, dark rim, shadow, the two-layer puck, the shell deformation — is at parity.

## 10. Device check (do this before calling it done)

On a real device, with a busy list behind the bar:

1. **Rest**: colours behind the bar should look *more saturated* than the same
   colours outside it, and the top-left edge should catch a bright gradient.
   If the bar looks grey and flat, the saturation step is missing.
2. **Press**: the frost must disappear and the text under your finger must
   stretch and split into faint red/blue fringes at the edges. If you see a
   soft circle instead, layer B is not being recorded.
3. **Drag**: the shell should lag a few dp behind your finger; the slot should
   squash along the direction of travel, not zoom.
4. **Release**: one spring settles everything, no bounce past ~4%.
5. **Long-press**: the puck appears on the tab under your finger (even an
   unselected one) and the menu grows out of that tab.

If 2 fails, nothing else matters — go back to §4 layer B.
