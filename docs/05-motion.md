# 05 — Motion

A still glass surface is a filter. Motion is what makes it *liquid*.

Three patterns in the demo, in increasing complexity:

| Pattern | Where | What it teaches |
|---|---|---|
| Press swell | `SelectionPuck` + `GlassPress` | Geometry follows the finger |
| Folding chrome | `GlassChrome` | One value drives many layouts |
| Drag-to-throw | `GlassPress` | Springs that can be interrupted |

---

## Spring tokens

The physics in `GlassMotion.kt` uses explicit `Spring(damping, stiffness)`
pairs rather than `Spring.DampingRatioMediumBouncy` style constants. That's
because each of these is tuned for a different perceived mass:

```kotlin
private val valueSpec   = spring<Float>(1f,    1000f, 0.001f)  // tab index: snappy, no overshoot
private val pressSpec   = spring<Float>(1f,    1000f, 0.001f)  // press in/out: instant, no bounce
private val scaleXSpec  = spring<Float>(0.6f,   250f, 0.001f)  // horizontal swell
private val scaleYSpec  = spring<Float>(0.7f,   250f, 0.001f)  // vertical swell (a touch softer)
private val velocitySpec = spring<Float>(0.5f,  300f, 0.01f)
private val fingerSpec  = spring<Offset>(0.5f,  300f, Offset.VisibilityThreshold)
```

`spring<Float>(dampingRatio, stiffness, visibilityThreshold)`. The
`visibilityThreshold` matters: it's when the animation decides it's "done".
Leaving it at `0.001f` for positions makes movement stop imperceptibly
smoothly instead of snapping the last pixel.

**Why X and Y differ** (`0.6` vs `0.7`): a perfectly symmetric swell reads as
a zoom. Making the vertical slightly softer gives it a hint of gravity — the
puck squashes a little as it grows. Nobody will consciously notice; everybody
would notice if it were symmetric.

---

## Pattern 1 — Press swell

The whole effect, from `GlassMotion.kt`:

```kotlin
/** The puck's pressed scale: Convx's 78/56 — a ~39% swell under the finger. */
private const val PressedScale = 78f / 56f
```

On press, four things animate in parallel:

```kotlin
onPressStart = { down ->
    travelled = 0f
    startFinger = down.position
    scope.launch {
        launch { pressAnim.animateTo(1f, pressSpec) }
        launch { scaleXAnim.animateTo(PressedScale, scaleXSpec) }
        launch { scaleYAnim.animateTo(PressedScale, scaleYSpec) }
        launch { fingerAnim.snapTo(startFinger) }
    }
}
```

**Why `launch { launch { } }`** — each property gets its own coroutine so they
animate concurrently with *different* specs. A single `animateTo` chain would
serialise them.

**Why `snapTo` for the finger** — the sheen's radial gradient must jump to the
touch point instantly. Any spring on that reads as lag.

Then `pressProgress` (0→1) feeds everything visual:

```kotlin
lens(
    refractionHeight = 10.dp.toPx() * progress,
    refractionAmount = 14.dp.toPx() * progress,
    chromaticAberration = true,
    chromaticAberrationAmount = 0.5f,
)

// ...while the rest frost fades OUT, so the press "comes into focus":
blur(8.dp.toPx() * (1f - progress))
```

The lens **does not exist at rest**. `refractionHeight * 0 = 0`, and `lens()`
early-returns when the height is ≤ 0 — so there is zero shader work on an
idle puck. It only materialises under the finger, which is both cheaper and
more magical.

The reason the press *reads* as glass, though, is the crossfade: blur × (1−p)
against lens × p. The same surface goes from frosted to optically sharp under
your finger. A lens that fades in over an already-frosted surface looks like a
smudge; the sharpening is the payoff.

---

## Pattern 2 — One value, many layouts

The folding chrome is driven entirely by a single float:

```kotlin
val fold by animateFloatAsState(
    targetValue = if (collapsed) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
    label = "chromeFold",
)
```

```
fold = 0 (expanded)                  fold = 1 (collapsed)
┌────────────────────────┐           ┌─────┬──────────────────┐
│  now playing pill      │           │ tab │   now playing    │
├────────────────────────┤           └─────┴──────────────────┘
│ Beranda Jadwal Profil  │
└────────────────────────┘
```

**Do not use `AnimatedContent` or remount the tree.** Everything is derived
from `fold` via `lerp` on width/offset/alpha, so the glass surface never
changes parent — which means its backdrop capture stays valid for the whole
animation.

That's the key constraint: **the glass must not be re-parented mid-animation**,
or the backdrop will thrash and you'll get a visible flash. One fold value
plus `lerp` keeps the same composable instance alive.

`dampingRatio = 0.78f` is deliberately under-damped — it overshoots very
slightly and settles. Fully damped (`1f`) feels mechanical; anything under
`0.7` bounces visibly and looks toy-like.

---

## Pattern 3 — Drag to throw

A swipe across the bar moves the selection puck and lets it land on a tab:

```kotlin
onMove = { change, dragAmount ->
    travelled += abs(dragAmount.x)
    scope.launch { fingerAnim.snapTo(change.position) }
    if (enabled && dragAmount.x != 0f) {
        val step = pxPerTab.coerceAtLeast(1f)
        val next = (valueAnim.targetValue + dragAmount.x / step).coerceIn(range)
        scope.launch {
            valueAnim.snapTo(next)              // follow the finger 1:1
            velocityAnim.snapTo(dragAmount.x / step)
        }
    }
}
```

**`value` is a float tab index.** At rest it's an integer; mid-drag it's
`2.37`, so the puck can be parked between tabs. Converting to an integer
before releasing is what makes the settle spring look natural.

**`snapTo` during drag, `animateTo` on release.** Following the finger must be
1:1 — any smoothing here is felt as lag. The spring only takes over when the
finger leaves.

**Distance decides tap vs drag:**

```kotlin
private const val TapSlopPx = 12f
val tapped = !wasCancelled && travelled < TapSlopPx
```

12px, accumulated (`travelled += abs(dragAmount.x)`), so a jittery finger
doesn't cancel an intended tap.

---

## The gesture trap (read this before you copy a reference impl)

There's a long comment in `GlassMotion.kt` worth quoting because it's a real
bug that cost time:

> Deliberate difference from Convx: tap and drag are handled by **ONE gesture
> detector** instead of a `clickable` per tab plus a drag handler. A child
> `clickable` consumes the pointer stream, so a swipe that starts on a label
> would be eaten before the drag ever sees it — that is why the reference
> attaches its drag to the puck overlay, where nothing is clickable.

If your swipe-to-change-tab doesn't work when the finger starts on a label,
this is why. Fix: one `pointerInput` handling both, reading on
`PointerEventPass.Initial` so nothing can hide the stream:

```kotlin
val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
// ...
val event = awaitPointerEvent(PointerEventPass.Initial)
```

`Initial` means you see the event before children do, and
`requireUnconsumed = false` means you see it even if something already ate it.
This detector **does not consume** anything, so ancestors still scroll — the
bar can be swiped without killing the list scroll underneath.

---

## The sheen

Press alone (scale + lens) isn't enough. Convx adds an additive white glow
under the finger:

```kotlin
val spot = Color.White.copy(alpha = 0.15f * p)
drawRect(
    brush = Brush.radialGradient(
        colorStops = arrayOf(0f to spot, 0.5f to spot, 1f to Color.White.copy(alpha = 0f)),
        center = finger,
        radius = size.minDimension * 1.5f,
    ),
    blendMode = BlendMode.Plus,
)
```

Two details:

- **`colorStops` holds `spot` flat from 0 to 0.5** before fading. A plain
  two-stop gradient has a bright pinpoint; holding it makes a soft pool.
- **`BlendMode.Plus`** — additive, so the sheen lights up the glass instead of
  washing it out. Same reason the rim uses `Plus`.

---

## Interruptibility

Every animation here can be interrupted mid-flight and reverses from its
current value — that's inherent to `Animatable.animateTo` with springs. Two
guard rails in the code:

```kotlin
// Don't restart a travel that's already heading to the target:
if (valueAnim.value == coerced || valueAnim.targetValue == coerced) return
```

```kotlin
// Report immediately, not after the settle: the caller's LaunchedEffect(selected)
// then calls animateToValue(target), which no-ops on the target check.
if (animateTravel) onSettled?.invoke(target)
```

Both exist to prevent the same bug: a second `animateTo` on the same
`Animatable` cancels the first, and the visible result is a **stutter at the
end of every drag**.

---

## Summary of rules

1. One `Animatable` per animated property, each with its own spring spec.
2. `snapTo` while following a finger, `animateTo` when releasing.
3. Drive layout changes from **one** value via `lerp`; never remount the glass.
4. Lens cost scales with `pressProgress`, so idle surfaces are free.
5. One gesture detector for tap + drag; read on `PointerEventPass.Initial`;
   don't consume.
6. Guard `animateTo` against re-targeting the same value.

---

Next: [06 — Performance](06-performance.md)
