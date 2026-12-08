# Liquid Glass — Worked Examples (Android / Jetpack Compose)

A **learn-by-copy** reference for building real liquid-glass UI on Android.
Not a mock: the glass actually refracts whatever sits behind it, using AGSL
runtime shaders (`RenderEffect`) — blur, vibrancy, lens refraction and a
specular rim.

> This repo is the example/demo counterpart of
> [`liquid-glass-bottombar`](https://github.com/HiuraKiyowoo/liquid-glass-bottombar).
> That one is the app. This one is the **recipe book**: small, readable
> snippets + the reasoning, so a human or an AI agent can reproduce the effect
> from scratch.

![demo](docs/images/demo.gif) <!-- add when available -->

---

## TL;DR — the 12-line version

If you only read one thing, read this. A frosted, refracting pill over any
backdrop:

```kotlin
val shape = RoundedCornerShape(28.dp)
Box(
    Modifier
        // Dark hairline just OUTSIDE the lit rim (drawn behind, half outside).
        .outerRim(shape, 1.2.dp, Color.Black.copy(alpha = 0.20f))
        .drawBackdrop(
            backdrop = backdrop,          // what's behind — see 02
            shape = { shape },
            effects = {
                // Order is load-bearing: colour → blur → lens.
                colorControls(saturation = 2f)   // glass concentrates colour
                blur(3.dp.toPx())                // SMALL on purpose
                lens(24.dp.toPx(), 28.dp.toPx()) // the lens does the work
            },
            highlight = {                        // directional specular
                Highlight(
                    width = 0.8.dp,
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = 0.30f),
                        angle = 42.5f,
                    ),
                )
            },
            shadow = { Shadow.Default },         // floats, not mounted
            onDrawSurface = { drawRect(Color.White.copy(alpha = 0.15f)) },
        ),
)
```

That is the entire trick. Everything else in this repo is detail: where the
backdrop comes from, how to animate it, how to keep it at 60/120 fps, and
what breaks on old devices.

---

## Why "liquid glass" is not just `Modifier.blur`

`Modifier.blur` blurs the **composable's own content**. Glass needs the
opposite: it must sample **what is rendered behind it**, in its own shape, and
then bend that sample at the rim so the edge behaves like a thick lens.

Three things have to line up:

| Layer | What it does | Where |
|---|---|---|
| **Backdrop** | Captures the pixels behind the surface | `backdrop/` |
| **Effects** | Transforms those pixels (blur, lens, vibrancy) | `backdrop/effects/` |
| **Chrome** | Rim highlight, shadow, inner shadow, tint | `backdrop/highlight/`, `shadow/` |

Miss any one and it reads as a flat translucent rectangle.

---

## Read in this order

| # | Doc | What you get |
|---|---|---|
| 01 | [The glass recipe](docs/01-the-glass-recipe.md) | Layer-by-layer anatomy + the minimal pipeline |
| 02 | [Backdrop capture](docs/02-backdrop-capture.md) | Getting "what's behind" into a shader |
| 03 | [Refraction shader](docs/03-refraction-shader.md) | SDF, edge gradient, the AGSL that bends light |
| 04 | [Highlights & shadows](docs/04-highlights-and-shadows.md) | The rim that sells the illusion |
| 05 | [Motion](docs/05-motion.md) | Folding bar, press-swell puck, spring tokens |
| 06 | [Performance](docs/06-performance.md) | `backdropScale`, freezing, pooling, budgets |
| 07 | [Pitfalls](docs/07-pitfalls.md) | Every bug we hit, and its fix |
| 08 | [Porting checklist](docs/08-porting-checklist.md) | Copy this into a new app, step by step |
| 09 | [Convx: long-press](docs/09-convx-longpress.md) | How a glass tab bar does hold → lens → anchored menu |
| 10 | [Convx: material parity](docs/10-convx-material-parity.md) | Full nav-bar trace + why a copy looks like "just blur" |

Copy-paste starting points live in [`snippets/`](snippets/):

- `GlassPill.kt` — the canonical frosted pill
- `SelectionPuck.kt` — press-reactive lens that appears only under the finger
- `PressSwell.kt` — the entire press physics in ~30 lines

---

## The working app

The full implementation lives in `app/`, and it is deliberately split so each
concern is isolated:

```
app/src/main/java/com/example/liquidglass/
├── MainActivity.kt         # demo host: list + backdrop content
├── GlassChrome.kt          # folding bottom chrome (the showcase)
├── GlassMotion.kt          # press/drag physics
└── backdrop/
    ├── Backdrop.kt         # "what's behind" interface
    ├── DrawBackdropModifier.kt   # drawBackdrop(...) / drawPlainBackdrop(...)
    ├── effects/            # blur(), lens(), vibrancy()
    ├── highlight/          # specular rim
    ├── shadow/             # outer + inner shadow
    ├── internal/Shaders.kt # the AGSL sources
    └── backdrops/          # Layer / Canvas / Combined / Frozen captures
```

`backdrop/` is a vendored copy of
[Kyant0/backdrop](https://github.com/Kyant0/backdrop) v2.0.0
(Apache-2.0), patched to add a backdrop resolution scale and merged into a
single Android source set. Keeping it vendored means the shader sources are
**readable next to the app** — which is the whole point of this repo.

---

## Requirements

- **compileSdk 37**, `minSdk 26`
- **API 33+** for the real thing (AGSL runtime shaders). Below 33 the engine
  degrades to blur-only — it still looks fine, it just stops refracting.
- Jetpack Compose 1.12.x, AGP 9.x, Kotlin 2.4.x
- JDK 21

```bash
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

CI builds the debug APK on every push (`.github/workflows/build.yml`).

---

## License

- This repo's own code: **MIT** — copy it, ship it.
- `app/src/main/java/com/example/liquidglass/backdrop/**`: **Apache-2.0**,
  vendored from Kyant0/backdrop. Keep the headers.
- Behaviour ports (folding chrome, puck physics) credit
  [Convx](https://github.com/cosmictaserdev-creator/Convx).

---

## Using this with an AI agent

Paste this into the agent's context:

```
Read docs/01-the-glass-recipe.md and docs/08-porting-checklist.md from
the liquid-glass-examples repo (HiuraKiyowoo/liquid-glass-examples), then
copy snippets/GlassPill.kt and adapt it to my backdrop. Keep the effect
chain order: vibrancy → blur → lens. Do not use Modifier.blur.
```

The docs are written so the *reasons* are explicit — an agent that
understands why `lens()` goes last will not accidentally hoist it.
