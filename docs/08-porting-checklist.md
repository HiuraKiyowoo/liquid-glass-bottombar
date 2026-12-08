# 08 — Porting checklist

Copy this into a new app. Follow it in order; each step is independently
verifiable, so when something breaks you know which step did it.

---

## Step 0 — Environment

```kotlin
android {
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
```

Compose 1.12.x or newer. AGP 9.x. JDK 21 to build.

**Verify:** a plain `Text` composable renders.

---

## Step 1 — Vendor the glass engine

Copy the whole `backdrop/` package into your app:

```
app/src/main/java/<yourpkg>/backdrop/
```

Keep every `Copyright ... Apache License 2.0` header. Do **not** depend on the
published AAR — see [07 — Pitfalls](07-pitfalls.md) for why.

**Verify:** it compiles. No Compose version conflicts.

---

## Step 2 — Get a backdrop behind something

```kotlin
val backdrop = rememberLayerBackdrop()

Box(Modifier.fillMaxSize()) {
    YourContent(Modifier.drawWithLayerBackdrop(backdrop))
    // glass goes here later
}
```

**Verify:** add a temporary semi-transparent `Box` over the content. You
should see the content through it. If not, the backdrop wiring is wrong —
fix this before touching effects.

---

## Step 3 — First glass, plain

```kotlin
Box(
    Modifier
        .padding(24.dp)
        .size(200.dp, 72.dp)
        .clip(RoundedCornerShape(28.dp))
        .drawBackdrop(
            backdrop = backdrop,
            shape = { RoundedCornerShape(28.dp) },
            effects = { blur(3.dp.toPx()) },
            onDrawSurface = { drawRect(Color.White.copy(alpha = 0.10f)) },
        )
)
```

**Verify:** you see a blurred, tinted panel with the content visible through
it. This is frosted glass. No refraction yet — that's correct.

---

## Step 4 — Add the lens

```kotlin
effects = {
    colorControls(saturation = 2f)       // colour first
    blur(3.dp.toPx())                    // small, on purpose
    lens(24.dp.toPx(), 28.dp.toPx())     // last, always
}
```

**Verify:** the edges now bend. Put high-detail content (a photo, a poster
grid) behind it — on flat colour you will see nothing.

Tune:

- `refractionHeight` ≈ 0.6 × 48dp, scaled to your row height
- `refractionAmount` ≈ 0.69 × 48dp
- must be **much greater than** the blur radius; if blur ≈ lens you get a
  soft smear instead of a bend

---

## Step 5 — Add the rim

```kotlin
.drawBackdrop(
    ...,
    highlight = { Highlight.Default },              // 0.5dp directional specular
    shadow    = { Shadow(radius = 24.dp, alpha = 0.22f) },
)
```

**Verify:** the surface now reads as solid. Remove the highlight and watch it
deflate — that's how you know it's working.

Optional: `innerShadow = { InnerShadow(radius = 6.dp, alpha = 0.4f) }` for
thick/pressed states only.

---

## Step 6 — Match the clip shape exactly

The shape passed to `drawBackdrop` **must** be the same as the `clip` shape:

```kotlin
val shape = RoundedCornerShape(28.dp)      // hoist it
Modifier
    .clip(shape)
    .drawBackdrop(shape = { shape }, ...)
```

If they differ, the shader samples outside the silhouette and you get a
fringe.

**Verify:** no hard edge at the corners.

---

## Step 7 — Interactivity

If the surface reacts to touch:

```kotlin
effects = {
    val p = pressProgress            // 0..1
    if (p > 0.01f) {
        vibrancy()
        blur(8.dp.toPx() * (1f - p))                    // frost out
        lens(
            refractionHeight = 10.dp.toPx() * p,        // lens in
            refractionAmount = 14.dp.toPx() * p,
            chromaticAberration = true,
        )
    }
}
```

Lens height scales with pressure → **zero shader cost at rest**. The blur
crossfade is what makes the press read as focus, not just deformation.

**Verify:** idle surface uses no GPU; pressed surface refracts.

---

## Step 8 — Performance pass

- [ ] `backdropScale = 0.5f`, then lower until the lens edge degrades
- [ ] `frozen = { isAnimating }` on every animating glass surface
- [ ] `chromaticAberration` only on small surfaces
- [ ] `drawPlainBackdrop` + `border` for constantly-animating chrome
- [ ] `poolLens` if you have several surfaces sharing one backdrop
- [ ] `remember { }` around the backdrop

**Verify:** scroll a list with glass on top. No red bars in GPU profiler.

---

## Step 9 — Degradation

Confirm on API 30 and API 33 devices/emulators:

| API | Expected |
|---|---|
| 33+ | Full refraction |
| 31–32 | Blur + tint, no lens |
| ≤30 | Tint only |

The engine handles this internally. Your only job is to **always draw a
tint** in `onDrawSurface` — never rely on the shader for the fill.

---

## Step 10 — Motion (if applicable)

- One `Animatable` per property, own spring spec
- `snapTo` while following a finger, `animateTo` on release
- One gesture detector for tap + drag, `PointerEventPass.Initial`,
  non-consuming
- Guard `animateTo` against re-targeting the same value
- Never re-parent the glass mid-animation — drive layout from one `lerp`
  progress value

---

## Files to copy

| File | Required? |
|---|---|
| `backdrop/Backdrop.kt` | ✅ core |
| `backdrop/DrawBackdropModifier.kt` | ✅ core |
| `backdrop/BackdropEffectScope.kt` | ✅ core |
| `backdrop/RuntimeShader.kt`, `RuntimeShaderCache.kt` | ✅ core |
| `backdrop/Platform.kt` | ✅ core |
| `backdrop/internal/Shaders.kt` | ✅ the AGSL |
| `backdrop/effects/*` | ✅ blur, lens, vibrancy |
| `backdrop/backdrops/*` | ✅ at least `LayerBackdrop` |
| `backdrop/highlight/*`, `shadow/*` | ⬜ strongly recommended |
| `backdrop/GlassPool.kt` | ⬜ only for multi-surface |
| `GlassChrome.kt`, `GlassMotion.kt` | ⬜ reference implementation |

---

## Minimal smoke test

Paste this into a fresh activity to prove the whole pipeline works:

```kotlin
@Composable
fun GlassSmokeTest() {
    val backdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(28.dp)

    Box(Modifier.fillMaxSize()) {
        // detail-rich backdrop
        Canvas(Modifier.fillMaxSize().drawWithLayerBackdrop(backdrop)) {
            for (i in 0 until 40) {
                drawCircle(
                    color = Color.hsv((i * 9f) % 360f, 0.7f, 0.9f),
                    radius = size.minDimension * 0.12f,
                    center = Offset(
                        x = (i % 8) * size.width / 8f + size.width / 16f,
                        y = (i / 8) * size.height / 5f + size.height / 10f,
                    ),
                )
            }
        }

        Box(
            Modifier
                .align(Alignment.Center)
                .size(240.dp, 88.dp)
                .clip(shape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        colorControls(saturation = 2f)
                        blur(3.dp.toPx())
                        lens(24.dp.toPx(), 28.dp.toPx())
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default },
                    onDrawSurface = { drawRect(Color.White.copy(alpha = 0.15f)) },
                ),
        )
    }
}
```

If the coloured circles are visibly bent at the pill's edges, you're done.

---

## For AI agents

When asked to "add liquid glass" to a screen:

1. Read `docs/01-the-glass-recipe.md` and this file.
2. Copy `snippets/GlassPill.kt` — do not write the effect chain from memory.
3. **Never** use `Modifier.blur` as a substitute; it blurs own content, not
   the backdrop.
4. Preserve the effect order: `vibrancy()` → `blur()` → `lens()`.
5. `lens()` must be last. Anything after it will smear the warp.
6. The `shape` lambda and the `clip` must be the same shape.
7. Always pass `onDrawSurface` with a tint — text needs contrast.
8. Gate dispersion (`chromaticAberration`) behind a small-surface or pressed
   condition.
9. If the target is a list that scrolls, set `frozen` and `backdropScale`.

Failure modes to watch for in generated code:

- `lens()` before `blur()` → refraction disappears
- missing `onDrawSurface` → unreadable text
- `clip` shape ≠ `shape` lambda → fringed corners
- new `LayerBackdrop` inside a composable body → re-capture every frame
