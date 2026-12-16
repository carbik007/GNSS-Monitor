GNSS Monitor 1.9.16 – Compact Dashboard
versionCode 52

Android Auto:
- 6 short tiles: RYCHLOST / MAX / ZRYCHLENÍ / VÝŠKA / SATELITY / SMĚR
- MAX has its own tile; tap MAX tile to reset it to current speed
- removed PŘESNOST and G/UI diagnostics from main dashboard
- acceleration shortened to a single numeric value
- icons retained using Android Auto IMAGE_TYPE_ICON (host controls their final rendered size)
- keeps 1 s invalidate request logic; actual rendering cadence remains controlled by Android Auto host

Build:
- Gradle 9.3.1
- versionName 1.9.16 / versionCode 52
- compile/target SDK 36
