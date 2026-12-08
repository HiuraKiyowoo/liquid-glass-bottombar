# 07 — Pitfalls

Every bug hit while building the demo, what it looked like, and the fix.

---

## Build / runtime

### App crashes on launch after adding the library

```
java.lang.NoClassDefFoundError: androidx.compose.runtime.Composer ...
```

**Cause:** a binary AAR compiled against a *different* Compose version.
Compose's runtime symbols are not ABI-stable across minor versions, so a
prebuilt glass library that targets Compose 1.7 will explode on 1.12.

**Fix:** vendor the sources instead of depending on the AAR. That's exactly
why `backdrop/` is source code in this repo:

> Vendored so the library ships as source with this app (binary AARs compiled
> against older Compose broke at runtime).

**Rule: if a library touches Compose internals or `GraphicsLayer`, vendor it.**

### `Activity` not found / immediate FC

Make the activity `public` and check `AndroidManifest.xml` has the right
fully-qualified name. Trivial, but it happens.

### Shader compiles but draws nothing

Check the `uniform shader` name matches the string passed to
`RuntimeShaderEffect(shader, "content")`. A typo there gives a silently black
surface, not an error.

---

## Visual

### Looks like a flat translucent card

In order of likelihood:

1. **No backdrop** — the capture is empty. See [02](02-backdrop-capture.md).
2. **`refractionHeight` ≤ blur radius** — the blur smears the warp away.
   Lens height must exceed blur radius.
3. **Flat backdrop** — refraction of a uniform colour is invisible. Put
   something with detail behind it.
4. **No rim** — `highlight = null` and no `border`. Glass without a specular
   edge reads as a card.

### Hard rectangular edge around the glass

`padding` is too small — the capture ran out before the shader sampled outside
the shape.

```kotlin
if (radius > padding) padding = radius          // in blur()
if (padding > 0f) padding -= refractionHeight   // in lens()
```

Every effect must contribute to `padding`. If you write your own, do this.

### Seam / crease along the flat sides

The SDF gradient snaps where a straight side meets a corner arc. Fixed by
computing the gradient with **over-rounded** corners:

```glsl
float gradRadius = min(radius * 1.5, minHalf);
float2 gradBase = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
```

`radius * 1.5` (not `radius`). See [03](03-refraction-shader.md).

### Refraction drifts / parallax when the surface moves

The captured backdrop is one frame stale relative to the glass. Two fixes:

- Use `frozen = { isAnimating }` so the capture stops refreshing during
  transitions (the drift is invisible when frozen).
- Make sure `LayoutCoordinates` offsets are recomputed, not cached across
  position changes.

### Content is upside-down / inside-out

Sign of `refractionAmount`. Internally `lens()` negates it:

```kotlin
setFloatUniform("refractionAmount", -refractionAmount)
```

Flip the sign at the call site if your content looks inverted — it's a
direction convention, not a bug.

### Whole surface is warped like a fisheye

`refractionHeight` is too large relative to the surface. Keep it well under
`min(width, height) / 2`. On a 40dp puck, use ~8dp not 20dp.

### Pressed puck looks like a grey pill on glass

The tint isn't fading out as the lens takes over. Cross-fade them:

```kotlin
onDrawSurface = {
    drawRect(Color.White.copy(alpha = 0.10f * (1f - pressProgress)))
    drawRect(Color.Black.copy(alpha = 0.06f * pressProgress))
}
```

### Highlight invisible over light content

`BlendMode.Plus` is additive — adding white to white is white. Either clamp
the backdrop brightness under the glass or switch to `HighlightStyle.Ambient`
(normal blend).

---

## Motion / gesture

### Swipe on the tab bar doesn't work when starting on a label

A child `clickable` consumed the pointer stream. See the long comment in
`GlassMotion.kt` — the fix is **one** gesture detector for tap + drag, reading
on `PointerEventPass.Initial` with `requireUnconsumed = false`.

### Glass flashes white/black mid-animation

The glass composable was **re-parented**. Its backdrop capture is tied to its
position in the tree; changing parent invalidates it for a frame.

**Fix:** drive layout from one `fold`/progress float with `lerp`, never with
`AnimatedContent` or conditional composition. See
[05 — Motion](05-motion.md) pattern 2.

### Stutter at the end of every drag

Two `animateTo` calls on the same `Animatable` — the second cancels the first.
Guard it:

```kotlin
if (valueAnim.value == coerced || valueAnim.targetValue == coerced) return
```

And report the settled value **immediately**, not after the spring finishes.

### Tab selection jumps when tapping

Tap should not move the puck by itself — let the selection path own the
travel, so tap and programmatic selection go through the same animation. In
`release()`: `animateTravel = !tapped`.

### Multi-touch misreads a tap

A second finger landing should cancel the tap. The code re-targets:

```kotlin
val otherDown = event.changes.fastFirstOrNull { it.pressed }
if (otherDown == null) return change else pointer = otherDown.id
```

---

## Performance

### Janky scroll with glass present

Check, in order:

1. `backdropScale` — is it < 1?
2. `frozen` — wired to the animation state?
3. Is the backdrop `remember`ed? Recreating it re-captures every frame.
4. `chromaticAberration` on a large surface? That's 3× cost — remove it.
5. Are animated properties read in **composition** instead of
   `graphicsLayer { }`? Every state read in composition forces a recomposition.

### Only the first frame is correct

The backdrop is captured once and never invalidated. Make sure the content
behind it is drawn through `drawWithLayerBackdrop(backdrop)` so the layer is
recorded on every pass.

---

## Platform

### Everything is invisible on an old device

`isRuntimeShaderSupported()` is `false` below API 33. The engine no-ops the
lens and highlight shaders — you should still see the tint. If you see
*nothing*, your `onDrawSurface` tint is likely `alpha = 0` or you're relying
on the shader for the fill. Always draw a tint.

### Works in debug, broken in release

R8 stripped `RuntimeShader` internals or the `uniform` reflection path. Add
keep rules for the `backdrop` package, or (simpler) don't minify while
iterating — the demo ships `isMinifyEnabled = false`.

---

Next: [09 — Convx: long-press](09-convx-longpress.md)
