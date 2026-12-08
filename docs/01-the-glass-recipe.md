# 01 — The glass recipe

The layer-by-layer anatomy of a liquid-glass surface, and the minimal
pipeline that produces it.

---

## Anatomy

Think of a physical glass pill sitting on top of your UI. From bottom to top:

```
        ┌─────────────────────────────┐  ← 4. specular rim (highlight)
        │ ░░░░░░░░░░░░░░░░░░░░░░░░░░░ │  ← 3. tint (onDrawSurface)
        │ ░░  blurred + bent copy  ░░ │  ← 2. effects: vibrancy → blur → lens
        │ ░░░░░░░░░░░░░░░░░░░░░░░░░░░ │
        └─────────────────────────────┘
             ↑ 1. backdrop: pixels behind, masked to the shape
```

1. **Backdrop** — a snapshot of the pixels behind the surface. This is the
   part everyone forgets. Without it there is nothing to refract.
2. **Effects** — an ordered chain applied to that snapshot. Order matters;
   see below.
3. **Tint** — a translucent fill drawn *over* the processed backdrop. It is
   what gives the glass its "milky" body and keeps text readable.
4. **Rim** — a specular highlight hugging the shape's edge, plus an outer
   shadow and an inner shadow. These are pure lighting cues, no sampling.

The illusion dies the moment any of the four is missing:

- No backdrop → flat translucent box.
- No lens → frosted glass, not *liquid* glass.
- No rim → the surface floats, doesn't feel solid.
- No tint → text becomes unreadable on busy backdrops.

---

## The minimal pipeline

```kotlin
Box(
    Modifier
        .clip(shape)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()                 // 1. lift colour
                blur(18f.dp.toPx())        // 2. frost
                lens(                      // 3. bend the rim
                    refractionHeight = 20f.dp.toPx(),
                    refractionAmount = 18f.dp.toPx(),
                )
            },
            onDrawSurface = {              // 4. tint
                drawRect(Color.White.copy(alpha = 0.10f))
            },
        )
        .border(1.dp, Color.White.copy(alpha = 0.24f), shape), // 5. rim
)
```

Five lines of substance. The rest of this repo explains each one.

---

## Why the order is `vibrancy → blur → lens`

`effects` is not a list of independent operations — it **builds a chain**.
Each call wraps the previous `RenderEffect`, so the last call is applied
outermost:

```
lens( blur( vibrancy( backdrop ) ) )
```

Consequences:

| If you swap | What breaks |
|---|---|
| `blur` before `vibrancy` | Vibrancy sharpens already-blurred pixels — fine, but it costs more and the contrast lift is applied to fewer distinct colours, so the result looks flat. |
| `lens` before `blur` | **Fatal.** The lens bends pixels, then blur smears the bend away. The refraction disappears entirely. |
| `lens` before `vibrancy` | Vibrancy re-saturates the displaced samples, which is harmless, but you lose the ability to tune "how much colour survives refraction". |

Rule of thumb: **spatial effects (blur) first, geometric effects (lens) last.**

---

## Sizing the numbers

These are the values that survived a lot of tuning in the demo app:

| Parameter | Typical | Notes |
|---|---|---|
| `blur` radius | `16–22.dp` | Below ~12 the frost looks dirty; above ~28 it reads as opaque. |
| `refractionHeight` | `18–22.dp` | How deep into the pill the bending reaches. Should be ≥ blur radius to stay visible. |
| `refractionAmount` | `16–20.dp` | Peak displacement. Above ~24 the rim starts to smear. |
| tint alpha | `0.08–0.14` | White on dark themes, black on light. |
| rim alpha | `0.20–0.30` | Hairline, `1.dp`. |
| corner radius | `20–32.dp` | Must match the `clip` shape exactly, or the shader samples outside the silhouette. |

On a small surface (a 40dp circle), scale everything down by ~0.5 — a 20dp
refraction on a 40dp puck is a fish-eye.

---

## Light vs dark

Liquid glass is **not** theme-agnostic, but it is not two implementations
either — only the tint and rim flip:

```kotlin
// dark theme
val fill   = Color.White.copy(alpha = 0.10f)
val stroke = Color.White.copy(alpha = 0.24f)

// light theme
val fill   = Color.Black.copy(alpha = 0.06f)
val stroke = Color.White.copy(alpha = 0.55f)   // still white — glass rims catch light
```

The rim stays white in both. That's what sells "there is a physical edge
here catching a light source above."

---

## What to put behind it

The effect is only as good as its backdrop. Best cases, in order:

1. **Photographic content** — posters, cover art, video frames. High
   frequency detail makes refraction obvious.
2. **Colour gradients** — cheap and always available; the lens warp shows up
   as a clean bulge.
3. **Flat colour** — worst case. Refraction of a uniform field is invisible;
   only the rim and tint remain. If your app is mostly flat, add a subtle
   gradient or noise layer behind the glass or it will look like a plain
   card.

The demo app deliberately puts anime posters and a scrolling list behind the
chrome for exactly this reason.

---

Next: [02 — Backdrop capture](02-backdrop-capture.md)
