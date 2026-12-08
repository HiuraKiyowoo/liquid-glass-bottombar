# snippets/

Copy-paste starting points. Each file is self-contained apart from the
vendored `backdrop/` engine — change the package and it compiles.

| File | Use when |
|---|---|
| [`GlassPill.kt`](GlassPill.kt) | You want **a glass surface**. Start here, always. |
| [`SelectionPuck.kt`](SelectionPuck.kt) | You want a glass element that only becomes glass **while pressed**. |
| [`PressSwell.kt`](PressSwell.kt) | You want the **press physics** alone — springs, squash, sheen. |

> Long-press → lens + anchored context menu is **not implemented here yet**.
> For how Convx does it (and how to port it), see
> [`docs/09-convx-longpress.md`](../docs/09-convx-longpress.md).

## The one rule

Effect order is load-bearing:

```kotlin
effects = {
    vibrancy()   // 1. colour lift
    blur(...)    // 2. frost  — spatial
    lens(...)    // 3. refraction — geometric, MUST be last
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

```kotlin
// Standard chrome / bar          // Small puck / chip (40dp)
blur       = 18.dp                blur       = 10.dp
lensHeight = 20.dp                lensHeight = 8.dp
lensAmount = 18.dp                lensAmount = 10.dp
corner     = 28.dp                corner     = Capsule

// Large panel / sheet            // Pressed state
blur       = 22.dp                lensHeight = 12.dp * progress
lensHeight = 24.dp                lensAmount = 16.dp * progress
lensAmount = 20.dp                dispersion = true (small surfaces only)
corner     = 32.dp
```
