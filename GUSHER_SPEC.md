# Gusher — BentoBox Game Mode Specification

**Working name:** Gusher (alternatives: GushBlock, Fumarole, AGeyser)
**Addon ID:** `Gusher` · **Package:** `world.bentobox.gusher` · **Command:** `/gush` (admin: `/gushadmin`)
**Target:** Paper 26.2+ (Java 25), BentoBox current API
**Author context:** This spec is written for implementation via Claude Code by the BentoBox author. Assume full familiarity with GameModeAddon, WorldSettings, Blueprints, Flags, the BentoBox Database, and the AOneBlock codebase (which is the closest architectural relative).

---

## 1. Concept

A void-world island game mode where the island's resource generator is a **geyser** (event-pulse loot fountain) tended by a **bound sulfur cube pet** (per-island, persistent, nameable) that modifies, multiplies, and catches the loot.

OneBlock's addiction loop, decomposed and rebuilt:

| OneBlock ingredient | Gusher equivalent |
|---|---|
| One point of interaction | The geyser (and the cube) |
| Variable-ratio reward | Randomized eruption loot tables |
| Danger fused to reward | Eruption launches the player; gas, spikes, plume mobs |
| Phase progression | Eruption-count phases with evolving tables and hazards |
| Fast loop restart | 90–240s eruption cycle with a 10s telegraph, plus continuous between-eruption actions (sacrificing, feeding the cube) |

The cube adds the ingredient OneBlock never had: **attachment**. It is a Tamagotchi bolted onto a slot machine.

## 2. Core Loop (player experience)

1. Player spawns on a small sulfur/cinnabar platform over the void. At its center: a working geyser column (potent sulfur atop magma, under water sources — vanilla-accurate for aesthetics, but eruption behavior is plugin-driven). Beside it hops the island's **sulfur cube** (unfed, base state).
2. On a semi-random timer the geyser **telegraphs** (rumble sounds, rising bubble/smoke particles, ~10s) then **erupts**: a water plume, an upward impulse applied to entities standing in the column, and a burst of loot items launched skyward with randomized velocity and spread.
3. Loot lands on the island — or misses and falls into the void. Players catch items mid-air, build catchment structures, or rely on the cube.
4. Between eruptions the player influences the next one:
   - **Sacrifice:** throw items into the geyser pool. They are consumed and bias the next eruption's loot table.
   - **Feed the cube:** hand it a block. Its archetype (vanilla 26.2 physics preset) selects a **loot channel** and a behavior modifier (see §4).
5. Every eruption increments the island's counter. Thresholds advance **phases**: better tables, new hazards, island visual upgrades.
6. Risk dial: hazards (nausea gas, plume-riding mobs, sulfur spike growth) scale with phase; the TNT-fed cube is the deliberate jackpot/ruin gamble.

## 3. Geyser Engine

### 3.1 Scheduling
- One logical geyser per island. A single global repeating task (1s tick) iterates islands with **online members or visitors present**; islands without players are dormant (no offline progression by default; config flag `offline-eruptions: false`).
- Per-island state machine: `IDLE → TELEGRAPH (10s) → ERUPTING (3s) → COOLDOWN`.
- Next eruption time = `now + random(interval-min, interval-max)` (defaults 90s/240s), set on entering IDLE.

### 3.2 Telegraph
- Sound ramp (`BLOCK_BUBBLE_COLUMN_BUBBLE_POP`, low→high pitch), campfire/white smoke particles from the pool, brief screen-shake-ish effect via small `playHurtAnimation`? No — keep it to sounds/particles/title actionbar countdown ("The geyser rumbles…").
- Placeholder `%gusher_eruption_countdown%` for scoreboard addons.

### 3.3 Eruption
- **Impulse:** apply `setVelocity` (config `launch-velocity: 1.6`) to entities whose bounding box intersects the column region (pool + N blocks above). Do this ourselves rather than relying on vanilla geyser timing, so plugin and visuals stay in sync. Fire a plume of `SPLASH`/`CLOUD` particles and `ENTITY_GENERIC_EXPLODE`-adjacent geyser sounds. (26.2 has dedicated geyser sounds — use them: verify key names against the 26.2 sound registry.)
- **Loot:** roll `loot-count` items (phase-dependent, e.g. 4–10) from the composed table (§5). Spawn `Item` entities at column top with velocity `(rand spread, 0.8–1.4 up, rand spread)`. Tag each with a PDC key `gusher:loot` and the island ID.
- **Hazard roll:** per phase config, chance of one of: nausea gas cloud (lingering `AreaEffectCloud`, nausea+poison at higher phases, thematically matching potent sulfur's vanilla gas), a **plume mob** (mob spawned riding the plume with upward velocity — phase-dependent ladder, e.g. Drowned → Magma Cube → Blaze → Breeze), or **spike growth** (place 1–3 sulfur spike blocks at random island-platform locations; players mine them for sulfur, but they deal contact damage — vanilla behavior).
- Fire a custom `GeyserEruptEvent` (cancellable pre-stage, plus a post `GeyserEruptedEvent` carrying the loot list) for ecosystem addons.

### 3.4 Catch streaks
- If a `gusher:loot` item is picked up while still airborne or within `catch-window: 2s` of first ground contact → "caught". Consecutive catches build a per-player streak; streak N grants a small chance of a bonus roll from one channel up. Actionbar feedback ("Caught! ×4 streak"). Streak resets on a missed item falling into the void from that island's eruption.

## 4. The Cube

### 4.1 Binding & persistence
- Each island owns exactly one sulfur cube, spawned from the blueprint or by `CubeManager` on island creation. Store its `UUID` in island data; tag entity PDC `gusher:island_cube = <islandId>`.
- `setRemoveWhenFarAway(false)`, prevented from despawn/transfer; cancel damage sources except the explicit TNT gamble (§4.4). If it falls into the void or is lost (chunk audit on island load finds no entity), respawn it at the geyser after `cube-respawn-seconds: 60` with a "your cube crawls back out of the vent" message. Nameable with name tags; name persists in island data as backup.
- Visitors cannot feed/shear it: new protection flags `GUSHER_CUBE_FEED`, `GUSHER_SACRIFICE`.

### 4.2 Feeding & archetypes
- Player feeding: intercept the interaction (`PlayerInteractEntityEvent` with a block item in hand) and/or the absorb outcome. **API RISK (verify first, see §9):** confirm what Paper 26.2 exposes — ideally a `SulfurCube` entity interface with `getArchetype()`/absorbed-block access, or an absorb event. Fallback: read/write the `minecraft:sulfur_cube_archetype` NBT/component via NMS-light or Paper's entity data API, and detect feeds by diffing state on interaction.
- Vanilla behavior retained where possible (cube visibly holds the block, physics change); the plugin layers meaning on top.

### 4.3 Loot channels (archetype → effect)
Map archetype **families**, not all 12; unmapped archetypes fall through to `regular`.

| Fed block family | Archetype | Loot channel bias | Behavior twist |
|---|---|---|---|
| none (unfed/sheared) | — | base table only | Cube hops freely; collects nothing |
| stone/dirt/minerals | regular | **Mineral** (ores, stone variants) | none |
| wood/bamboo | bouncy | **Forestry** (logs, saplings, plants) | Cube bounces when eruption fires — spectacle |
| wool | light | **Husbandry** (string, leather, food, mob drops) | Cube drifts upward in plume — comedic |
| ice/snow | fast_sliding | **Gems** (highest-value channel) | Loot launch velocity +25% (harder catches) |
| honeycomb | sticky | no bias | **Auto-collect:** loot landing within `sticky-radius: 4` of the cube is absorbed into a per-island virtual inventory; shear the cube to eject contents (does not remove the honeycomb — plugin distinguishes "eject stash" shear from "reset archetype" shear via sneak-shear) |
| soul sand/soul soil | high_resistance | no bias | **Warding:** hazard chance halved while active |
| magma block | hot | **Nether** channel | Cube deals vanilla contact damage — the channel costs you skin |
| TNT | explosive | — | See §4.4 |

Channel bias implementation: each phase table entry declares optional `channel:`; active channel entries get `channel-weight-multiplier: 3.0`.

### 4.4 The TNT gamble
- Feeding TNT arms **Jackpot Mode**: the next eruption rolls `jackpot-multiplier: 5x` loot count and guarantees ≥1 top-rarity item. After that eruption, the cube ejects the TNT block safely (plugin removes it) and enters a `jackpot-cooldown: 30min`.
- The catch: while armed, any fire/lava/flame source igniting the cube follows vanilla rules — ignited explosive cubes cannot be defused and die in the blast. If the cube dies: island loses it for `cube-death-respawn: 24h` real time (config), losing sticky-stash contents and all channel bonuses. This is the deliberate high-stakes lever; the hot-archetype plume mobs (Blaze) at high phases make "armed TNT cube during an eruption" genuinely tense.

## 5. Loot Tables & Phases

- Format mirrors AOneBlock's `oneblocks.yml` philosophy: one YAML per phase in `phases/`, hot-reloadable via admin command.
- Phase advance on island `eruptionCount` thresholds. Names (working): **Fumarole (0) → Hot Spring (50) → Geyser (150) → Caldera (400) → Supervolcano (1000)**. Phase-up fires `GusherPhaseEvent`, plays a big island-wide effect, and optionally **stamps a blueprint fragment** onto the island (e.g., the platform gains a cinnabar ring) — config-gated since blueprint stamping onto lived-in islands is invasive; default off, cosmetic particle/sound celebration on.

```yaml
# phases/2_geyser.yml
name: "Geyser"
threshold: 150
loot-count: {min: 5, max: 9}
hazards:
  gas: {chance: 0.20, effects: [NAUSEA:200:0]}
  plume-mob: {chance: 0.10, mobs: [MAGMA_CUBE, DROWNED]}
  spikes: {chance: 0.15, max: 2}
loot:
  - {item: IRON_ORE, weight: 30, channel: mineral}
  - {item: OAK_LOG, weight: 30, channel: forestry, amount: {min: 1, max: 3}}
  - {item: DIAMOND, weight: 2, channel: gems}
  - {item: SULFUR, weight: 25}           # 26.2 material — verify enum name
  - {item: CINNABAR_BRICKS, weight: 10}
  - {command: "lp user %player% ...", weight: 1}   # command rewards, AOneBlock-style
```

### Sacrifices
- Detect `Item` entities entering the pool region (per-tick check on the geyser task or `EntityPortalEnter`-style region scan). Consume with a sizzle effect; credit **bias points** by material category (config map, e.g. any ore → mineral +weight). Bias applies to the next eruption only, then clears. Ledger shown via `%gusher_bias_summary%` and `/gush status`.

## 6. Data Model

`GusherIslandData` (BentoBox Database object, keyed by island ID):
- `long eruptionCount`, `int phaseIndex`
- `UUID cubeId`, `String cubeName`, `String cubeArchetype`, `long cubeRespawnAt`
- `List<ItemStack> stickyStash` (serialized)
- `Map<String,Integer> pendingBias`
- `boolean jackpotArmed`, `long jackpotCooldownUntil`
- per-player streaks are transient (in-memory only)

## 7. BentoBox Integration Checklist

- **Addon skeleton:** `Gusher extends GameModeAddon`; `addon.yml` with api-version, softdepend on Level/Challenges/Visit/Warps for the usual hook set.
- **WorldSettings:** void world (`generator: single biome or custom void`), default island protection range, netherIslands/endIslands **off** initially (the geyser is the whole economy; Nether access arrives via the hot channel loot instead — design intent, revisit after playtest).
- **Blueprint:** starter island `island.blu` — ~9×9 sulfur/cinnabar platform, center 1×1 geyser stack (magma / potent sulfur / 2 water sources / air column), starter chest (shears, name tag, 4 planks), cube spawn marker handled in code post-paste.
- **Flags:** `GUSHER_CUBE_FEED`, `GUSHER_SACRIFICE`, plus world-setting flag `GUSHER_OFFLINE_ERUPTIONS`.
- **Commands:** `/gush` (island create/go/etc. inherited), `/gush status` (phase, countdown, bias, streak, cube state), `/gush stash` (open sticky stash GUI as alternative to shearing). Admin: reload phases, set phase, force erupt, respawn cube.
- **Placeholders:** countdown, phase name, eruption count, cube archetype, streak.
- **Custom events:** `GeyserEruptEvent`, `GeyserEruptedEvent`, `CubeFedEvent`, `CubeDeathEvent`, `GusherPhaseEvent` — Level/Challenges ecosystem parity.
- **Level addon:** works unchanged (island blocks still score); consider a Challenges pack later.

## 8. Suggested Milestones (for Claude Code)

- **M0 — Skeleton:** GameModeAddon, world gen, blueprint, config load, data objects. Island creation works, cube spawns and persists.
- **M1 — Geyser core:** state machine, telegraph, eruption impulse + loot spawn from a single hardcoded table. Playable dopamine loop exists here; playtest before proceeding.
- **M2 — Phases & tables:** YAML phase loading, thresholds, hazards, sacrifices, placeholders.
- **M3 — Cube systems:** feed detection, archetype → channel mapping, sticky stash, warding, TNT gamble.
- **M4 — Polish:** streaks, sounds/particles pass, admin commands, flags, custom events, Level/Challenges hooks, unit tests (JaCoCo — project standard).

Keep M1 deliberately small: the eruption feel (timing, launch velocity, item spread, sound) is the product. Tune constants there before building anything on top.

## 9. Open Questions / Verify First

1. **Paper 26.2 sulfur cube API surface** — is there a `SulfurCube` interface with archetype getters/setters and an absorb event, or is NBT/data-component manipulation required? This gates M3's design; everything else is API-stable. If Paper lags, M3 can ship read-only (react to what the cube absorbed) with write support later.
2. Exact `Material`/`Sound` enum names for sulfur, potent sulfur, cinnabar variants, sulfur spikes, and geyser sound events in the 26.2 Paper build.
3. Whether vanilla geyser eruption timing can be suppressed/controlled per-block (so the visual geyser doesn't erupt out of sync with the plugin's schedule) — if not, replace the magma block under the potent sulfur with a lookalike so the vanilla geyser never self-triggers, and drive all eruptions from the plugin.
4. Does the new frequency-2 bounce vibration / geyser game events offer a cheaper detection path for catch mechanics or cube bounces than per-tick tracking? (Optimization, not a blocker.)
5. Item entities launched with high velocity and void worlds: confirm items are removed cleanly below min-Y (they should be) so missed loot doesn't accumulate.

## 10. Names on the table

Gusher (default), GushBlock, Fumarole, AGeyser, Caldera. Decide before repo creation; everything above assumes `Gusher`.
