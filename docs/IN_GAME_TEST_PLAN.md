# Gusher — In-Game Test Plan

Server: `/Users/ben/Minecraft/26.2` (Paper 26.2, BentoBox 3.18.1).

**Install:** copy `target/Gusher-*.jar` to
`/Users/ben/Minecraft/26.2/plugins/BentoBox/addons/`, remove any older Gusher
jar, start the server.

**Debug logging:** set `debug: true` in
`plugins/BentoBox/addons/Gusher/config.yml` (or edit before first start) and
restart. All plugin decisions log with the `[Gusher DEBUG]` prefix — please
share `logs/latest.log` after each session.

---

## M0 — Skeleton

### T0.1 Addon loads
1. Start the server, watch the log.
- ✅ `Gusher` listed in `/bentobox version` addons; no Gusher stack traces.
- ✅ Log shows `Creating Gusher world ...` on first boot.
- ✅ `plugins/BentoBox/addons/Gusher/config.yml` exists with `gusher:`,
  `geyser:`, `cube:` sections.

### T0.2 World is void
1. `/gushadmin tp <yourname>` won't work yet (no island); instead:
   `/mv tp gusher_world` if you have MV, or check with
   `/execute in minecraft:gusher_world run tp @s 0 130 0` as op.
- ✅ World `gusher_world` exists and is empty void (no terrain, no water).
- ✅ No nether/end variants of the world were created.

### T0.3 Island creation
1. As a normal player run `/gush` (should auto-run `create` on first use).
- ✅ You land on a ~9×9 sulfur platform with a cinnabar rim over the void.
- ✅ Center: a raised 3×3 cinnabar-brick "vent cone" with water inside, magma
  glow beneath, and a **potent sulfur** block under the water.
- ✅ A chest sits on the west side containing shears, a name tag, 4 oak planks.
- ✅ A **sulfur cube** is hopping around near the geyser.
- ✅ Debug log shows: `Setting up Gusher island ...`, `Geyser at ... state
  <STATE> -> DORMANT`, `Starter chest filled ...`, `Cube <uuid> spawned ...`.

### T0.4 Vanilla geyser suppression (spec §9 Q3 — IMPORTANT)
1. Stand on the island ~5 minutes doing nothing. Watch the geyser column.
- ✅ The geyser must **never** erupt on its own (no launch, no vanilla eruption
  sounds/particles from the column).
- ❌ If it does erupt: note the time so we can correlate with the log, and
  whether the debug line said the state was set to DORMANT. This decides
  whether we switch to the lookalike-block fallback.

### T0.5 Cube persistence
1. Note the cube, then `/gush go` away or log out and back in; revisit.
- ✅ Same cube still there (use a name tag: name it, relog, name persists).
2. Push the cube off the platform into the void (or `/kill` it as op).
- ✅ Island members get the "cube has died / will respawn" message.
- ✅ After ~60s, re-enter the island (step off protection and back, or relog):
  the cube respawns beside the geyser, message "crawls back out of the vent".
- ✅ Debug log shows the missing-cube detection and respawn lines.

### T0.6 Cube protection
1. Hit the cube with fists/sword; shoot with a bow; splash a harming potion.
- ✅ No damage taken (debug log shows `Cancelled <CAUSE> damage to bound cube`).

### T0.7 Island reset
1. `/gush reset` and confirm.
- ✅ Fresh platform, fresh cube, chest kit again; no errors in log.

---

## M1 — Geyser core (after next milestone)
_To be added: telegraph timing feel, launch velocity, loot spread/catches,
loop timing (90–240s), sound/particle pass._
