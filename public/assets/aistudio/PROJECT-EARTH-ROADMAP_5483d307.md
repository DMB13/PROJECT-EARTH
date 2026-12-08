# PROJECT EARTH: Implementation Roadmap

Living Planet Simulation. Todo list toward full implementation of Spec v1.0.
Roadmap version 2.0. Updated 2026-11-24.

## How to use this file

- Status marks: `[ ]` todo, `[~]` in progress, `[x]` done, `[!]` blocked by a gate (Part D).
- Task IDs read `phase.group.number`, for example `3.4.2`. Refer to tasks by ID.
- `§` points to a section of Spec v1.0.
- Effort sizes (S, M, L, XL, XXL) are relative, not a schedule.
- Part A is fixed. Everything else may change when we learn something. Every change is recorded in Part I.

Contents: A Fixed goals | B Status and queue | C Decisions | D Gates | E Dependency map | Phases 0 to 8 | F Cross-cutting tracks | G KPI tracker | H Risk register | I Change log

---

## Part A. Fixed goals

These come from the spec. The plan can change around them. They do not change.

### A1. Vision and principles (§2)

A living digital Earth where every player creates an identity, chooses a direction, and meets a world that responds to their actions.

Principles: freedom of choice, real-world geography, persistent existence, autonomous society, realistic consequences, universal accessibility, emergent gameplay.

### A2. MVP acceptance criteria (§7.3)

| # | Criterion | Delivered in |
|---|-----------|--------------|
| 1 | Launch the application | Phases 1, 2 |
| 2 | Create a customised character | Phase 2 |
| 3 | Establish a character profile | Phase 2 |
| 4 | Select a geographical starting location | Phase 2 |
| 5 | Enter a real-world geographic environment | Phase 3 |
| 6 | Move and interact with the environment | Phase 3 |
| 7 | Several autonomous AI residents operate independently | Phase 4 |
| 8 | Residents decide and retain relevant memories | Phase 4 |
| 9 | Basic economic interactions occur | Phase 5 |
| 10 | An incident is observed, reported and investigated | Phase 5 |
| 11 | Legal status and consequences are represented | Phase 5 |
| 12 | Character and world records persist after closing | Phases 2, 3, 5 (verified in 5, 6) |

### A3. Kayanga prototype contents (§14)

1. Geographically accurate test area: Phase 1
2. Basic roads and geographic features: Phase 1
3. Controllable human character: Phase 3
4. Character creation interface: Phase 2
5. Persistent character profile: Phase 2
6. Small population of AI residents: Phase 4
7. Basic movement and environmental interaction: Phase 3
8. Simple employment and economic model: Phase 5
9. Basic witness and legal investigation: Phase 5
10. Persistent simulation records: Phases 3 to 5

### A4. Hard rules (enforced by tests, not only by documents)

- Server-authoritative: clients send intents, the server decides (§8.5, §10).
- AI residents and players change money, ownership and legal outcomes only through validated services (§8.5).
- Visual geometry is not simulation geometry: a rendered building is not automatically enterable (§8.4).
- Fictional identities only. No real identity documents (§5.3).
- Appearance, gender, nationality and background never determine abilities or social value (§5.3).
- Birthplace, nationality and starting location are independent (§5.4).
- No compulsory missions or storyline. Optional hints only (§5.5).
- The same law applies to players and AI. Suspicion is not guilt (§5.8).
- Legal content is versioned and reviewed (§5.8).
- Google content is used only within its licence and technical terms, never bulk-extracted (§5.1).
- Simulated institutions and characters are clearly fictional. No private real individuals (§10).

---

## Part B. Status and queue

Done:

- [x] Spec v1.0 written.
- [x] Globe prototype `project-earth-globe.html`: Cesium globe, OpenStreetMap imagery, fly-to (Earth, Tanzania, Kayanga), click-to-read coordinates.
- [x] Roadmap v2.0 (this file).

Development environment assumed: Debian 13 with Python and Ollama, on a low-spec machine (4 GB RAM, dual-core i3, HDD, no discrete GPU). Offline resilience and cost-efficiency are standing constraints.

Queue, in order:

1. `0.1.1` to `0.1.5`: repository, remote, README, move the globe prototype in.
2. `0.2.1` to `0.2.3`: Python environment, PostgreSQL and PostGIS via apt, make targets.
3. `1.1.2`: verify Kayanga's coordinates and correct the fly-to.
4. `1.1.3`: split the globe into modules and vendor the Cesium build.
5. `1.2.1` to `1.2.5`: coordinate module with tests.
6. `1.3.1` to `1.3.4`: OSM to PostGIS pipeline for the Kayanga test box.
7. `1.4.1`, `1.4.2`: terrain delivery spike, then terrain tiles for the box.
8. `1.5.1`, `1.5.2`: roads and buildings on the terrain.
9. `1.6.2`: offline region pack.
10. `1.8.1` to `1.8.3`: benchmarks, demo, tag v0.1.

---

## Part C. Decisions

All decisions are made. Each lists what would reopen it.

- **D1. Two clients, one backend.** A CesiumJS web client comes first because it runs on the current machine and on Android browsers. Unreal Engine 5 with Cesium for Unreal is the second client, started when gate G1 opens. Both use one versioned protocol, and the backend never depends on a client. Reopen if: WebGL performance blocks character-scale views on target phones.
- **D2. Modular monolith first.** Python (FastAPI) backend, modules matching the spec layers, in-process event bus behind an interface. Split into NATS-connected services only where measurement demands it (Phase 6 onward). Reopen if: a module's CPU or RAM profile forces isolation.
- **D3. Python and Go.** Python for simulation, AI and the data pipeline. Go for the realtime gateway and any measured hot path, from Phase 6.
- **D4. Data model.** PostgreSQL with PostGIS, Alembic migrations, UUIDv7 ids, money as integer minor units, append-only event log partitioned by time.
- **D5. Geographic data.** OpenStreetMap for roads, buildings, POIs and boundaries. Copernicus GLO-30 for terrain, with SRTM as a cross-check. Natural Earth for country borders. Self-hosted tiles and terrain for anything public. Google Photorealistic 3D Tiles is an optional layer. Cesium ion is development-only.
- **D6. Spatial grid.** Slippy-map tiles. Region = zoom 12 (about 10 km at the equator). Chunk = zoom 15 (about 1.2 km). Sizes shrink with latitude.
- **D7. AI stack.** Utility AI, behaviour trees and a GOAP or HTN planner in Python. Language models only for dialogue and selected reasoning, behind a provider interface. Ollama with a small quantised local model by default, cloud optional under a monthly token cap, scripted fallback when neither is available. The simulation never depends on an LLM.
- **D8. Time and persistence.** Authoritative world clock on the server with configurable scale. The world advances while players are offline through scheduled catch-up jobs.
- **D9. Legal content.** Data-driven rulesets, effective-dated, each rule with a citation and a review status. Every location resolves to a ruleset: country-specific if one exists, otherwise a legal-family template. Labelled "simulation approximation" until externally reviewed.
- **D10. Naming and identity.** Fictional institutions, characters and brands (including payment services). Never real private people or real agencies. Names moderated.
- **D11. Licensing.** Private repository, proprietary for now. A data-licence register. Attribution shown in the client. OpenStreetMap share-alike obligations tracked.
- **D12. Languages and access.** English and Swahili from day one, all strings externalised, accessibility settings from the first UI.
- **D13. Hosting.** Local development. One small VPS for the multiplayer alpha. S3-compatible object storage. Nightly backups plus WAL archiving.
- **D14. Scope.** No monetisation work before v1.0. A cost model is tracked in Phase 6.
- **D15. Offline and low cost.** Region packs cached on device, a low-bandwidth mode, and a hard budget on LLM and hosting spend are design constraints, not extras.

---

## Part D. Gates

Gates are things that need money, hardware or outside input. Work does not wait on them: each has a fallback.

- **G1. Hardware for Unreal Engine 5.** Needs at least 16 GB RAM and a dedicated GPU, or a rented cloud workstation. Unlocks `7.4.2`. Until then the web client carries all development.
- **G2. Hosting for the multiplayer alpha.** One small VPS. Unlocks `6.6.1`. Until then: localhost and LAN testing with bot clients.
- **G3. LLM capacity.** A local model sized to available RAM, plus cloud tokens under a cap if available. Unlocks richer dialogue (`4.5.4` onward). Until then: templated dialogue. The simulation is unaffected.
- **G4. Licensed imagery.** Google Photorealistic 3D Tiles or a commercial Cesium plan. Unlocks `1.7.x` as live features. Until then: OpenStreetMap plus self-hosted terrain.
- **G5. External legal review.** Unlocks removing the "approximate" label from a ruleset. Until then rulesets are usable for development and labelled.
- **G6. Art and audio.** Free CC0 assets and Blender-made models by default. Paid assets or artists only if they become available.

---

## Part E. Dependency map

- Phase 1 (coordinates, terrain, data) feeds everything that places something on the Earth.
- Phase 2 needs the Phase 1 globe for the starting-location picker.
- Phase 3.1 (the simulation spine: clock, action pipeline, event log) must exist before Phase 4. Residents use the same action pipeline as players.
- Phase 3.4 (collision, enterable buildings) and 3.7.3 (road graph) must exist before AI navigation in Phase 4.
- Phase 4 memory feeds Phase 5 witnesses. Memories are subjective and can be wrong.
- Phase 5.1 (ledger) comes before 5.2 to 5.4. Jurisdiction rulesets (5.8) come before the legal engine goes live (5.7).
- Phase 3.2 (realtime channel) is the base of Phase 6.
- Phase 7.1 generalises the Phase 1.3 data pipeline.
- Phase 8 depends on the Phase 6 and 7 infrastructure.

Release names: v0.1 Globe, v0.2 Character, v0.3 Walkabout, v0.4 Residents, v0.5 Society, v0.6 Together (MVP complete), v0.7 Expanse, v1.0 Earth.

---

## Phase 0. Foundations (v0.0) | Effort: S

Goal: a repository and workflow every later phase builds on.

### 0.1 Repository

- [ ] 0.1.1 Create repo `PROJECT-EARTH` with the module tree from §13. Each folder gets a short README stating its responsibility and what it may depend on.
- [ ] 0.1.2 Put Spec v1.0 in `documentation/requirements/` and this roadmap in `documentation/development-roadmap/`.
- [ ] 0.1.3 `git init`, private remote, protected `main`, short-lived branches, conventional commits.
- [ ] 0.1.4 Move `project-earth-globe.html` into `game-client/earth-rendering/prototype/` and keep it working.
- [ ] 0.1.5 `.gitignore`, `.env.example`, `LICENSE` (proprietary for now), `README.md` with exact setup steps.

### 0.2 Development environment (low-spec machine)

- [ ] 0.2.1 Python 3.11+ virtual environment, `pyproject.toml`, ruff, pytest.
- [ ] 0.2.2 PostgreSQL and PostGIS installed natively with apt (no Docker on this machine). Commit a tuned config under `deployment/configuration/` (small `shared_buffers`, few connections).
- [ ] 0.2.3 Make targets: `setup`, `test`, `lint`, `run-api`, `run-sim`, `import-region`, `serve-client`.
- [ ] 0.2.4 Memory budget targets, verified by a smoke script: PostgreSQL under 512 MB, API plus simulation worker under 700 MB, one browser tab under 900 MB, the rest left for the OS.
- [ ] 0.2.5 Swap or zram configured and documented for heavy builds.
- [ ] 0.2.6 Install data tools with apt: `osm2pgsql`, `osmium-tool`, `gdal-bin`.

### 0.3 Quality gates

- [ ] 0.3.1 CI on every push: lint and unit tests.
- [ ] 0.3.2 Pre-commit hooks: ruff, whitespace, secrets scan.
- [ ] 0.3.3 ADR template, then one ADR per decision D1 to D15 in `documentation/architecture/adr/`.
- [ ] 0.3.4 Definition of Done: code, tests, docs, and a benchmark entry when performance is affected.

### 0.4 Scaffolding used everywhere

- [ ] 0.4.1 Typed settings from environment variables.
- [ ] 0.4.2 Structured logging with request ids.
- [ ] 0.4.3 UUIDv7 id helper with an entity-type convention.
- [ ] 0.4.4 Client string externalisation (English, Swahili).
- [ ] 0.4.5 Data-licence register `geographic-data/SOURCES.md`: source, licence, attribution text, download date, checksum.

Exit: a fresh clone follows the README and the tests pass on the target machine.

---

## Phase 1. Geographic foundation: the 3D Earth (v0.1 Globe) | Effort: L

Spec: §5.1, §8.4, §9. Deliverable: a navigable real-world Earth environment.

### 1.1 Globe client

- [x] 1.1.1 Single-file Cesium globe with OpenStreetMap imagery, fly-to for Earth, Tanzania and Kayanga, click-to-read coordinates.
- [ ] 1.1.2 Verify Kayanga's coordinates on the map and correct `places`.
- [ ] 1.1.3 Split into ES modules (`main.js`, `places.js`, `hud.js`, `layers.js`). Vendor the Cesium build so nothing loads from a CDN at runtime.
- [ ] 1.1.4 Camera modes: globe orbit, free fly, street-level with height clamp.
- [ ] 1.1.5 HUD: latitude, longitude, height, scale bar, compass, and attribution for every data source.
- [ ] 1.1.6 Place search over an offline gazetteer built from OSM place names. No calls to public geocoders.
- [ ] 1.1.7 Performance profiles (Low, Medium, High): request-render mode, screen-space error, resolution scale, atmosphere and shadow toggles. Choose automatically from measured frame time.
- [ ] 1.1.8 Touch controls and safe-area layout for phones.
- [ ] 1.1.9 Sun and atmosphere driven by a clock object (the real world clock arrives in 3.1.1).

### 1.2 Coordinate system (`geographic-engine/coordinate-system/`)

- [ ] 1.2.1 WGS84 is the only stored coordinate form. Document datum and units.
- [ ] 1.2.2 Conversions between geodetic, ECEF and local ENU around a movable origin. Tests against reference points: Kayanga, Dar es Salaam, Nairobi, Tokyo, Berlin, Sao Paulo.
- [ ] 1.2.3 Floating-origin rule for character-scale rendering so nothing jitters far from the globe origin.
- [ ] 1.2.4 Tile math helpers (XYZ and lon/lat), region (z12) and chunk (z15) ids.
- [ ] 1.2.5 Accuracy test: a stored position loads and renders back within 1 cm of the original.

### 1.3 Geographic data pipeline (`geographic-data/`, `database/`)

- [ ] 1.3.1 Download the Tanzania OSM extract. Clip to a Kayanga test box (start near 20 km square) with osmium.
- [ ] 1.3.2 Import with osm2pgsql (flex output) into PostGIS: roads, buildings, landuse and land cover, water, places, POIs, administrative boundaries.
- [ ] 1.3.3 Copernicus GLO-30 elevation for the box, cross-checked against SRTM and known spot heights.
- [ ] 1.3.4 `import_region.py <name|bbox>`: one repeatable command that downloads, clips, imports, validates and records versions.
- [ ] 1.3.5 Data quality report per region: counts, gaps (roads without names, missing buildings), comparison with satellite imagery.
- [ ] 1.3.6 Correction layer `geographic-data/overrides/`: GeoJSON patches applied on import for gaps in OSM.
- [ ] 1.3.7 Administrative boundaries (country, region, district) stored for jurisdiction lookup in Phase 5. OSM boundaries plus Natural Earth for countries.
- [ ] 1.3.8 QGIS project file for inspecting the data.
- [ ] 1.3.9 HDD-friendly imports: clip first, small cache, nothing else running, timings recorded.

### 1.4 Terrain

- [ ] 1.4.1 Spike: self-hosted quantised-mesh versus terrain-RGB heightmap tiles. Pick the one that builds within the RAM budget and record an ADR.
- [ ] 1.4.2 Build terrain tiles for the Kayanga box and serve them statically.
- [ ] 1.4.3 Optional Cesium ion terrain behind a config flag, marked development-only. Check the ion plan terms before any commercial use.
- [ ] 1.4.4 Height query `/geo/height?lat=&lon=` for movement and placement later.

### 1.5 Vector world layers

- [ ] 1.5.1 Roads: polylines clamped to terrain, styled by class, widths from tags.
- [ ] 1.5.2 Buildings: extruded footprints, height from tags or a default by type.
- [ ] 1.5.3 Water, landuse and vegetation as coloured polygons first.
- [ ] 1.5.4 POI markers with labels and categories.
- [ ] 1.5.5 Chunked delivery: per-chunk (z15) files (GeoJSON, FlatGeobuf or 3D Tiles glb) served statically.
- [ ] 1.5.6 Distance-based loading and unloading with a memory cap.
- [ ] 1.5.7 Keep visual and simulation geometry separate in the data model: a rendered building has no collision or entry unless flagged in the simulation layer (§8.4).

### 1.6 Streaming, detail levels and offline

- [ ] 1.6.1 Implement the six detail levels from §9: planetary, continental, country and regional, city and neighbourhood, street and building, interactive object.
- [ ] 1.6.2 Offline region pack: service worker cache for imagery, terrain and vector chunks of the Kayanga box.
- [ ] 1.6.3 Replace the public OSM tile server with self-hosted or cached tiles (PMTiles or a tile server) before any public release, respecting tile-usage policy and attribution.
- [ ] 1.6.4 Bandwidth budget and a data-saver mode.
- [ ] 1.6.5 Optional satellite imagery layer from openly licensed sources. Check each provider's licence first.

### 1.7 Optional photorealistic layer (feature flag, gate G4)

- [ ] 1.7.1 Google Photorealistic 3D Tiles integration within Google's terms: API key, required attribution, no extraction or caching beyond what the terms allow. Check coverage over Kayanga first.
- [ ] 1.7.2 Toggle in the UI with automatic fallback to OSM plus terrain.
- [ ] 1.7.3 Record the terms in the licence register.

### 1.8 Benchmarks and exit

- [ ] 1.8.1 Benchmark sheet on the target machine and on a phone: frame rate, load time, memory.
- [ ] 1.8.2 Demo script: space to Tanzania to Kayanga to a street, with coordinates matching a reference map.
- [ ] 1.8.3 Tag v0.1.

Exit: you can fly from space to a Kayanga street, see roads and buildings in place on real terrain, and the coordinates match a known map.

---

## Phase 2. Character system (v0.2 Character) | Effort: L

Spec: §5.2, §5.3, §5.4 (starting location), §6 steps 1 to 4. Criteria 2, 3, 4.

### 2.1 Accounts v1

- [ ] 2.1.1 Users table, argon2id password hashing, token sessions.
- [ ] 2.1.2 Register, login, logout, refresh endpoints with rate limits.
- [ ] 2.1.3 Every character is owned by a user id so the schema is multi-user from the start.

### 2.2 Data model

- [ ] 2.2.1 Tables with migrations: users, characters, character_profiles, character_appearances (versioned JSON).
- [ ] 2.2.2 Appearance schema v1 (§5.2): face shape, eyes, nose, lips, ears, jawline, skin tone and texture, hair style, length and colour, facial hair, height, proportions, build, scars and details, clothing, accessories. Option ids stay stable across versions.
- [ ] 2.2.3 Profile schema v1 (§5.3): personal (first name, surname, gender, date of birth, age, nationality, birthplace, languages), background (family, education, occupation, skills and experience, interests, personality), civil identity (citizenship, residence, simulated identification, legal identity status).
- [ ] 2.2.4 Birthplace, nationality and starting location are separate fields (§5.4).
- [ ] 2.2.5 A test proving appearance, gender, nationality and background never feed ability or social-value calculations (§5.3).
- [ ] 2.2.6 Fictional-identity policy enforced: no real ID document fields, free-text moderation for names.

### 2.3 Appearance engine and assets

- [ ] 2.3.1 Spike: modular glTF with morph targets or skeleton scaling in CesiumJS. If it falls short, use a dedicated preview scene. ADR.
- [ ] 2.3.2 Base body meshes built in Blender (shape keys, rig, three detail levels), licence-clean, covering a wide range of builds. Gender is a profile field, not a mesh lock.
- [ ] 2.3.3 Appearance library: the full range of skin tones with texture variation, hair styles including afro-textured styles, braids and locs, facial hair, scars and marks, clothing (everyday, work, school uniforms, formal, traditional East African wear such as kitenge, kanga and kanzu), accessories.
- [ ] 2.3.4 Composer that builds the avatar from saved JSON, deterministically.
- [ ] 2.3.5 Triangle, texture and bone budgets per detail level, sized for crowds on a phone.

### 2.4 Creator UI (§5.2, three methods)

- [ ] 2.4.1 Mode A, custom: sliders and choices per feature, undo and redo, randomise, reset.
- [ ] 2.4.2 Mode B, predefined: preset gallery, then modify.
- [ ] 2.4.3 Mode C, guided: questionnaire to appearance by deterministic rules, then editable.
- [ ] 2.4.4 Rotate, zoom and inspect from all angles. Full-body and face close-up. Lighting presets.
- [ ] 2.4.5 Save several appearances. Permitted later changes (hair, facial hair, clothing; scars through events) get in-world costs once the economy exists.

### 2.5 First-launch flow (§6)

- [ ] 2.5.1 Six-step state machine: appearance, profile, confirmation, starting location, world entry, free exploration.
- [ ] 2.5.2 No compulsory story, missions or career assignment. Dismissible hints only (§5.5).
- [ ] 2.5.3 Starting-location picker on the globe, limited to loaded coverage, with a clear message otherwise.
- [ ] 2.5.4 Profile form: age computed from date of birth and world date, language picker, independent nationality and citizenship pickers.

### 2.6 Persistence and API

- [ ] 2.6.1 REST API for characters, appearances and profiles, with a generated OpenAPI spec.
- [ ] 2.6.2 Restart test: create, stop the server, restart, load an identical character.
- [ ] 2.6.3 Export and import a character as JSON.
- [ ] 2.6.4 Audit trail for appearance and profile changes.

### 2.7 Exit

- [ ] 2.7.1 Acceptance tests for criteria 2, 3 and 4.
- [ ] 2.7.2 Benchmarks: creator load time and frame rate on the target machine and a phone.
- [ ] 2.7.3 Tag v0.2.

Exit: a player builds a character, picks a Kayanga start point, closes the app, reopens it, and finds the same character.

---

## Phase 3. Interactive environment (v0.3 Walkabout) | Effort: L

Spec: §5.4, §5.9 (day and night, basic weather), §5.10 (basic ground transport), §8.4, §9. Criteria 5, 6.

### 3.1 Simulation spine (everything after this depends on it)

- [ ] 3.1.1 World clock service: authoritative time, configurable scale, pause, persistence, client sync.
- [ ] 3.1.2 Action pipeline: intent, schema validation, authority and permission check, rule checks, apply, emit event, persist. One pipeline for players and AI, with an actor-type field.
- [ ] 3.1.3 Append-only world event log: actor, action, place, time, reason, idempotency key. Partitioned by time.
- [ ] 3.1.4 In-process event bus behind an interface, swappable for NATS later.
- [ ] 3.1.5 Authoritative world state separated from client render data. Clients never write state directly (§8.6).
- [ ] 3.1.6 Seeded random number service per world and region for reproducible runs.

### 3.2 Realtime channel (single-player now, multi-user ready)

- [ ] 3.2.1 WebSocket endpoint with a versioned message schema: join, move intent, interact intent, snapshot, delta.
- [ ] 3.2.2 Server-side movement validation: speed, slope, collision, teleport rejection.
- [ ] 3.2.3 Client prediction and reconciliation.

### 3.3 Movement and camera

- [ ] 3.3.1 Third-person controller: walk, run, look, terrain following through the height service.
- [ ] 3.3.2 First-person view toggle.
- [ ] 3.3.3 Input: keyboard and mouse, gamepad, touch joysticks.
- [ ] 3.3.4 Animation set with blending: idle, walk, run, turn.
- [ ] 3.3.5 Spawn at the chosen start location, on the terrain, with correct heading.

### 3.4 Simulation geometry and physics

- [ ] 3.4.1 Collision layer built from footprints, walls, water and steep slopes, separate from visual meshes.
- [ ] 3.4.2 Server validation uses a deterministic kinematic model over the same collision data. The client may use Rapier (WASM) for feel. The server wins on mismatch.
- [ ] 3.4.3 Enterable flag per building from OSM tags plus overrides. Building types: home, shop, office, clinic, school, place of worship, police station, court, market and others.
- [ ] 3.4.4 Interiors v1: procedural small interiors by building type, enter and exit transitions, location state "inside building X".

### 3.5 Interaction system

- [ ] 3.5.1 Proximity and raycast detection with highlighting.
- [ ] 3.5.2 Interaction menu: examine, enter, talk, use, pick up, open and close.
- [ ] 3.5.3 Interactable registry in the simulation layer: doors, counters, work stations, vehicles, resources.
- [ ] 3.5.4 Basic inventory: items, stacking, weight.
- [ ] 3.5.5 Discovery of businesses and public facilities through in-world names and signage from POI data.

### 3.6 Environment v1 (§5.9)

- [ ] 3.6.1 Day and night: sun and moon from latitude, date and world time. Lighting and sky follow.
- [ ] 3.6.2 Server-side weather state machine (clear, cloudy, rain, storm) seeded by regional climate tables. Kayanga's pattern has two rainy seasons; verify against climate data.
- [ ] 3.6.3 Temperature model by altitude, time of day and season.
- [ ] 3.6.4 Client weather effects with a low-cost mode.
- [ ] 3.6.5 Weather hooks for movement and visibility (slippery ground, reduced sight).

### 3.7 Ground transport v1 (§5.10)

- [ ] 3.7.1 One motorcycle (boda-boda style) and one car with simple arcade physics, road-aware speed, fuel placeholder.
- [ ] 3.7.2 Enter and exit vehicles. Vehicle ownership placeholder.
- [ ] 3.7.3 Road graph from OSM for routing (A*), used later by AI and navigation.

### 3.8 Persistence

- [ ] 3.8.1 Persist position, inventory and location state. Resume where the player left off.

### 3.9 Exit

- [ ] 3.9.1 Acceptance tests for criteria 5 and 6, and the character part of 12.
- [ ] 3.9.2 Benchmarks: frame rate with one player and 50 markers. Collision bug list for Kayanga.
- [ ] 3.9.3 Tag v0.3.

Exit: a character walks through Kayanga streets, cannot walk through buildings, enters one, and the sun moves with the world clock.

---

## Phase 4. Autonomous AI residents (v0.4 Residents) | Effort: XL

Spec: §5.6, §8.5, §9 (AI population levels). Criteria 7, 8.

### 4.1 Resident model and generation

- [ ] 4.1.1 Resident schema: identity, appearance, background, personality traits, needs, motivations, skills, goals (short and long term), memory, relationships, finances, occupation, home, workplace, schedule.
- [ ] 4.1.2 Population generator for Kayanga: age and sex structure calibrated to published census statistics (Tanzania's 2022 census), households, occupations matched to the local economy, names from regional name pools. Record sources. Confirm local activities (for example banana and coffee farming, livestock, trading, motorcycle taxis, small retail, schools, clinics) against local knowledge.
- [ ] 4.1.3 Homes assigned to real building footprints (residential tags and landuse).
- [ ] 4.1.4 Workplaces assigned to POIs (shops, schools, clinics, markets, farms, offices) with capacity.
- [ ] 4.1.5 Scale in steps: 20 residents, then 100, then 500 for level-of-detail testing.
- [ ] 4.1.6 Appearance generated through the Phase 2 engine, consistent with background.

### 4.2 Needs, motivations, personality

- [ ] 4.2.1 Needs with decay and satisfaction curves: hunger, thirst, rest, health, safety, social contact, financial security, purpose.
- [ ] 4.2.2 Personality traits shift utility weights (risk tolerance, sociability, conscientiousness, honesty).
- [ ] 4.2.3 Goals: short-term from needs, long-term (career, property, family) with progress tracking.

### 4.3 Decision architecture (§8.5)

- [ ] 4.3.1 Utility AI: action catalogue with considerations and response curves. Scores are explainable.
- [ ] 4.3.2 Behaviour trees for routines: sleep, commute, work shift, meals, errands, community and worship, farm tasks.
- [ ] 4.3.3 GOAP or HTN planner for multi-step objectives (save money, find a plot, buy it).
- [ ] 4.3.4 Every action goes through the 3.1.2 action pipeline as an intent. AI cannot write money, ownership or legal outcomes.
- [ ] 4.3.5 Navigation on the road and footpath graph, light collision avoidance, entering and leaving buildings.
- [ ] 4.3.6 Temporary household-stock shortcut for food and water until the Phase 5 economy replaces it (tracked as migration task 5.1.7).

### 4.4 Memory (§5.6)

- [ ] 4.4.1 Episodic memory table: who, what, where, when, importance, emotional weight, source (saw, heard, was told).
- [ ] 4.4.2 Write policy: significant events only, deduplicated, capped per resident.
- [ ] 4.4.3 Retrieval by recency, importance and relevance. Optional later: pgvector with a small embedding model if RAM allows.
- [ ] 4.4.4 Beliefs versus facts: memories are subjective and can be wrong or incomplete.
- [ ] 4.4.5 Forgetting and compression of old, low-importance memories.
- [ ] 4.4.6 Per-pair relationship history summaries updated by interactions.

### 4.5 Communication

- [ ] 4.5.1 Structured speech acts executed by rules: greet, ask, inform, request, gossip, trade offer, warn. No LLM needed.
- [ ] 4.5.2 Information spreads with delay and distortion.
- [ ] 4.5.3 Player-to-resident dialogue UI, starting with templated lines.
- [ ] 4.5.4 LLM provider interface: local Ollama by default, cloud optional. Structured JSON output validated before use. Response caching. Daily token budget with scripted fallback (gate G3).
- [ ] 4.5.5 Persona and memory-excerpt prompt templates. Intents extracted from conversation are validated by the rules engine.
- [ ] 4.5.6 Dialogue safety: stay in character, no real personal data, moderation filter, graceful handling of out-of-world requests.
- [ ] 4.5.7 Swahili and English dialogue, chosen by the resident's languages.

### 4.6 Simulation levels and scheduler (§9)

- [ ] 4.6.1 Scheduler with three tiers: high (near players, every tick), medium (simplified activity updates), low (aggregated cohort model).
- [ ] 4.6.2 Materialise and dematerialise rule: abstract state (schedule, place) becomes a plausible concrete position when a player approaches. Consistency tests.
- [ ] 4.6.3 Offline catch-up: the world keeps moving with no players connected, using the low tier for skipped time.
- [ ] 4.6.4 Determinism: same seed and inputs give the same outcome. Replay tool.
- [ ] 4.6.5 Benchmarks: residents per tick budget on the target machine.

### 4.7 Tools and visibility

- [ ] 4.7.1 Resident inspector: needs, current action, utility score breakdown ("why did they do that").
- [ ] 4.7.2 Timeline viewer and event search.
- [ ] 4.7.3 Simulation dashboards: tick time, action counts.
- [ ] 4.7.4 Residents visible on the client by interest area, click for info (debug mode).

### 4.8 Exit

- [ ] 4.8.1 Run a 24-hour in-world day with no input and produce a behaviour report.
- [ ] 4.8.2 Acceptance tests for criteria 7 and 8.
- [ ] 4.8.3 Tag v0.4.

Exit: residents go to work, eat, sleep, remember events and pursue goals across a simulated day, with no player present.

---

## Phase 5. Living society (v0.5 Society) | Effort: XXL

Spec: §5.7, §5.8, §5.11, §5.12, §8.6. Criteria 9, 10, 11, 12.

### 5.1 Ledger and banking

- [ ] 5.1.1 Double-entry ledger (accounts, journals, lines) in integer minor units. Debits equal credits, enforced in the database and the service. Idempotency keys.
- [ ] 5.1.2 Only the ledger service posts entries. Everything else requests transactions.
- [ ] 5.1.3 Account types: personal, business, public and institutional, escrow.
- [ ] 5.1.4 Currency per jurisdiction (TZS first) with an exchange-rate model for cross-border play.
- [ ] 5.1.5 Invariant and property-based tests: money is conserved. Reconciliation job.
- [ ] 5.1.6 Banking and payments: savings, transfers, loans with interest and default, a mobile-money-style payment rail under a fictional brand.
- [ ] 5.1.7 Replace the 4.3.6 household shortcut with ledger-backed purchases.

### 5.2 Goods, markets and production

- [ ] 5.2.1 Item catalogue: food staples, farm inputs, tools, goods, fuel, materials.
- [ ] 5.2.2 Local markets with price discovery from supply, demand, transport cost and season.
- [ ] 5.2.3 Production recipes and chains (for example grow, process, sell), resource consumption, manufacturing.
- [ ] 5.2.4 Supply chains over the road graph, with transport cost and spoilage.
- [ ] 5.2.5 Consumer behaviour from needs, budgets and preferences.
- [ ] 5.2.6 Business competition: customers choose by price, distance and reputation.

### 5.3 Employment, business, skills

- [ ] 5.3.1 Job market: postings, applications, hiring by skills and credentials (never appearance, gender or nationality), wages, shifts, quitting and firing.
- [ ] 5.3.2 Formal and informal work (day labour, farming, trading, motorcycle taxi), with the informal sector modelled explicitly.
- [ ] 5.3.3 Businesses: ownership, registration, licences, inventory, opening hours, payroll, taxes, bankruptcy.
- [ ] 5.3.4 Players and AI create businesses under the same rules.
- [ ] 5.3.5 Skills and education: schools and courses, skill growth, credentials (§5.5 studying).

### 5.4 Property and basic construction

- [ ] 5.4.1 Parcels generated from footprints and landuse. Registry of owner, history, encumbrances.
- [ ] 5.4.2 Buy, sell, rent and inherit through the property service, with fees. Ownership changes only through validated transactions.
- [ ] 5.4.3 Basic construction: place prefab structures on owned parcels under jurisdiction permit rules. Built structures persist and are visible to everyone.

### 5.5 Society, family, life cycle (§5.11)

- [ ] 5.5.1 Relationship graph: family, friends, colleagues, partners, community, with strength and history.
- [ ] 5.5.2 Reputation per community, not one global score, updated by observed behaviour and gossip.
- [ ] 5.5.3 Social conflict (disputes, grudges, feuds) that can feed the legal system.
- [ ] 5.5.4 Marriage, households, births, children's development.
- [ ] 5.5.5 Ageing, illness basics, clinics and hospitals, death, inheritance (wills and intestacy rules per jurisdiction).
- [ ] 5.5.6 Community events as scheduled opportunities: market days, funerals, weddings, religious gatherings.
- [ ] 5.5.7 Opportunity discovery through the world itself: notice boards, signage, word of mouth, listings for jobs, land, goods and events. No quest log.

### 5.6 Incidents, witnesses, evidence

- [ ] 5.6.1 Incident record: type, place, time, actors, severity.
- [ ] 5.6.2 Perception model: line of sight, distance, lighting, attention. Witnesses form memories with error and bias.
- [ ] 5.6.3 Simulated security cameras: placement, coverage zones, retention, tampering.
- [ ] 5.6.4 Physical evidence at locations (traces, items) that decays and has collection rules. Basic forensics with realistic limits.
- [ ] 5.6.5 Reporting by witnesses, victims and others to police or officials. False reports are an offence.

### 5.7 Legal engine (§5.8)

- [ ] 5.7.1 State machine with separate records: observation, suspicion, investigation, enforcement, judicial determination. Observation, suspicion, evidence, arrest, prosecution and conviction are distinct facts, with tests.
- [ ] 5.7.2 Suspicion threshold ("reasonable grounds") per jurisdiction. Suspicion never equals guilt.
- [ ] 5.7.3 Police institutions: stations, officers (AI residents in roles), patrol, dispatch, response time, interviews, arrest and detention rules.
- [ ] 5.7.4 Prosecution, defence, legal representation (lawyers as an occupation), bail.
- [ ] 5.7.5 Courts: hearings, evidence admissibility, burden and standard of proof, verdicts (acquittal, conviction, dismissal), sentencing (fines, community service, imprisonment), basic appeals.
- [ ] 5.7.6 Corrections and rehabilitation: prisons, release, effects of a record on work and reputation.
- [ ] 5.7.7 One legal framework for players and AI, no special treatment. Players act through the UI: hire a lawyer, plead, attend hearings.
- [ ] 5.7.8 Law domains: criminal, traffic, property, business regulation, civil disputes.
- [ ] 5.7.9 Anti-abuse safeguards: report rate limits, penalties for false reports, evidence standards.

### 5.8 Jurisdiction rulesets (§5.8)

- [ ] 5.8.1 Jurisdiction resolver: a point becomes country, region and district through the 1.3.7 boundaries.
- [ ] 5.8.2 Ruleset format: data-driven, effective-dated, each rule citing its source (statute name, edition, section), version, and review status (draft, self-reviewed, externally reviewed).
- [ ] 5.8.3 Tanzania ruleset v1 (criminal, traffic, property, business basics) from public statutes, with citations. Customary and religious law as optional modules where the jurisdiction recognises them.
- [ ] 5.8.4 Legal-family fallback templates (common law, civil law, mixed) so every location has rules, labelled as approximate.
- [ ] 5.8.5 More rulesets over time: neighbouring countries first (Kenya, Uganda, Rwanda, Burundi), then others including the spec's examples (Japan, Germany, Brazil).
- [ ] 5.8.6 Scenario test corpus per ruleset: given facts, expected process and outcome.
- [ ] 5.8.7 In-game label: "simulation approximation, not legal advice".
- [ ] 5.8.8 Change control: ruleset updates are versioned releases. Old cases keep the version that applied at the time.

### 5.9 Persistence of the world (§5.12, §8.6)

- [ ] 5.9.1 Schema coverage for every entity in §8.6: users, characters, profiles, appearances, regions, world entities, buildings, businesses, vehicles, AI memories, relationships, financial accounts, transactions, legal incidents, evidence, world events.
- [ ] 5.9.2 Authoritative records versus client render data: documented and enforced.
- [ ] 5.9.3 Nightly dump plus WAL archive to object storage. Restore drill.
- [ ] 5.9.4 Integrity checks: ledger balance, orphan references, unique ownership.
- [ ] 5.9.5 History retention: partition and archive old events.

### 5.10 Exit

- [ ] 5.10.1 Scripted scenario: a theft is witnessed, reported, suspected, investigated, an arrest is made, there is a trial and a judgment. Distinct records at every stage, surviving a restart.
- [ ] 5.10.2 Economy soak test: 1,000 in-world days with zero ledger imbalance.
- [ ] 5.10.3 End-to-end acceptance suite covering all 12 criteria (single player).
- [ ] 5.10.4 Tag v0.5.

Exit: a witnessed incident passes through each legal stage with its own records, and the economy balances after a long run.

---

## Phase 6. Multiplayer prototype (v0.6 Together, MVP complete) | Effort: XL

Spec: §8.1 layers 2 and 3, §9, §10. MVP row "Multiplayer: initial architecture and prototype".

### 6.1 Accounts and access

- [ ] 6.1.1 Harden auth: email or phone verification, password reset, optional TOTP, device session list, lockout and rate limiting.
- [ ] 6.1.2 Roles (player, moderator, admin) with least privilege.
- [ ] 6.1.3 Audit log for security-relevant events.
- [ ] 6.1.4 Data protection basics: consent records, data export, deletion.

### 6.2 Realtime gateway

- [ ] 6.2.1 Gateway in Go: connections, auth handshake, heartbeats, reconnection with state resync.
- [ ] 6.2.2 Protocol versioning, schema validation, size and rate limits.
- [ ] 6.2.3 Snapshot and delta replication with interest management by chunk (z15) and hysteresis.
- [ ] 6.2.4 Client interpolation for other players and residents.
- [ ] 6.2.5 Text chat (proximity, direct, group) with moderation hooks.

### 6.3 Shared authoritative world

- [ ] 6.3.1 One authoritative simulation process per region (z12) owning positions, movement validation and local interaction.
- [ ] 6.3.2 Global services for identity, ownership and the ledger, with a single writer (PostgreSQL) and idempotent commands.
- [ ] 6.3.3 Conflict handling: first valid command wins, the other gets a clear failure.
- [ ] 6.3.4 Players and AI interact in the shared world. Player-to-player trade and contracts go through the ledger and property services.
- [ ] 6.3.5 Handoff when crossing a region border: design and prototype.

### 6.4 Services, messaging, state

- [ ] 6.4.1 Introduce NATS. Swap the in-process bus implementation. Define subjects and event schemas.
- [ ] 6.4.2 Introduce Redis for presence, rate limits, short-lived state and caches.
- [ ] 6.4.3 Split AI, economy and legal workers into separate processes only where measurement justifies it.
- [ ] 6.4.4 S3-compatible object storage for assets, tiles and backups.

### 6.5 Anti-cheat and safety (§10)

- [ ] 6.5.1 Server validation of every action. Detect impossible movement, time and inventory.
- [ ] 6.5.2 Signed sessions and replay protection.
- [ ] 6.5.3 Player reporting, moderation queue, sanctions with appeals.
- [ ] 6.5.4 Content moderation for names, chat and free text, with English and Swahili lists.
- [ ] 6.5.5 Basic bot and abuse detection.

### 6.6 Deployment and observability

- [ ] 6.6.1 Dockerfiles and compose for staging. Deploy the alpha to one small VPS (gate G2).
- [ ] 6.6.2 CI/CD: build, test, deploy, roll back.
- [ ] 6.6.3 OpenTelemetry traces, Prometheus metrics, dashboards, alerts.
- [ ] 6.6.4 Load-test harness with bot clients and capacity notes.
- [ ] 6.6.5 Cost model: hosting and LLM cost per concurrent player and per active resident.

### 6.7 Exit (MVP)

- [ ] 6.7.1 Two or more players in Kayanga see each other, trade with the same resident, and keep consistent state across a restart.
- [ ] 6.7.2 Full MVP acceptance suite (12 criteria) plus a multiplayer smoke test, all green.
- [ ] 6.7.3 KPI tracker (Part G) filled with measured numbers and targets set.
- [ ] 6.7.4 Tag v0.6.

Exit: two players share one world that stays consistent, survives a restart, and resists basic cheating.

---

## Phase 7. Expansion (v0.7 Expanse) | Effort: XXL

Spec: §11 Phase 7, §5.9, §5.10, §7.1.

### 7.1 Region onboarding pipeline

- [ ] 7.1.1 Region-pack builder: OSM to PostGIS to tiles to buildings to jurisdictions to population seed to validation report, in one command.
- [ ] 7.1.2 Data size and cost model per region, storage tiering, CDN for static tiles.
- [ ] 7.1.3 Expand in steps: Kayanga, Karagwe district, Kagera, Tanzania, East Africa, other continents (test cities such as Tokyo, Berlin, Sao Paulo).
- [ ] 7.1.4 Coverage map with region status: supported, partial, view-only.
- [ ] 7.1.5 Procedural fallback assets where data is missing: buildings, vegetation.
- [ ] 7.1.6 Population seeding at scale with low-tier cohort models, materialised on demand.

### 7.2 Transportation (§5.10)

- [ ] 7.2.1 Vehicles: motorcycles, cars, trucks, bicycles with better physics, fuel or energy, maintenance, licences, insurance.
- [ ] 7.2.2 Public transport: routes, stops, schedules, fares (minibus and bus style), from open transit data where it exists and generated otherwise.
- [ ] 7.2.3 Railways, aviation (airports, flights, tickets), maritime (ports, ferries, lake transport).
- [ ] 7.2.4 Long-distance travel for players: modes, time compression, fast-travel rules that respect cost and time.
- [ ] 7.2.5 Simulated border control and travel documents tied to jurisdictions.

### 7.3 Environment (§5.9)

- [ ] 7.3.1 Seasons and regional climate models: rainfall, temperature, humidity.
- [ ] 7.3.2 Natural hazards: floods, drought, storms, landslides, fires, by region.
- [ ] 7.3.3 Water availability and hydrology: rivers, lakes, wells.
- [ ] 7.3.4 Vegetation growth and land-cover change. Crop and harvest cycles.
- [ ] 7.3.5 Wildlife and ecosystems (basic): behaviour by habitat.
- [ ] 7.3.6 Environmental effects on yields, prices, travel and health.

### 7.4 Clients

- [ ] 7.4.1 Android: installable PWA with offline pack, then Trusted Web Activity or Capacitor. Performance tiers and data-saver mode.
- [!] 7.4.2 Unreal Engine 5 client (gate G1): UE5 with Cesium for Unreal, georeferenced at Kayanga, movement and interaction ported, protocol client, character creator on UE (MetaHuman or custom, check licence), performance targets, parity checklist with the web client.
- [ ] 7.4.3 Desktop wrappers for the web client.

### 7.5 Scale and infrastructure

- [ ] 7.5.1 Multiple regional servers, region placement, handoffs.
- [ ] 7.5.2 Highly available global services (identity, ownership, finance). Database scaling plan: replicas, partitioning.
- [ ] 7.5.3 Move hot paths to Go where profiling demands.
- [ ] 7.5.4 Capacity planning, autoscaling plan, cost controls.

### 7.6 Institutions and governance (basic)

- [ ] 7.6.1 Local government (village and ward councils, local leaders), taxes and public services funded from public accounts.
- [ ] 7.6.2 Regulatory bodies and inspections (business, traffic) run as AI institutions.
- [ ] 7.6.3 Expanded legal institutions: appeals, specialised courts, legal aid.
- [ ] 7.6.4 Moderation and trust-and-safety operations at scale.

### 7.7 Exit

- [ ] 7.7.1 Tanzania plus sample world cities playable. Android client usable. UE5 client alpha if G1 is open.
- [ ] 7.7.2 Tag v0.7.

---

## Phase 8. Long-term expansion (v1.0 Earth) | Effort: ongoing

Spec: §17, §7.2 long-term rows. Each epic lists its first milestone.

- [ ] 8.1 Global multiplayer: regional shards across continents, latency-aware placement. First: two regions on separate hosts exchanging a player.
- [ ] 8.2 Complete transport networks. First: a priced, scheduled multi-leg journey (bus, ferry, flight).
- [ ] 8.3 Advanced construction and engineering: structures, utilities, infrastructure projects. First: a player-built road or water point that changes travel and supply.
- [ ] 8.4 Global economy: trade, tariffs, commodities, currencies, shipping. First: cross-border export of a farm good with customs and exchange rates.
- [ ] 8.5 Agriculture and industrial production: full chains. First: a coffee chain from farm to export.
- [ ] 8.6 Education and professional development: universities, professions, licensing. First: a licensed profession with a training path.
- [ ] 8.7 Advanced AI societies: culture, norms, institutions, long-term memory, social change. First: community norms that measurably shift behaviour.
- [ ] 8.8 Government and political institutions: parties, elections, legislation, public policy, player participation (§5.5). First: a local election.
- [ ] 8.9 Global legal systems: international law, treaties, extradition, cross-border disputes. First: an extradition case between two rulesets.
- [ ] 8.10 Advanced ecosystems and wildlife. First: predator and prey dynamics in one habitat.
- [ ] 8.11 Realistic environmental change: climate trends, disasters, resource depletion. First: a multi-year drought with economic effects.
- [ ] 8.12 Civilisation-scale simulation: population dynamics, migration, urbanisation. First: a region's population shifts in response to jobs and climate.
- [ ] 8.13 VR and immersive interfaces. First: a VR walk through a streamed street.
- [ ] 8.14 Creator ecosystem (§4.5): documented module API, asset import pipeline, sandboxed scripting, review and moderation. First: an external module loaded safely.
- [ ] 8.15 Planet-scale AI population through the level-of-detail tiers. First: millions of cohort-modelled residents with on-demand materialisation.

---

## Part F. Cross-cutting tracks (continuous)

### Security and privacy (§10)

- [ ] Secrets never in git. Secrets scan in CI.
- [ ] TLS everywhere before any public release. Encrypted backups.
- [ ] Authority check on every server write.
- [ ] Least-privilege database roles. Access control reviewed each phase.
- [ ] Monthly dependency update and vulnerability check.
- [ ] Privacy review: no real-person data, no likeness of private individuals. Compliance checklist for applicable data-protection law (for example Tanzania's Personal Data Protection Act, GDPR for EU players). Confirm current requirements.

### Testing and quality

- [ ] Unit tests for coordinates, ledger, state machine, needs logic.
- [ ] Integration tests for API and database.
- [ ] Scenario tests for the simulation with fixed seeds. Replay tests in CI.
- [ ] Protocol fuzzing and load tests from Phase 6.
- [ ] Restore drills for backups.
- [ ] End-to-end acceptance suite, one test per MVP criterion, kept green from Phase 5.

### Performance and observability

- [ ] Benchmark on the target machine at the end of every phase. Results in `documentation/benchmarks/`.
- [ ] Set real targets (frame rate, players, tick time, response time) after the first benchmarks (§15).
- [ ] Logs, metrics and traces from Phase 6, simple dashboards earlier.

### Data and licensing

- [ ] Licence register kept current. Attribution visible in the client.
- [ ] ODbL obligations for OpenStreetMap-derived data tracked.
- [ ] Self-host tiles, terrain and geocoding before any public release.
- [ ] Re-check Google and Cesium terms before enabling licensed layers.

### Assets and content

- [ ] Blender pipeline: glTF export, detail levels, texture budgets.
- [ ] Free CC0 and licence-checked assets only. Every asset logged with its licence.
- [ ] Content policy: crimes and violence depicted non-graphically by default. Age-rating review before public release.

### Languages and accessibility

- [ ] English and Swahili complete for every release.
- [ ] Text size, contrast, colour-blind modes, remappable controls, reduced-motion option.

### Documentation

- [ ] README setup steps always working.
- [ ] One ADR per significant decision.
- [ ] API docs generated from schemas.
- [ ] This roadmap updated with every plan change. Part A untouched.

---

## Part G. KPI tracker (§15)

| KPI | Measured by | First measured |
|-----|-------------|----------------|
| Geographic accuracy | Round-trip test and spot checks against a reference map | Phase 1 |
| Character creation | Create, save and reload test | Phase 2 |
| World entry | End-to-end test: pick a supported location, enter | Phase 3 |
| Movement | Server-validated movement tests, no rubber-banding in normal play | Phase 3 |
| AI autonomy | 24-hour run: share of residents completing routines unaided | Phase 4 |
| AI memory | Memories persist across restart and influence decisions | Phase 4 |
| Economy | Ledger invariants and a 1,000-day soak | Phase 5 |
| Legal simulation | Scenario corpus passes | Phase 5 |
| Persistence | Restart tests across every record type | Phase 5 |
| Performance | Frame rate, tick time, memory on target hardware | Every phase |
| Reliability | Integrity checks and backup restore drill | Phases 5, 6 |

Numeric targets are set after the first benchmarks, as §15 requires.

---

## Part H. Risk register (§16 plus practical risks)

- **Excessive geographic data.** Progressive streaming, region packs, multiple providers.
- **Google licensing limits.** Optional layer only, independent datasets for the core.
- **Unreal hardware needs.** Web client first, gate G1.
- **AI inference cost.** Hybrid AI, level-of-detail tiers, token cap, scripted fallback.
- **Multiplayer complexity.** Spine in Phase 3, multiplayer introduced step by step in Phase 6.
- **Simulation inconsistency.** One authoritative state, seeded runs, invariant checks.
- **Legal complexity.** Versioned rulesets, scenario corpus, review status on every rule.
- **Coverage gaps.** Overrides layer, procedural fallback assets.
- **Scope growth.** Strict phase exits, acceptance suite, every change logged.
- **Low-spec development machine (RAM, HDD).** Memory budgets, clip data before import, benchmark every phase.
- **Public service limits (OSM tiles, geocoders, Cesium ion tier).** Self-host before any public release.
- **Data licence obligations (ODbL, attribution).** Licence register and in-client attribution.
- **Simulation drift as systems multiply.** Seeded randomness, replay tests in CI.
- **Content and safety (crime depiction, chat).** Non-graphic default, moderation, age-rating review.

---

## Part I. Change log

- 2026-11-24, v2.0: Rewritten to cover the whole spec through long-term expansion (new Phase 8). Added task ids, decisions D1 to D15, gates G1 to G6, KPI tracker. Settled every open decision from v1.0. Added the Unreal Engine 5 client as the second client (gate G1), a Go gateway, NATS and Redis (Phase 6). Goals unchanged.
- 2026-11-24, v1.0: first roadmap, superseded.
