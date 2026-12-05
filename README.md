# Liquid Glass Bottom Bar (Android / Jetpack Compose)

Standalone demo of a **liquid-glass floating bottom bar**, ported from
[cosmictaserdev-creator/Convx](https://github.com/cosmictaserdev-creator/Convx).

The glass engine is the vendored [Kyant0/backdrop](https://github.com/Kyant0/backdrop)
(AndroidLiquidGlass catalog) under `app/src/main/java/com/example/liquidglass/backdrop/`
(Apache-2.0). It renders real backdrop refraction via `RenderEffect` + AGSL runtime
shaders: blur, vibrancy, lens refraction and a specular rim.

## What's in the demo
- Colour background + scrollable album cards (so refraction has something to bend).
- Floating glass **mini player** pill.
- Floating glass **bottom nav bar** with a draggable selection puck
  (`LiquidBottomTabs` / `LiquidBottomTab`).

## Build
CI: `.github/workflows/build.yml` builds the debug APK on push.
Local: `gradle :app:assembleDebug` (needs JDK 21 + Android SDK 37).

Toolchain: AGP 9.3.1, Kotlin compose plugin 2.4.20, Gradle 9.8.2,
compileSdk 37, targetSdk 36, minSdk 26.

Requires API 33+ for the full refraction/lens path; older devices fall back
to blur-only glass automatically.
