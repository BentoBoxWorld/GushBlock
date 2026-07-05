# CLAUDE.md

Guidance for Claude Code working in this repository.

## Commands

```bash
mvn clean package          # build (jar in target/)
mvn test                   # all tests
mvn test -Dtest=ClassName  # one test class
```

## Project

**Gusher** is a BentoBox GameModeAddon for Paper **26.2**: a void-world island
game mode where a plugin-driven **geyser** erupts loot on a schedule and a
per-island bound **sulfur cube** pet modifies the loot. Requirements live in
`GUSHER_SPEC.md`; read `docs/API_VERIFICATION.md` (verified 26.2 API surface —
Sound is an interface now, SulfurCube has no archetype getter, etc.),
`docs/IMPLEMENTATION_PLAN.md` (architecture + milestones) and
`docs/PROGRESS.md` (what is done) before changing anything.

## Environment (verified — do not "upgrade" blindly)

- Paper API `26.2.build.40-alpha`, BentoBox `3.18.1` (installed into `~/.m2`
  from the test server's jar), Java 25 toolchain, compiled at release 21.
- Test server: `/Users/ben/Minecraft/26.2` — addon jar goes in
  `plugins/BentoBox/addons/`. In-game testing is done by the user following
  `docs/IN_GAME_TEST_PLAN.md`; debug logging is gated by `debug:` in config.

## Testing quirks (important)

MockBukkit has **no 26.2 release**; tests run against a locally patched jar
`mockbukkit-v26.1.2:4.113.4-p262` built by `scripts/build_patched_mockbukkit.py`
(rerun it if the version disappears from `~/.m2`). If a test dies with
`No value for minecraft:...` or a `MaterialTags` NPE, extend that script (see
its docstring). Two class-level shims live in test sources:
`org/mockbukkit/mockbukkit/adventure/PlainTextComponentProviderImpl` and
`net/kyori/adventure/util/Buildable` (Adventure 4→5 breakage). Never leave
stale files in `target/test-classes` when renaming resources — TagsMock
resolves `tags/` by classpath directory and a stale dir silently nulls every
`org.bukkit.Tag` field. Tests extend `world.bentobox.gusher.CommonTestSetup`
(adapted from AOneBlock). M1/M2 details in `docs/PROGRESS.md`.

## Reference

AOneBlock (`~/git/OneBlock`) is the architectural template; BentoBox source is
at `~/git/bentobox`. Follow their patterns (Config/@ConfigEntry settings,
Database<DataObject> + cache managers, FlagListener, DefaultPlayerCommand).
