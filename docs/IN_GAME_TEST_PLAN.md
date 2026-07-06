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
- ✅ A chest sits on the west side, **stocked from the blueprint**: the guide
  book "The Vent-Keeper's Handbook", shears, name tag, honeycomb block, white
  wool, ice, 2 oak logs, 4 oak planks, 8 cobblestone, 3 bread, 4 torches.
- ✅ Read the book — 8 pages explaining catching, sacrificing, feeding the cube,
  the honeycomb safety net, and the obsidian/purpur keystones.
- ✅ `[spawn_here]`/`[start]` marker signs resolved (you spawn on the platform,
  not staring at a literal `[spawn_here]` sign).
- ✅ A **sulfur cube** is hopping around near the geyser (spawned + bound in
  code; the blueprint carries no cube of its own — exactly ONE cube present).
- ✅ Debug log shows: `Setting up Gusher island ...`, `Geyser at ... state
  <STATE> -> DORMANT`, `Starter chest already stocked ... skipping fallback
  kit`, `Cube <uuid> spawned ...`. (A stray/duplicate cube would log
  `Removing stray unbound cube ...`.)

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

### T0.5b Cube tether (added after first playtest)
1. Watch the cube hop around for a few minutes.
- ✅ It never gets further than ~12 blocks from the geyser: the moment it
  strays or hops off the edge, it pops back beside the vent with a squishy
  bounce sound.
- ✅ During an eruption the cube in the column rides straight UP only (no
  sideways fling into the void).
- ✅ Debug log shows `Tethered cube on island ... back to vent` lines.
- ⚖ Judge: is 12 blocks (`cube.tether-radius`) right? Teleport-back feel OK,
  or would you prefer it bounced back toward the vent?

### T0.6 Cube protection
1. Hit the cube with fists/sword; shoot with a bow; splash a harming potion.
- ✅ No damage taken (debug log shows `Cancelled <CAUSE> damage to bound cube`).

### T0.7 Island reset
1. `/gush reset` and confirm.
- ✅ Fresh platform, fresh cube, chest kit again; no errors in log.

---

## M1 — Geyser core

For faster iteration, temporarily set in `plugins/BentoBox/addons/Gusher/config.yml`:
`geyser.interval-min: 20`, `geyser.interval-max: 40`, then `/gushadmin reload`
(or restart). **Restore 90/240 afterwards to judge the real pacing.**

### T1.1 Eruption cycle happens
1. Stand on your island and wait (with debug on).
- ✅ Within interval-max seconds: ~10s of rumble (rising bubble-pop pitch,
  smoke over the pool) with an actionbar countdown ("The geyser rumbles… Ns"),
  then a bang: eruption sound, water plume/splash particles, items flying up.
- ✅ Debug log shows `IDLE -> TELEGRAPH`, `ERUPTED: n loot items, eruption #N`,
  `Geyser block at ... -> ERUPTING`, then `-> DORMANT`, `-> IDLE, next
  eruption in ~Ns`.
- ✅ Repeats forever with varying intervals between min and max.

### T1.2 Launch impulse
1. Stand ON TOP of the geyser column (on the vent rim, in the water) when the
   countdown hits 0.
- ✅ You get launched upward (~1.6 velocity — several blocks). Feel: fun, not
  lethal. Note fall damage on landing — tell me if it needs a soft-landing.
2. Drop a boat or lead a mob into the column: it launches too.
3. The cube near the column: if inside, it launches (comedy is intentional).

### T1.3 Loot behavior (feel — the product)
1. Watch several eruptions from the platform edge.
- ✅ 4–8 items per eruption, launched up with spread; most land on the
  platform, some fly past into the void.
- ✅ Items are: sulfur, cobblestone, iron ore, oak logs, coal, cinnabar, kelp,
  bone meal, occasionally iron ingots, rarely a diamond.
- ⚖ Judge: is the spread satisfying to chase? Too tight/too wide? Note values
  to tune `geyser.loot-spread`, `loot-velocity-min/max`.

### T1.4 Void cleanup (spec §9 Q5)
1. Let loot fall into the void repeatedly (~10 eruptions).
- ✅ No console errors; server item count doesn't grow (`/paper entity list`
  or spark). Items below min-Y vanish.

### T1.5 Vanilla sync (spec §9 Q3 — critical observation)
1. Watch the geyser column closely across a full cycle.
- ✅ The vanilla geyser visual (block state ERUPTING) fires at the same moment
  as the plugin eruption, then goes quiet (DORMANT).
- ❌ Any vanilla self-eruption between plugin eruptions → note the time,
  share the log.

### T1.6 Dormant when away
1. Leave the island (or server) mid-IDLE; return after a while.
- ✅ Debug log shows no ticks for your island while away (countdown paused;
  no eruptions happened without you — check eruption count via debug lines).

### T1.7 Two players / visitor activation
1. Have a visitor (second account, or a team member) stand on your island
   while you're elsewhere.
- ✅ The geyser runs for the visitor too (spec: members OR visitors).

### Feel notes to report back
- Interval 90–240s: too long? OneBlock's loop is seconds; ours is minutes but
  with sacrifice/feeding actions coming in M2/M3 to fill the gap.
- Telegraph 10s: enough warning to get to the column for a ride / catch spot?
- Sound volume/pitch, particle density: too much? too little?

---

## M2 — Phases & tables

Tip: `/gushadmin forceerupt <you>` triggers eruptions instantly — no waiting.
`/gushadmin setcount <you> <n>` jumps your island to any phase
(50=Hot Spring, 150=Geyser, 400=Caldera, 1000=Supervolcano).

### T2.1 Phase files & reload
1. Check `plugins/BentoBox/addons/Gusher/phases/` after first boot.
- ✅ Five yml files exist and the boot log shows
  `Loaded 5 phases: [Fumarole@0, Hot Spring@50, ...]`.
2. Edit a weight in `0_fumarole.yml`, run `/gushadmin reload`.
- ✅ "Reloaded 5 phases." and the change takes effect on the next eruption.

### T2.2 Status command
1. Run `/gush status` on your island.
- ✅ Shows phase name, eruption count, next-eruption countdown, cube state
  (unnamed/unfed at first). After a sacrifice (T2.4): shows bias line.

### T2.3 Phase advance
1. `/gushadmin setcount <you> 49`, then `/gushadmin forceerupt <you>`.
- ✅ On the eruption that crosses 50: toast sound, firework burst over the
  island, "&6Phase up! Your island is now a Hot Spring!" message.
- ✅ `/gush status` now shows Hot Spring; loot includes copper/berries/amethyst.

### T2.4 Sacrifices
1. Throw (Q) a few iron ingots into the geyser pool water.
- ✅ After ~3s each item vanishes with a sizzle + smoke puff.
- ✅ `/gush status` shows `Sacrifice bias: mineral +N`.
- ✅ Debug log: `Sacrifice on island ...: IRON_INGOT x1 -> mineral +1`.
2. `/gushadmin forceerupt <you>` — watch the loot.
- ✅ Noticeably more mineral-channel items this eruption (with a big bias).
- ✅ Bias is gone afterwards (`/gush status`), log shows `Bias consumed`.
3. Throw in dirt.
- ✅ Consumed with a sizzle but no bias credited (burns uselessly).
4. IMPORTANT: watch an ordinary eruption — its own launched loot must NOT be
  eaten by the pool (items younger than 3s are protected). If you see loot
  vanish with sizzle sounds during an eruption, report it.

### T2.5 Hazards (jump to Caldera/Supervolcano to see them often)
1. `/gushadmin setcount <you> 1000` then force-erupt ~10 times.
- ✅ Sometimes: white gas cloud lingers over the vent (nausea/poison inside).
- ✅ Sometimes: a Blaze/Breeze/Magma Cube rides the plume upward.
- ✅ Sometimes: 1-3 sulfur spikes grow on the platform (mineable, spiky).
- ✅ Debug log lines: `Hazard: gas cloud ...`, `Hazard: plume mob ...`,
  `Hazard: grew n/m sulfur spikes ...`.

### T2.6 Placeholders (if you have PlaceholderAPI or a scoreboard addon)
- `%gusher_eruption_countdown%`, `%gusher_phase_name%`,
  `%gusher_eruption_count%`, `%gusher_bias_summary%` resolve correctly.

---

## M3 — Cube systems

### T3.1 Feeding & channels
1. Hold an **oak log**, right-click your cube.
- ✅ "Your cube absorbs the block. Channel: bouncy" (actionbar/chat), absorb
  sound; the cube visually holds/absorbs the block (vanilla).
- ✅ `/gush status` shows the cube's archetype.
2. Force-erupt a few times.
- ✅ Noticeably more **forestry** loot (logs/saplings).
3. Repeat with **stone** (mineral), **wool** (husbandry), **ice** (gems —
  watch the loot fly FASTER, +25%), **magma block** (nether channel at
  Caldera+; the cube now hurts to touch — vanilla).

### T3.2 Visitor protection
1. Have a visitor try to feed/shear the cube and throw items into the pool.
- ✅ Feed/shear blocked with a protection message; pool items just float
  (not consumed). Toggle the flags in `/gush settings` and re-test.

### T3.3 Sticky stash
1. Feed a **honeycomb block**. Let 2-3 eruptions land loot near the cube.
- ✅ Loot landing within ~4 blocks of the cube vanishes into it (soft absorb
  sound). Debug: `Sticky cube absorbed ...`.
2. `/gush stash`
- ✅ Chest GUI with the absorbed loot. Take some out, close — reopen to
  confirm the rest is still there (no dupes, no losses).
3. Shear the cube (no sneak).
- ✅ Stash contents pop out as items; cube KEEPS the honeycomb (still sticky).
4. Sneak-shear the cube.
- ✅ Vanilla shear: honeycomb ejected, archetype reset to unfed, any stash
  ejected too.

### T3.4 Warding
1. Feed **soul sand**, jump to Supervolcano (`setcount 1000`), force-erupt
   ~10 times, watch debug log.
- ✅ `Warding active on island ... - hazards halved` lines; noticeably fewer
  gas/mob/spike events than T2.5.

### T3.5 THE TNT GAMBLE (the fun one)
1. Feed **TNT**.
- ✅ "&6JACKPOT ARMED!" warning. `/gush status` shows explosive.
2. Force-erupt.
- ✅ Huge payout (~5x loot), guaranteed rare item, "JACKPOT!" message.
- ✅ Cube shears the TNT out automatically (no free TNT item on the ground).
- ✅ Feeding TNT again: "The cube refuses more TNT for another N minute(s)."
3. The ruin path: feed TNT again after cooldown (or set
   `jackpot-cooldown-minutes: 0` + reload), then **flick fire/lava at the
   cube** before the eruption.
- ✅ The cube ignites (vanilla fuse) and DIES in the blast.
- ✅ "&4BOOM! Your cube died in the blast! ... [24] hours" message; stash is
  gone; `/gush status` shows cube lost with a very long timer.
- ✅ `/gushadmin respawncube <you>` brings it back for further testing.
4. Control: without TNT fed, try igniting the cube.
- ✅ Invulnerable as always (debug shows cancelled damage).

### T3.6 Cube death respawn (regular)
1. `/kill` the (non-explosive) cube as op.
- ✅ Normal 60s respawn still applies (not 24h).

---

## M4 — Catch streaks

### T4.1 Catching
1. During an eruption, catch launched items mid-air (stand in the arc) or
   within ~2s of them landing.
- ✅ Actionbar "Caught! ×N streak" with a rising ding per catch.
- ✅ Items lying on the ground for >5s give no catch when picked up.

### T4.2 Streak bonus
1. Build a streak of 5+ across eruptions (forceerupt helps).
- ✅ Occasionally "Streak bonus! The geyser spits out a little extra for you"
  and an extra item appears in your inventory (more often at higher streaks).

### T4.3 Void miss resets
1. With a streak going, deliberately let an eruption item fly into the void.
- ✅ Within a couple of seconds: "A treasure fell into the void... streak
  lost." and `%gusher_streak%` back to 0.

### T4.4 Streaks are per-player and transient
1. Two players catching: each has their own streak. Relog: streak gone.

---

## M5 — Onboarding, keystones & challenges

### T5.1 Keystone: obsidian opens the Nether
1. On a fresh island, `/gush status`.
- ✅ Shows `Channels: Nether locked | End locked`.
2. Jump to Caldera to see nether loot: `/gushadmin setcount <you> 400`, then
   `/gushadmin forceerupt <you>` ~10×.
- ✅ **No** nether-channel loot yet (no netherrack, quartz, magma, blaze
   powder, ancient debris) — the channel is gated.
3. Get obsidian (creative or a bucket trick) and **right-click the cube** with it.
- ✅ Big celebration (toast + firework + totem particles), island-wide message
   "The vent splits open! … the Nether channel now flows!", one obsidian
   consumed, cube archetype unchanged (`/gush status` still shows its channel).
- ✅ `/gush status` now shows `Nether open`. Debug: `Keystone MINECRAFT:OBSIDIAN
   fed … -> nether channel unlocked`.
4. Force-erupt again ~10×.
- ✅ Nether loot now appears in the mix.
5. Feed obsidian a second time.
- ✅ Nothing special (already unlocked); the block is not consumed by a keystone
   ritual.

### T5.2 Keystone: purpur opens the End
1. `/gush status` shows `End locked`. Force-erupt at Caldera/Supervolcano.
- ✅ No end loot (end stone, chorus fruit, purpur, shulker shell, dragon breath).
2. Right-click the cube with a **purpur block**.
- ✅ Celebration + "Reality tears! … the End channel now flows!"; `/gush status`
   shows `End open`; end loot now appears on subsequent eruptions.

### T5.3 Keystone protection
1. Have a visitor right-click the cube with obsidian/purpur.
- ✅ Blocked by the cube-feed flag; no unlock happens.

### T5.4 Placeholders
- ✅ `%gusher_nether_unlocked%` / `%gusher_end_unlocked%` resolve to
  `open`/`locked`.

### T5.5 Challenges (requires the Challenges addon)
1. Import `gusher-challenges.json` (from the weblink library) for the Gusher
   game mode, then open the challenges GUI in-world.
- ✅ Five tiers: Fumarole → Hot Spring → Geyser → Caldera → Supervolcano.
- ✅ "First Catch" completes by submitting 1 Sulfur; "The Nether Key" wants 4
   obsidian but does **not** take them (so you can still feed one to the cube);
   likewise "The End Key" for purpur.
- ✅ Level thresholds (island level 50/150/400/1000) and build challenges work.

