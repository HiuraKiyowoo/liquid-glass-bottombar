# snippets/

Copy-paste starting points. Each file is self-contained apart from the
vendored `backdrop/` engine — change the package and it compiles.

| File | Use when |
|---|---|
| [`GlassPill.kt`](GlassPill.kt) | You want **a glass surface**. Start here, always. |
| [`SelectionPuck.kt`](SelectionPuck.kt) | You want a glass element that only becomes glass **while pressed** (two-layer puck: body + refracted glyphs). |
| [`PressSwell.kt`](PressSwell.kt) | You want the **press physics** alone — springs, squash, sheen. |

> Long-press → lens + anchored context menu **is implemented in the demo app**
> (`GlassPress` hold timer, `GlassMenu`). The snippets above stay focused on
> the material and physics; the gesture wiring is walked through in
> [`docs/09-convx-longpress.md`](../docs/09-convx-longpress.md).

## The one rule

Effect order is load-bearing:

```kotlin
effects = {
    colorControls(saturation = 2f)   // 1. colour lift
    blur(...)                        // 2. frost  — spatial
    lens(...)                        // 3. refraction — geometric, MUST be last
}
```

Anything after `lens()` smears the warp away and the refraction vanishes.
This is the single most common mistake when porting.

## Which one do I copy?

```
Do I already have a Backdrop behind my content?
├── No  → docs/02-backdrop-capture.md, come back after
└── Yes → Is the surface static, or does it react to touch?
          ├── Static  → GlassPill.kt
          └── Touched → SelectionPuck.kt (+ PressSwell.kt for the physics)
```

## Known-good parameter sets

These are the reference nav bar's own numbers. The blur is *small* and the lens
is *large* — that ratio is the glass. Inverting it is the #1 reason a copy
looks like "just blur".

```kotlin
// Bar / chrome (56–68dp tall)     // Small puck / chip (40dp)
saturation = 2.0                  saturation = 1.6
blur       = 3.dp                 blur       = 8.dp (rest)
lensHeight = 24.dp                lensHeight = 10.dp
lensAmount = 28.dp                lensAmount = 14.dp
lift       = white 15%            lift       = white 10%
rim        = 0.8dp white 30%      rim        = 0.5dp, alpha × progress
corner     = 28.dp                corner     = Capsule

// Large panel / sheet            // Pressed state
blur       = 6.dp                 blur       = 8.dp × (1 − p)
lensHeight = 28.dp                lensHeight = 10.dp × p
lensAmount = 32.dp                lensAmount = 14.dp × p
corner     = 32.dp                dispersion = true (small surfaces only)
```

Dispersion costs 3 texture samples — only ever on a small, focused surface.
