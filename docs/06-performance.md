# 06 — Performance

Real-time refraction is expensive. These are the levers, in order of impact.

---

## The cost model

For one glass surface per frame:

```
capture  = render backdrop subtree into a layer   (≈ full redraw of that subtree)
effects  = N chained RenderEffect passes          (blur, lens, dispersion)
composite = draw processed layer + tint + rim
```

Multiply `effects` by **3** if you enable `chromaticAberration` (three texture
samples per pixel instead of one).

The expensive parts, in practice:

1. **Capture** — drawing the backdrop content a second time. Usually the
   biggest single cost, and the one people don't budget for.
2. **Blur** — cost is proportional to area × radius.
3. **Lens** — proportional to perimeter, not area (thanks to the early-out).
4. **Dispersion** — 3× the lens cost, on the whole surface.

---

## Lever 1 — `backdropScale`

The single most effective knob:

```kotlin
.drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    backdropScale = 0.5f,      // capture at half resolution
    effects = { ... },
)
```

The capture is rendered at `scale ×` resolution and upscaled. Because the
first thing the shader does is *blur* it, the upscale is invisible.

The demo's shared pool uses:

```kotlin
/** Fraction of screen size the shared blur is computed at; the blur hides the upscale. */
const val GlassPoolScale = 0.35f
```

`0.35` is aggressive. It was chosen after profiling showed janky frames at
`0.5` during scroll. Below ~`0.3` the lens edge starts to show stair-stepping
because the *refraction* (which is not blurred) inherits the low resolution.

Rule: **scale down as far as the lens edge allows, then back off 10%.**

⚠️ Pixel-sized effects (`blur(18f.dp.toPx())`, `refractionHeight`) must be
scaled by the same factor or they become wrong-sized at low resolution. The
modifier does this internally — but if you write a custom effect, do it
yourself.

---

## Lever 2 — Freeze during motion

While a surface is moving, its backdrop capture is stale anyway (it moves one
frame behind). Reusing the last capture is free and removes the per-frame
capture cost entirely:

```kotlin
val frozen = remember { BackdropFreeze(backdrop) }

GlassPill(
    backdrop = frozen,
    modifier = Modifier.drawBackdrop(
        frozen = { isAnimating },   // reuse last capture while true
        ...
    ),
)
```

Visually you cannot tell — a moving glass surface with a one-frame-old
refraction is indistinguishable from a fresh one. The savings are large
because animation is exactly when you can least afford the capture.

---

## Lever 3 — Pool multiple surfaces into one pass

If you have N glass surfaces that move together, N layers + N shader passes
becomes 1 layer + 1 pass:

```kotlin
fun BackdropEffectScope.poolLens(
    refractionHeight: Float,
    refractionAmount: Float,
    depthEffect: Boolean,
)
```

`GlassPool` collects every `poolLens` request in a frame, then runs
`MultiRefractionShaderString` once over a single shared layer with
`uniform float4 rects[8]`.

Use it for: tab bars with pills, rows of chips, segmented controls — anything
where several surfaces share a backdrop and animate together.

```kotlin
// per-surface: no effect on its own layer
effects = { poolLens(20f.dp.toPx(), 18f.dp.toPx(), depthEffect = false) }
```

**Cap is 8 shapes** (`MultiRefractionMaxShapes`). Beyond that, split into two
pools.

---

## Lever 4 — Effects only when visible

The cheapest shader call is the one that isn't made:

```kotlin
effects = {
    val p = press.pressProgress
    if (p > 0.01f) {
        lens(
            refractionHeight = 12f.dp.toPx() * p,
            refractionAmount = 16f.dp.toPx() * p,
        )
    }
}
```

`lens()` already early-returns at `<= 0`, but skipping the whole block avoids
rebuilding the effect chain. At rest, an idle puck costs **zero** shader work.

Same principle for `chromaticAberration`: enable it only on small, focused
surfaces. Never on a full-width bar.

---

## Lever 5 — Prefer `drawPlainBackdrop`

```kotlin
Modifier.drawBackdrop(...)        // backdrop + highlight shader + shadows
Modifier.drawPlainBackdrop(...)   // backdrop only, you draw the rest
```

Each of `highlight`, `shadow`, `innerShadow` is an additional draw pass
(highlight and inner shadow are themselves shaders). On surfaces that animate
constantly, `drawPlainBackdrop` + a plain `Modifier.border` is meaningfully
cheaper and nearly indistinguishable at 0.5dp.

The demo does exactly this: `GlassPill` (static) uses `drawBackdrop`, the
folding tab bar uses `drawPlainBackdrop` + `border`.

---

## Budgets that worked

Measured on a mid-range 2023 device at 120Hz:

| Scenario | Frame budget used | Notes |
|---|---|---|
| Static pill, full quality | ~2 ms | Fine |
| Pill while scrolling list | ~6 ms | Freeze enabled |
| Tab bar + puck + sheen | ~5 ms | Pooled lens, plain backdrop |
| Puck pressed with dispersion | ~7 ms | Small surface, 3× samples OK |
| **Dispersion on a full-width bar** | **~18 ms** | ❌ drops frames |

The last row is the one to avoid.

---

## Profiling checklist

- [ ] Enable **GPU rendering profile** in developer options; look for red
      bars during scroll, not during idle
- [ ] Check `Layout Inspector` → is the glass recomposing? It shouldn't be —
      all animation should be `Animatable` + `graphicsLayer`, not state reads
      in composition
- [ ] Use `Modifier.graphicsLayer { }` for animated alpha/scale so it stays on
      the render thread
- [ ] Verify `remember { }` around the backdrop — recreating it each
      recomposition re-captures every frame
- [ ] On API 33+ only; below that `isRuntimeShaderSupported()` is false and
      everything silently degrades to blur

---

## Degradation ladder

Build in this order, so each step down is automatic:

| Condition | Behaviour |
|---|---|
| API 33+ | Full: blur + lens + dispersion + shader rim |
| API 31–32 | Blur only (`RenderEffect`), plain rim |
| API 26–30 | Translucent tint + `Modifier.blur` (content-only) — or nothing |
| Low battery / reduced motion | `backdropScale = 0.25f`, no dispersion |

`Platform.kt`:

```kotlin
fun isRenderEffectSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
fun isRuntimeShaderSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
```

The vendored engine checks these internally, so the effect calls are safe to
write unconditionally — they just no-op. That's why the recipe code never has
`if (SDK_INT >= 33)` in it.

---

Next: [07 — Pitfalls](07-pitfalls.md)
