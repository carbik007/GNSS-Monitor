# GNSS Monitor 1.9.22 – Internal Surface Refresh Test

- versionName 1.9.22
- versionCode 58
- Internal Android Auto experiment only.
- Uses MapWithContentTemplate + host Surface for direct Canvas rendering.
- Surface telemetry redraw target: 500 ms.
- Adds androidx.car.app.MAP_TEMPLATES and androidx.car.app.ACCESS_SURFACE permissions.
- Keeps POI category and phone-GNSS fallback.
- Car Hardware speed/accelerometer/compass are still attempted when supported.
- Hosts below Car App API 7 use a safe ListTemplate fallback.

Purpose: determine whether direct Surface rendering bypasses the 7–10 second template refresh delay seen on the real head unit.
