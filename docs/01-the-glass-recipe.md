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
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                colorControls(saturation = 2f)   // 1. lift colour
                blur(3.dp.toPx())                // 2. frost — small!
                lens(24.dp.toPx(), 28.dp.toPx()) // 3. bend the surface
            },
            highlight = {                        // 4. rim (directional)
                Highlight(
                    width = 0.8.dp,
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = 0.30f),
                        angle = 42.5f,
                    ),
                )
            },
            shadow = { Shadow.Default },
            onDrawSurface = {                    // 5. tint
                drawRect(Color.White.copy(alpha = 0.15f))
            },
        )
        // 6. dark rim AFTER the glass, half outside the bounds.
        .outerDarkRim(shape, 1.6.dp, 0.32f, angle = 42.5f),
)
```

Five lines of substance. The rest of this repo explains each one.

> **The two numbers people get wrong** are the blur and the rim. `blur(18dp)`
> plus `.border(1.dp, white)` is the classic "frosted slab" recipe: the blur
> destroys the detail the lens is meant to bend, and the uniform border reads
> as a painted stroke. Small blur + a *gradient* rim + a broad lens is the
> difference between "blur" and "glass". Full comparison in
> [10 — Convx material parity](10-convx-material-parity.md).

---

## Why the order is `colour → blur → lens`

(`vibrancy()` and `colorControls(saturation = …)` occupy the same stage —
`vibrancy()` is just the presets' name for `saturation = 1 + 0.5 × vibrancy`.
Use whichever you need; both must come first.)

`effects` is not a list of independent operations — it **builds a chain**.
Each call wraps the previous `RenderEffect`, so the last call is applied
outermost:

```
lens( blur( colorControls( backdrop ) ) )
```

Consequences:

| If you swap | What breaks |
|---|---|
| `blur` before the colour lift | The lift lands on already-blurred pixels — the boost is applied to fewer distinct colours, so the result looks flat. |
| `lens` before `blur` | **Fatal.** The lens bends pixels, then blur smears the bend away. The refraction disappears entirely. |
| `lens` before `vibrancy` | Vibrancy re-saturates the displaced samples, which is harmless, but you lose the ability to tune "how much colour survives refraction". |

Rule of thumb: **spatial effects (blur) first, geometric effects (lens) last.**

---

## Sizing the numbers

These are the values the reference nav bar actually ships with, and the ones
this repo uses. Note how *small* the blur is and how *large* the lens is —
that ratio is the whole look:

| Parameter | Value | Notes |
|---|---|---|
| saturation | `2.0` | `colorControls(saturation = 2f)`. Glass concentrates colour; blur alone greys it out. |
| `blur` radius | `3.dp` | Yes, three. The lens does the visual work; a big blur destroys what there is to bend. Use `4–8dp` only for small pucks. |
| `refractionHeight` | `0.60 × 48dp ≈ 24–29dp` | How deep the bending reaches. **Much** larger than the blur. |
| `refractionAmount` | `0.69 × 48dp ≈ 28–33dp` | Peak displacement. |
| surface lift | `white @ 0.15` | Over the blurred sample. Not an opaque fill — that would hide the lens. |
| rim | `0.8dp, white @ 0.30, 42.5°` | A **directional gradient**, not a uniform border. |
| outer rim | `1.6dp, black @ 0.32, two diagonal axes` | Black at the ends, clear in the middle: it swells and thins around the shape. A flat stroke reads as paint. |
| shadow | `Shadow.Default` | Wide + soft. Glass floats, it is not mounted. |
| corner radius | `20–32.dp` | Must match the lens shape exactly, or the shader samples outside the silhouette. |

Two anti-patterns worth naming, because they are what most copies ship:

- **`blur(18dp)` + `.border(1.dp, white)`** → frosted plastic with a painted
  edge. This is the "kek blur doang" look.
- **Lens smaller than the blur** → the blur eats the bend, leaving a smudge.

On a small surface (a 40dp circle), scale everything down by ~0.5 — a 24dp
refraction on a 40dp puck is a fish-eye. The demo puck uses `10dp / 14dp` and
`8dp` of blur at rest.

---

## Light vs dark

Liquid glass is **not** theme-agnostic, but it is not two implementations
either — only the tint and rim flip:

```kotlin
// dark theme
val lift   = Color.White.copy(alpha = 0.15f)   // over the blurred sample
val rim    = Color.White.copy(alpha = 0.30f)

// light theme
val lift   = Color.White.copy(alpha = 0.40f)   // white too — light glass is milkier
val rim    = Color.White.copy(alpha = 0.40f)   // still white — glass rims catch light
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
