# Gusher — Paper 26.2 API Verification

Resolves the "§9 Open Questions / Verify First" section of `GUSHER_SPEC.md` against the
**actual** installed environment.

## Environment (confirmed)

| Component | Version | Source |
|---|---|---|
| Server | Paper **26.2** (`26.2-40-6d23ced`, MC 26.2) | `/Users/ben/Minecraft/26.2/paper.jar` |
| Paper API | `26.2.build.40-alpha` | `~/.m2` |
| Java | **25** (bytecode major 69) | `java -version`; Paper API compiled to 69 |
| BentoBox | **3.18.1** (installed to `~/.m2` from server plugin jar) | `/Users/ben/Minecraft/26.2/plugins/BentoBox-3.18.1.jar` |
| MockBukkit | `mockbukkit-v26.1.2` : `4.113.4` | `~/.m2` |

The sulfur-cube / geyser / cinnabar content the spec assumes is **genuinely present** in this
build. We build against the real API, not a lookalike.

## Q1 — Sulfur Cube API surface (the M3 gate)

`org.bukkit.entity.SulfurCube`:

```
interface SulfurCube extends AbstractCubeMob, Shearable, Bucketable, Ageable {
    int  getFuseTicks();
    void setFuseTicks(int);
    boolean canExplode();
    boolean ignite(boolean);   // + default ignite()
}
interface AbstractCubeMob extends Creature {
    int  getSize();  void setSize(int);
    boolean canWander();  void setWander(boolean);
}
```

`SulfurCube.Archetype` (a `Keyed` registry type, **12 values**):
`BOUNCY, EXPLOSIVE, FAST_FLAT, FAST_SLIDING, HIGH_RESISTANCE, HOT, LIGHT, REGULAR,
SLOW_BOUNCY, SLOW_FLAT, SLOW_SLIDING, STICKY`.

`io.papermc.paper.datacomponent.item.SulfurCubeContent`:
```
static SulfurCubeContent sulfurCubeContent(ItemStack);
ItemStack absorbedItem();      // for the ITEM form (bucket / spawn state)
```

**Decision — go with the spec's documented fallback.** The live-entity interface exposes
**no** `getArchetype()`/`setArchetype()` and there is no public absorb event. The archetype is a
registry-driven visual/physics state derived from the absorbed block. Therefore Gusher does **not**
read the archetype off the entity. Instead:

- We intercept `PlayerInteractEntityEvent` (block item in main hand + target is our cube),
  map the **block → archetype family → loot channel** ourselves (§4.3 table), and persist the
  chosen channel/archetype string in **island data + entity PDC**. This is authoritative for all
  plugin logic (channel bias, warding, sticky, TNT).
- Vanilla is still allowed to absorb the block and change the cube's *visual* archetype; we simply
  don't depend on reading it back. Feed sounds/particles are layered by us.
- `getFuseTicks/canExplode/ignite` give us everything the **TNT gamble** (§4.4) needs to detect and
  react to an armed/ignited explosive cube without NMS.

Risk retired: M3 is buildable with public API only, no NMS, no reflection.

## Q2 — Material / Sound / EntityType / Particle names (exact, verified)

**Materials** (`org.bukkit.Material`): `SULFUR`, `POTENT_SULFUR`, `CINNABAR`, `CINNABAR_BRICKS`,
`SULFUR_SPIKE`, `SULFUR_BRICKS`, `POLISHED_SULFUR`, `CHISELED_SULFUR`, `CHISELED_CINNABAR`,
`POLISHED_CINNABAR`, `SULFUR_CUBE_SPAWN_EGG`, `SULFUR_CUBE_BUCKET` (+ full slab/stair/wall sets).

**Entity** (`org.bukkit.entity.EntityType`): `SULFUR_CUBE`.

**Block data**: `org.bukkit.block.data.type.PotentSulfur` with
`PotentSulfur.State { DRY, WET, DORMANT, ERUPTING, CONTINUOUS }` and get/set. `org.bukkit.block.PotentSulfur`
is the `TileState`.

**Particles** (`org.bukkit.Particle`): `GEYSER`, `GEYSER_BASE`, `GEYSER_PLUME`, `GEYSER_POOF`.

**Sounds** — `org.bukkit.Sound` is now an **interface** (`OldEnum`), *not* an enum. Use the static
constants directly; **`Sound.valueOf(...)` does not exist**. Relevant keys:
- Geyser: `BLOCK_POTENT_SULFUR_GEYSER_ERUPTION`, `_ERUPTION_ACTIVE`,
  `_GEYSER_CONTINUOUS_ERUPTION(_ACTIVE)`, `BLOCK_POTENT_SULFUR_NOXIOUS_GAS`.
- Cube: `ENTITY_SULFUR_CUBE_ABSORB`, `_BOUNCE`, `_EJECT`, `_DEATH`,
  per-archetype `_HIT`/`_PUSH` variants (e.g. `ENTITY_SULFUR_CUBE_EXPLOSIVE_PUSH`),
  small variants `ENTITY_SMALL_SULFUR_CUBE_{JUMP,SQUISH,EAT,HURT,DEATH}`.
- Spikes: `BLOCK_SULFUR_SPIKE_{PLACE,BREAK,HIT,STEP,LAND,FALL}`.

**Config-loading caveat:** because `Sound` is an interface, any config value naming a sound must be
resolved via the registry (`RegistryAccess … getRegistry(RegistryKey.SOUND_EVENT).get(Key.key(...))`),
not `valueOf`. Gusher keeps sound choices in code constants where possible and uses a small helper for
config-supplied names.

## Q3 — Suppressing vanilla geyser timing

`PotentSulfur.State` includes `DORMANT` and explicit `ERUPTING`/`CONTINUOUS`. Strategy: build the
visual geyser with the potent-sulfur block held at **`DORMANT`** so vanilla never self-triggers, and
drive every eruption from the plugin (impulse + particles + sound). If `DORMANT` proves to still
auto-cycle in playtest, fall back to the spec's Q3 plan B (lookalike block under the column). This is
a **playtest verification item**, flagged with debug logging in `GeyserEngine`.

## Q4 — Bounce / geyser game events for cheap detection

Optimization only, not a blocker. M1–M4 use per-tick column scans (bounded: one small AABB per
active island per second). Revisit `GameEvent` frequency-2 vibrations post-playtest if the tick cost
shows up. Not implemented initially.

## Q5 — Void cleanup of launched items

Items launched upward in a void world fall past min-Y and are removed by the server's standard
void-despawn. We additionally PDC-tag every loot item (`gusher:loot`) and cap concurrent loot per
island; a lightweight sweep removes stale tagged items on cooldown. Confirmed behavior to watch in
playtest (debug counter logged).

## Naming decision

Per spec §10 the addon is **`Gusher`** — package `world.bentobox.gusher`, commands `/gush` &
`/gushadmin`. The repo directory is `GushBlock` but the artifact/addon id is `Gusher`.
