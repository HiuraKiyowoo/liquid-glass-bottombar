# 02 — Backdrop capture

`Backdrop` is the abstraction for "the pixels behind this surface". This doc
covers how it is captured, the four implementations, and how to pick one.

---

## The interface

```kotlin
interface Backdrop {
    val isCoordinatesDependent: Boolean

    fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    )
}
```

It is a **draw instruction**, not a bitmap. When the glass draws, it calls
`drawBackdrop` and expects the implementation to paint "everything behind me"
into the current layer. That keeps capture lazy — nothing is rendered unless
something visible asks for it.

`isCoordinatesDependent` tells the modifier whether the capture changes when
the glass moves on screen. If `false`, the modifier can cache aggressively.

---

## The four implementations

### 1. `LayerBackdrop` — the default

Records a sibling subtree into a `GraphicsLayer` and re-draws it as the
backdrop source.

```kotlin
val backdrop = rememberLayerBackdrop()

Box(Modifier.fillMaxSize()) {
    // content that should be visible through the glass
    ContentList(Modifier.drawWithLayerBackdrop(backdrop))

    // glass on top
    GlassPill(backdrop = backdrop, ...)
}
```

- ✅ Pixel-accurate, works with arbitrary Compose content
- ✅ Cheap when reused — record once, sample many times
- ❌ The content is drawn **twice** (once for display, once into the layer)
- ❌ Needs the content and the glass to be in the same composition subtree

This is what the demo app uses for its main list.

### 2. `CanvasBackdrop` — for generated content

Draws into a canvas on demand. Best for gradients, procedural art, or a
pre-rendered image.

```kotlin
val backdrop = CanvasBackdrop { size ->
    drawRect(Brush.linearGradient(colors))
}
```

- ✅ No double-draw, fully controllable
- ✅ Great for tests and screenshots — deterministic
- ❌ You must implement the drawing yourself

### 3. `CombinedBackdrop` — stack them

Composites several backdrops in order.

```kotlin
val backdrop = CombinedBackdrop(listOf(gradientBackdrop, posterBackdrop))
```

- ✅ Lets you fake depth: flat gradient + a few posters is enough to make the
  lens readable without recording a whole list

### 4. `EmptyBackdrop` / `BackdropFreeze`

`EmptyBackdrop` draws nothing (used for measurement and as a null-object).
`BackdropFreeze` wraps another backdrop and returns the **last captured
frame** while a predicate is true:

```kotlin
val frozen = remember { BackdropFreeze(backdrop) }
// during a transition, freeze the capture:
frozen.frozen = { isAnimating }
```

Freezing is the single biggest win for animation smoothness — see
[06 — Performance](06-performance.md).

---

## The capture trick (why it isn't just a screenshot)

A naive `PixelCopy` screenshot is slow and one-frame stale. Instead the
modifier:

1. Opens a `GraphicsLayer` sized to the glass's bounds **plus padding**.
   Padding matters: refraction samples pixels from *outside* the shape, so
   the capture must extend past the edge.
2. Asks the `Backdrop` to draw into it.
3. Sets that layer as `renderEffect.input`, where the shader reads it via
   `uniform shader content`.

The padding is computed from the effects themselves — `blur()` and `lens()`
both grow `padding` as they're added. This is why the effect block must run
**before** the layer is allocated, not lazily during draw.

```kotlin
// inside the effect scope
if (radius > padding) padding = radius
```

If you write your own effect, remember to bump `padding`. Forgetting it
produces a hard, unmasked edge where the capture ran out.

---

## Coordinates and offset

The glass is rarely at the layer's origin. `LayoutCoordinates` translates the
glass's local space into the backdrop's space:

```kotlin
val offsetInBackdrop = coordinates
    ?.localToRoot(Offset.Zero)
    ?.minus(backdropOrigin)
```

Getting this wrong shows up as a **parallax drift**: the refracted image
slides relative to the real content as the glass moves. If you see that, the
offset is stale — the capture is being reused while the glass moved, which is
what `frozen` is supposed to prevent, but only during transitions.

---

## How `drawBackdrop` fits together

`Modifier.drawBackdrop(...)` is the public entry point. Internally it:

1. Builds a `BackdropEffectScope` (this is the `effects = { }` receiver).
2. Allocates the capture layer with the accumulated `padding`.
3. Draws `onDrawBehind` (under the glass, inside the shape).
4. Draws the processed backdrop.
5. Draws `onDrawSurface` (the tint).
6. Draws the highlight, then `onDrawFront` (content), then shadows.

`drawPlainBackdrop` is the same minus highlight/shadow — use it for
performance-sensitive surfaces or when you draw the rim yourself with
`Modifier.border`.

The demo app's `GlassPill` uses `drawBackdrop` (wants the full treatment),
while the folding tab bar uses `drawPlainBackdrop` plus a manual border
because it animates constantly.

---

## Checklist

- [ ] Content behind the glass is inside the same subtree (for `LayerBackdrop`)
- [ ] Capture padding covers `blur` radius **and** `refractionHeight`
- [ ] Shape passed to `drawBackdrop` is the same object as the `clip` shape
- [ ] Backdrop is `remember`ed, not recreated every recomposition
- [ ] `frozen` is wired to your animation state

---

Next: [03 — Refraction shader](03-refraction-shader.md)
