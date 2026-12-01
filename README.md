# DragonHybrids (NeoForge 1.21.1)

Drop-in cross-species dragon breeding addon for **DragonBond** and **Book of Dragons** on NeoForge `1.21.1`.

## Setup & Build

1. Create a `libs/` folder in the project root (`dragonhybrids-neoforge-1.21.1/libs/`).
2. Copy the exact `dragonbond` and `bookofdragons` `.jar` files from your modpack's `mods/` folder into `libs/`.
   - `build.gradle` uses `compileOnly fileTree(dir: 'libs', include: ['*.jar'])`, so your existing modpack JARs are never modified or bundled.
3. Build the addon JAR:
   ```bash
   ./gradlew build
   ```
4. Copy `build/libs/dragonhybrids-neoforge-1.21.1-1.0.0.jar` into your modpack's `mods/` folder.

## Commands

- `/dragonhybrids dump` — Inspects the nearest `DragonBase` within 24 blocks, showing its DragonBond gender, bond level, breeding toggle state, hybrid lineage, scale multiplier, and blend tint.
- `/dragonhybrids spawn <mother_species> <father_species> [generation]` — Spawns a hybrid dragon blending the two specified species.
