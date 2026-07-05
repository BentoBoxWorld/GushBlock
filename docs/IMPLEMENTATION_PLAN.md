# Gusher — Implementation Plan

Companion to `GUSHER_SPEC.md`. Architecture mirrors AOneBlock (`~/git/OneBlock`), the closest
relative. API facts are in `docs/API_VERIFICATION.md`. Progress log in `docs/PROGRESS.md`.

## Coordinates

- **Addon id:** `Gusher` · **package:** `world.bentobox.gusher` · **commands:** `/gush`, `/gushadmin`
- **Target:** Paper 26.2 (Java 25), BentoBox 3.18.1, MockBukkit v26.1.2, JUnit 5 + Mockito.
- **World:** single void world, nether/end off initially.
- **Test server:** `/Users/ben/Minecraft/26.2` (BentoBox 3.18.1 already installed).

## Package layout

```
world.bentobox.gusher
├─ Gusher                      (GameModeAddon entry point)
├─ GusherPladdon               (Pladdon)
├─ Settings                    (implements WorldSettings; @ConfigEntry)
├─ GusherPlaceholders          (placeholder registration)
├─ generators/
│   └─ VoidChunkGenerator      (empty world)
├─ dataobjects/
│   └─ GusherIslandData        (@Table DataObject — §6)
├─ geyser/
│   ├─ GeyserEngine            (global 1s task; per-island state machine)  [M1]
│   ├─ GeyserState             (enum IDLE/TELEGRAPH/ERUPTING/COOLDOWN)
│   ├─ LootTable / LootEntry   (weighted roll, channels)                   [M2]
│   ├─ PhasesManager           (loads phases/*.yml; thresholds)            [M2]
│   ├─ Phase                   (one phase: loot-count, hazards, table)     [M2]
│   ├─ HazardRoller            (gas / plume-mob / spikes)                  [M2]
│   └─ SacrificeTracker        (item-in-pool detection → bias)            [M2]
├─ cube/
│   ├─ CubeManager             (spawn / respawn / persistence / audit)     [M0]
│   ├─ Archetype (enum + map)  (block family → channel + twist)           [M3]
│   ├─ StickyStash             (per-island virtual inventory)              [M3]
│   └─ CubeListener            (feed/shear/ignite/TNT/warding)            [M3]
├─ listeners/
│   ├─ JoinLeaveListener       (activate/deactivate island geyser)
│   ├─ CatchListener           (catch streaks — pickup of gusher:loot)     [M4]
│   └─ ProtectionListener      (flags)
├─ commands/
│   ├─ island/PlayerCommand    (/gush + status, stash)
│   └─ admin/AdminCommand      (/gushadmin + reload, setphase, forceerupt, respawncube)
├─ events/
│   ├─ GeyserEruptEvent (cancellable) / GeyserEruptedEvent
│   ├─ CubeFedEvent / CubeDeathEvent / GusherPhaseEvent
└─ util/  Pdc, Sounds, Debug   (PDC keys, sound helpers, debug logging)
```

## PDC keys (`util/Pdc`)

- `gusher:loot` (byte) + `gusher:loot_island` (string) — tag launched loot items.
- `gusher:island_cube` (string) — cube entity ↔ island id.

## Debug strategy (for in-game log sharing)

A `Debug` helper gated by `debug: false` in config, logging `[Gusher DEBUG]` lines around every
**risky** element flagged in API verification:
- geyser state transitions & next-eruption scheduling,
- vanilla-vs-plugin eruption suppression (Q3),
- loot spawn count & void cleanup counter (Q5),
- cube spawn/respawn/audit, feed detection & archetype mapping (Q1),
- TNT arm/ignite/death, sticky absorb, hazard rolls.

## Milestones → deliverables

- **M0** skeleton + world + blueprint + config + `GusherIslandData` + `CubeManager` spawn/persist.
  Tests: `SettingsTest`, `GusherIslandDataTest`, `CubeManagerTest`, `GusherTest`.
- **M1** `GeyserEngine` state machine + telegraph + eruption impulse + hardcoded loot. **Playtest gate.**
  Tests: `GeyserEngineTest`.
- **M2** phases YAML + tables + hazards + sacrifices + placeholders + `GusherPhaseEvent`.
  Tests: `PhasesManagerTest`, `LootTableTest`, `HazardRollerTest`, `SacrificeTrackerTest`.
- **M3** cube feed/archetype/channel + sticky stash + warding + TNT gamble + events.
  Tests: `ArchetypeTest`, `StickyStashTest`, `CubeListenerTest`.
- **M4** streaks + polish + admin commands + flags + hooks + coverage + in-game test plan.
  Tests: `CatchListenerTest`, command tests, `GusherPlaceholdersTest`.

Each milestone: `mvn test` green, then `git commit`. In-game test plan lives in
`docs/IN_GAME_TEST_PLAN.md`, updated per milestone.
