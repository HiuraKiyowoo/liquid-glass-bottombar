# 04 — Highlights & shadows

The shader makes the glass *refract*. The rim is what makes it look **solid**.
Skipping this is the most common reason a technically-correct refraction still
looks like a cheap translucent card.

Three separate things, drawn in this order:

```
1. Highlight      — specular rim, hugging the inside of the edge
2. (content)
3. InnerShadow    — darkening just inside the edge, on the shadowed side
4. Shadow         — soft drop shadow outside the silhouette
```

---

## 1. The specular rim (`Highlight`)

```kotlin
@Immutable
data class Highlight(
    val width: Dp = 0.5f.dp,
    val blurRadius: Dp = width / 2f,
    val alpha: Float = 1f,
    val style: HighlightStyle = HighlightStyle.Default,
)
```

Note the default **width is 0.5dp, not 1dp**. A hairline. On a 3x-density
screen that's 1.5 physical pixels — thick enough to read, thin enough to look
like a specular catch rather than a border.

### Three styles

| Style | What it looks like | Use for |
|---|---|---|
| `Default` | Directional. Brightest at `angle`, falls off around the rim. Blends with `BlendMode.Plus`. | Anything with an implied light source (default: 45°, top-left-ish) |
| `Ambient` | Uniform brightness all around. No direction. | Small elements, or when the light source is genuinely diffuse |
| `Plain` | No shader — a flat stroked outline | Fallback below API 33, and for the cheapest surfaces |

### Why `Default` is directional

The shader gets a `lightDir` uniform derived from `angle`:

```kotlin
val angleRad = angle * (PI / 180f).toFloat()
setFloatUniform("lightDir", cos(angleRad), sin(angleRad))
setFloatUniform("falloff", falloff)
```

The rim intensity is a function of `dot(normal, lightDir)` — same Lambert
math as any 3D renderer, applied to the 2D SDF normal. That's why a rim at
45° looks like light coming from the upper left, and why flipping the angle
makes the same pill look completely different.

`falloff` controls how fast the highlight decays from the lit side to the
dark side. `1.0` = smooth gradient. Above `2.0` = almost a single hotspot.

### `BlendMode.Plus`

The default blend is additive, not alpha. Additive highlights **never darken**
what's underneath — they only add light. That's physically correct for a
specular reflection and it's why the rim stays visible even over bright
content.

⚠️ Additive blending means a rim over pure white is invisible. If your
backdrop has white regions, either accept it (that's what real glass does) or
switch to `Ambient` with a normal blend.

### Tuning

```kotlin
// standard chrome
highlight = { Highlight.Default }

// nav-bar rim: thin, bright, directional (not a border)
highlight = {
    Highlight(
        width = 0.8.dp,
        style = HighlightStyle.Default(
            color = Color.White.copy(alpha = 0.30f),
            angle = 42.5f,
        ),
    )
}

// pressed puck — the rim only exists while pressed
highlight = { Highlight.Default.copy(alpha = pressProgress) }

// cheapest possible
highlight = { Highlight.Plain }

// no highlight at all (you're drawing your own border)
highlight = null
```

---

## 2. The inner shadow (`InnerShadow`)

```kotlin
data class InnerShadow(
    val radius: Dp = 12f.dp,
    val alpha: Float = 1f,
    ...
)
```

Darkens just inside the edge. This is the "thickness" cue: a slab of glass
traps some light at its edge, so the inside of the rim is slightly darker than
the middle.

Without it, glass looks like a decal. With it, it looks like it has a
cross-section.

The demo uses it **only on the pressed puck**, animated with pressure:

```kotlin
innerShadow = { InnerShadow(radius = 6.dp, alpha = 0.5f * pressProgress) }
```

That is deliberate — on the big bar it would add a heavy outline that fights
the rim. Use it on small, thick-feeling objects.

---

## 3. The drop shadow (`Shadow`)

```kotlin
@Immutable
data class Shadow(
    val radius: Dp = 24f.dp,
    val offset: DpOffset = DpOffset(0f.dp, radius / 6f),  // note the /6
    val color: Color = Color.Black.copy(alpha = 0.1f),
    val alpha: Float = 1f,
    val blendMode: BlendMode = DrawScope.DefaultBlendMode,
)
```

The default offset is `radius / 6` downward, not zero. A centred shadow reads
as a glow; a downward-biased one reads as an object sitting on a surface.

Alpha `0.1` is much lighter than typical Material elevation shadows (which
are 0.2–0.3). Glass should feel like it's floating a few millimetres above,
not mounted on a card.

For a floating bar:

```kotlin
shadow = { Shadow(radius = 28.dp, alpha = 0.28f) }
```

For a pressed puck, scale with pressure so it "sinks":

```kotlin
shadow = { Shadow(radius = 10.dp, alpha = 0.35f * pressProgress) }
```

---

## The full chrome stack

```kotlin
Box(
    Modifier
        .clip(shape)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                colorControls(saturation = 2f)
                blur(3.dp.toPx())
                lens(24.dp.toPx(), 28.dp.toPx())
            },
            highlight = {
                Highlight(
                    width = 0.8.dp,
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = 0.30f),
                        angle = 42.5f,
                    ),
                )
            },
            shadow      = { Shadow.Default },
            innerShadow = null,
            onDrawSurface = { drawRect(Color.White.copy(alpha = 0.15f)) },
        )
        // The dark rim is NOT an outline you draw yourself: it is two diagonal
        // gradients, black at the ends and clear in the middle, drawn after the
        // glass. Uniform strokes read as paint; this reads as thickness.
        .outerDarkRim(shape, 1.6.dp, 0.32f, angle = 42.5f),
)
```

Order inside `drawBackdrop` is fixed and correct — you don't need to think
about it. What you *do* control is which of the four you pass and how you
animate their alphas.

---

## Press-reactive lighting

The demo's `SelectionPuck` is the reference for this: all four lighting
elements scale with a single `pressProgress` 0→1.

| Element | Rest | Pressed |
|---|---|---|
| `lens` | absent (0 height) | full |
| `highlight.alpha` | 0.35 | 1.0 |
| `shadow.alpha` | 0 | 0.35 |
| `innerShadow.alpha` | 0 | 0.5 |
| surface tint | white 10% | black 6% |

The tint flip is the subtle part: at rest the puck is a *white* translucent
lozenge. As it's pressed, the white fades out and a slight *black* fades in,
so the lens — which is now doing the visual work — isn't washed out by the
tint. Without that flip, a pressed glass puck looks like a grey pill sitting
on glass.

---

## Light theme note

The rim stays white in both themes. On light backgrounds:

```kotlin
onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.06f)) }  // darker fill
highlight = { Highlight.Default.copy(alpha = 0.8f) }            // stronger rim
shadow = { Shadow(radius = 20.dp, alpha = 0.16f) }              // softer shadow
```

A dark fill plus a bright rim is exactly how frosted glass on a white table
looks. Reversing it (white fill, white rim) makes the surface vanish.

---

Next: [05 — Motion](05-motion.md)
