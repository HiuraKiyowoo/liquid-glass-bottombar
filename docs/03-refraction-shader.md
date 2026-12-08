# 03 — Refraction shader

This is the heart of it. Everything else is presentation; this is the part
that makes the surface behave like a lens.

File: `backdrop/internal/Shaders.kt` (`RoundedRectRefractionShaderString`)

It is written in **AGSL** (`RuntimeShader`, Android 13 / API 33+). If you have
ever written GLSL, it will feel familiar — `half4 main(float2 coord)` instead
of `void main()`.

---

## The idea in one sentence

For every pixel inside the shape, look up the backdrop at a **slightly shifted
position**, where the shift grows as you approach the edge and always points
away from the centre. That's it. That's a lens.

```glsl
float2 refractedCoord = coord + d * grad;
return content.eval(refractedCoord);
```

`coord` is where we are drawing; `refractedCoord` is where we *sample*.
Bending the lookup instead of the geometry is what makes this cheap enough for
real-time use.

---

## Line by line

### Uniforms

```glsl
uniform shader content;      // the captured backdrop (the uniform shader child)
uniform float2 halfSize;     // half width/height of the surface
uniform float  minHalf;      // min(halfSize.x, halfSize.y), for clamping
uniform float2 offset;       // padding: converts coord space into surface space
uniform float4 cornerRadii;  // per-corner radius (TL, TR, BR, BL)
uniform float  refractionHeight;  // how deep the bend reaches, in px
uniform float  refractionAmount;  // peak displacement, in px
uniform float  depthEffect;       // 0/1 — add a spherical term
uniform int    circleMapMode;     // 0/1 — profile of the bend
```

Everything that can be computed once on the CPU is a uniform. The shader
should do only per-pixel work — AGSL runs on the GPU but the CPU still pays
for uniform uploads, and `halfSize` etc. never change during a frame.

### Early out

```glsl
float sd = sdRoundedRect(centeredCoord, halfSize, radius);
if (-sd >= refractionHeight) {
    return content.eval(coord);
}
```

`sdRoundedRect` returns a **signed distance**: negative inside, positive
outside, in pixels. `-sd` is therefore "distance inside the edge".

If we are deeper than `refractionHeight` from the edge, there is no
refraction — just pass the pixel through untouched. This is why the centre of
the glass stays crisp while only the rim bends. It also means the cost is
proportional to the perimeter, not the area.

### Normalise and clamp

```glsl
sd = min(sd, 0.0);
```

Outside the shape, treat the distance as 0 (maximum refraction). Pixels
outside the silhouette are masked by the clip anyway, but the neighbouring
film still gets sampled by the rim, so this keeps the boundary continuous.

### The lens profile

```glsl
float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;

float circleMap(float x) {
    if (circleMapMode == 1) return x * x;             // fast, parabolic
    return 1.0 - sqrt(1.0 - x * x);                   // true circle cross-section
}
```

`1.0 - -sd / refractionHeight` is a 0→1 ramp: 0 at the edge, 1 at
`refractionHeight` deep.

- `circleMapMode = 0` (default) uses `1 - sqrt(1 - x²)` — the profile of a
  real spherical lens. Displacement is strongest at the very edge and falls
  off with a rounded shoulder.
- `circleMapMode = 1` uses `x²` — a parabola. Visually almost identical,
  one `sqrt` cheaper. Use it on low-end targets or when animating a lot of
  surfaces.

An exponent above 2 (e.g. `x * x * x`) makes the bend hug the edge tightly —
good for thin chrome. Below 1 flattens it out — good for big panels.

### The gradient — which way to bend

```glsl
float gradRadius = min(radius * 1.5, minHalf);
float2 gradBase = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
```

`gradSdRoundedRect` returns the **normalised outward direction** of the SDF
gradient at that point. On a rounded rect it points:

- straight out on the flat sides
- diagonally out at the corners

Note `gradRadius = radius * 1.5`: the direction is computed as if the corners
were *more* rounded than they really are. Why? Because the true gradient
snaps abruptly where a flat side meets a corner arc, which produces a visible
seam in the refraction. Over-rounding the gradient shape smooths that
transition. This is a fudge, and it is a good one.

### Optional spherical term

```glsl
if (depthEffect > 0.5) {
    grad = normalize(gradBase + normalize(centeredCoord));
}
```

With `depthEffect`, the gradient is blended with the radial direction from
the centre, then re-normalised. Result: displacement also points outward from
the middle, giving a convex "dome" feel rather than a pure edge lens.

- `depthEffect = false` → flat slab of glass (most chrome)
- `depthEffect = true` → thick lens, button, or a sphere-ish puck

Compare with the demo's `SelectionPuck`: it uses `depthEffect = false` at rest
and relies on `chromaticAberration` for the pressed state.

### Sample

```glsl
float2 refractedCoord = coord + d * grad;
return content.eval(refractedCoord);
```

`+ d * grad` pushes the *sample* outward as we approach the edge, which makes
the content appear to **squeeze inward** — exactly how a convex lens behaves
when you look through it at an object behind.

The sign flip (`refractionAmount = -refractionAmount` in `Lens.kt`) is what
turns "magnify" into "minify"; flip it if your content looks inverted.

---

## Chromatic aberration

`RoundedRectRefractionWithDispersionShaderString` samples the backdrop three
times, at slightly different strengths, and keeps one channel from each:

```glsl
float2 dirR = coord + d * (1.0 + chromaticAberration * 0.02) * grad;
float2 dirG = coord + d * grad;
float2 dirB = coord + d * (1.0 - chromaticAberration * 0.02) * grad;

return half4(
    content.eval(dirR).r,
    content.eval(dirG).g,
    content.eval(dirB).b,
    content.eval(dirG).a,
);
```

Physically, real glass refracts red less than blue. The offset is tiny (2% at
full strength) but it is precisely the cue that reads as "thick glass" to the
eye.

Cost: **3× the texture samples**. Only enable it:

- on small surfaces (pucks, icons, chips)
- while pressed / hovered — where the eye is paying attention
- never on a full-width bar animating every frame

---

## Multi-shape variant

`MultiRefractionShaderString` refracts up to 8 rounded rects **in a single
pass** over one shared glass pool:

```glsl
uniform float4 rects[8];
uniform float4 radii[8];
uniform float4 lens[8];   // (refractionHeight, refractionAmount, depthEffect, unused)
uniform int    count;
```

Instead of one offscreen layer + one shader pass per surface (N passes), the
demo's tab bar packs all its pills into one. The per-pixel math is identical;
it just loops over `count` and picks whichever shape contains the pixel.

Use this when you have **several glass surfaces that move together** — a bar
with pills, a row of chips, a segmented control. Cost drops from N layers to 1.

---

## Writing your own shape

`sdRoundedRect`/`gradSdRoundedRect` are just the rounded-rect case. To support
another silhouette, provide:

1. `float sdX(float2 coord, ...)` — signed distance, negative inside
2. `float2 gradSdX(float2 coord, ...)` — normalised outward gradient

Everything downstream is shape-agnostic: the early-out, the `circleMap`
ramp, the `d * grad` displacement. A capsule, a squircle, or a blob is a
drop-in replacement.

For a squircle, use the superellipse distance with exponent 4 instead of 2 —
that's what iOS 26-adjacent "liquid" shapes actually are.

---

## Debugging the shader

| Symptom | Likely cause |
|---|---|
| Nothing bends | `refractionHeight` smaller than the blur radius — blur ate the warp |
| Hard ring artifact | `padding` too small; capture ran out before the sample |
| Seam on the flat sides | `gradRadius` not over-rounded |
| Whole surface warped | `refractionHeight` ≥ half the surface's smaller dimension |
| Inverted / inside-out | sign of `refractionAmount` |
| Colours fringed everywhere | `chromaticAberration` left on during animation |

Test with `backdropScale = 1f` and `circleMapMode = 0` first; optimise after
it looks right.

---

Next: [04 — Highlights & shadows](04-highlights-and-shadows.md)
