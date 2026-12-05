# Liquid Glass Bottom Bar (Android / Jetpack Compose)

Anime-app demo of a **folding liquid-glass bottom chrome**, ported in behaviour
from [cosmictaserdev-creator/Convx](https://github.com/cosmictaserdev-creator/Convx)
(`FoldingTabBar` + `FoldGeometry` + `AppFloatingNavBar`).

The glass engine is the vendored [Kyant0/backdrop](https://github.com/Kyant0/backdrop)
(AndroidLiquidGlass catalog) under `app/src/main/java/com/example/liquidglass/backdrop/`
(Apache-2.0). It renders real backdrop refraction via `RenderEffect` + AGSL runtime
shaders: blur, vibrancy, lens refraction and a specular rim.

## The chrome (`GlassChrome.kt`)
One fold value drives everything, so nothing changes parent mid-animation:

- **Expanded** (at top of list): now-playing pill above, full 4-tab bar below.
- **Collapsed** (scrolled down): tab bar shrinks to the selected tab circle and the
  now-playing pill slides in beside it — one row.
- Tapping the collapsed circle scrolls the list to top, expanding the chrome again.

Reuse by calling `LiquidGlassChrome(backdrop, tabs, selectedIndex, onSelect, ...)`
and marking your scrolling content with `Modifier.layerBackdrop(backdrop)`.

## What's in the demo
- Colour background + anime posters/episode list (so refraction has something to bend).
- Folding glass now-playing pill + glass bottom nav with 4 tabs.


## Build
CI: `.github/workflows/build.yml` builds the debug APK on push.
Local: `gradle :app:assembleDebug` (needs JDK 21 + Android SDK 37).

Toolchain: AGP 9.3.1, Kotlin compose plugin 2.4.20, Gradle 9.8.2,
compileSdk 37, targetSdk 36, minSdk 26.

Requires API 33+ for the full refraction/lens path; older devices fall back
to blur-only glass automatically.
