# Project Earth

Project Earth is an Android living-world simulation centered on Kayanga, Tanzania.
It combines real-world geodesy, character creation, autonomous residents,
world simulation, a double-entry economy, and a jurisdiction-aware legal engine.

The app is built with Kotlin, Jetpack Compose, Android 24+, Firebase
Authentication, App Check, Firestore, and Firebase AI Logic.

## Features

- WGS84 geodetic coordinates, ECEF and local ENU conversions
- Native OpenGL ES 3D open world with real-world satellite tiles, perspective
  terrain, 3D characters, vehicles, aircraft, buildings, and NPCs
- Global place search and street/topographic/satellite ground-map layers
- Playable on-foot, car/motorbike, and aircraft modes at the player's current
  real-world map location
- Global test vehicles and roaming NPCs, with aircraft flight distance and bank
  telemetry
- Kayanga-centered local simulation data and Web Mercator tile projection
- Character profiles and appearance presets with neutral capability rules
- 12 seeded autonomous residents with memory and daily routines
- Double-entry TZS ledger with idempotent transactions
- World clock, weather, incidents, economy simulation, and aircraft movement
- Tanzania/Karagwe legal stages, witness observations, and appeals
- English and Swahili language support

The World screen provides Foot, Car, and Plane mode chips in a perspective 3D
scene. Satellite imagery is the default terrain texture. Car mode boards a
nearby vehicle or spawns one for testing; the NPC chip adds roaming characters
and test vehicles at the current location. Aircraft travel and map entities use
WGS84 coordinates globally. The global 3D terrain surface is textured with
real-world map tiles; detailed elevation remains modeled only around Kayanga.

## Requirements

- Android Studio with Android SDK 36
- JDK 17 or newer
- An Android emulator or physical device with API 24 or newer
- Firebase project access for authentication, App Check, AI, and Firestore features

The repository currently uses the Android Gradle Plugin 9.1.1 and Kotlin 2.4.21.

## Setup

1. Open the repository in Android Studio.
2. Install Android SDK Platform 36 and the relevant emulator or device tools.
3. Create `.env` from `.env.example` if local secret or signing values are needed.
   The template does not contain a client API key; Firebase AI Logic uses App
   Check attestation.
4. Place the Firebase project configuration in `app/google-services.json` for
   a Firebase-enabled build. This file is intentionally not committed.
5. Sync the Gradle project, select a device or emulator, and run the `app`
   configuration.

Release builds also require signing values in the environment:

```bash
export KEYSTORE_PATH=/absolute/path/to/upload-keystore.jks
export STORE_PASSWORD='...'
export KEY_PASSWORD='...'
```

The Gradle configuration uses the keystore alias `upload`.

Do not commit `.env`, keystores, passwords, or `google-services.json`.

## Build and test

Use the Gradle task through Android Studio or an installed Gradle distribution:

```bash
gradle test
gradle :app:assembleDebug
gradle :app:assembleRelease
```

The unit test suite covers geodesy, world simulation, residents, economy,
collision and routing, legal behavior, and aircraft movement.

Firebase emulator and Firestore rules tests use Node.js:

```bash
npm install --no-save firebase-tools @firebase/rules-unit-testing
npx firebase-tools emulators:start --only firestore
# In a second terminal
GCP_PROJECT=demo-no-project node --test firestore.test.js
```

Adjust paths and package installation if Firebase CLI or emulator components
are not already available locally.

## Project structure

```text
app/src/main/java/com/example/
  ai/          Firebase AI resident dialogue integration
  character/   Character profiles and appearance catalog
  core/        Shared strings and utilities
  data/        Authentication and repository services
  geo/         Geodesy, world map, and Kayanga dataset
  society/     Economy, ledger, jurisdiction, and legal systems
  simulation/  World clock and resident simulation
  ui/          Jetpack Compose screens and components
  viewmodel/   Application state and orchestration
```

The implementation roadmap and design constraints are in
`public/assets/aistudio/PROJECT-EARTH-ROADMAP_5483d307.md`.

## Legal and geographic information

The legal engine is a simulation approximation and is not legal advice.
Jurisdiction rules require external review before their labels can be changed.

Geographic data and third-party services remain subject to their own licenses
and attribution requirements. Product source code is proprietary; see
`LICENSE`.
