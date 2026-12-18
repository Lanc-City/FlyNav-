# RazorNav (Android)

RazorNav is a free, open-source sat nav Android application made for driving, built with Kotlin and Jetpack Compose / Compose Multiplatform + MapLibre.

## Features

- **Search & Place Pages**: Suggestions as you type, category chips, ratings, opening hours, photos, Street View, saved places, home/work/parked car shortcuts, and Smart search (natural-language filter rules). Falls back to OpenStreetMap / Photon when Google is unavailable or disabled.
- **Directions & Turn-by-Turn**: Driving, cycling, walking, and public transit (via Transitous), with live traffic times, alternative routes, avoid highways/tolls, avoid road taps, rerouting, arrival estimates, speed limits, lane arrows, roundabout diagrams, and background foreground-service tracking.
- **Cameras, Waze & Clean Air**: Speed, red-light, and ALPR cameras from OpenStreetMap and Waze, live Waze road reports, average speed checks, clean air zone alerts, and live road cameras.
- **Offline Maps & Backup**: Download offline map areas and camera data for signal-free viewing, plus local JSON backup/restore and Google Maps starred place import.
- **Android Auto**: Dedicated Android Auto navigation service (`RazorNavCarService`) with virtual display map rendering and turn cards.

## Project Structure

- `core/` — Pure Kotlin engine for search, routing, turn-by-turn navigation, cameras, Waze, and transit (`./gradlew :core:jvmTest`).
- `shared/` — Compose Multiplatform UI, MapLibre map rendering, Android location/voice/offline services, and Android Auto integration.
- `app/` — Android application shell (`MainActivity`, `RazorNavApp`, manifest, launcher shortcuts, and resources) (`./gradlew :app:assembleDebug`).

## License

See [LICENSE](LICENSE) (GPL-3.0).
