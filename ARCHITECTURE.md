# Throwable Blocks structure

One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3, server-side only. `common/` holds all
gameplay and only uses vanilla Minecraft, compiled once against 26.3. `fabric/` and `neoforge/`
only wire each loader's events to `common/`. Mixins hook vanilla's falling block, primed TNT and
`Entity`. The root build merges both loader jars into one, and `tools/LinkCheck.java` proves that
jar only uses game code present in every supported version. One small config file
(`config/throwable-blocks.json`, read once the server has started), no commands.

## Config
`Config` reads the file at SERVER_STARTED, when every mod's blocks are registered. A missing file
is written with the defaults; a broken one is logged and left alone, and the defaults are used.
`sneakToThrow` (default false) makes throwing need sneaking. `throwableBlocks` is the list of
throwable blocks, pre-filled with the 33 defaults in `Throwables.defaultKinds()`: a default id keeps
its own kind, any other block flies like sand; unknown ids are logged and skipped. Slime, honey and
the glowing blocks' light stay hardcoded (a glowing default only lights while it is in the list).
Nothing is thrown before the config has loaded.

## Throw to land
1. Right-click the air (with sneaking, if `sneakToThrow` is on) holding a block from the config list.
2. `Thrower` checks it, spawns a vanilla falling block (or primed TNT) in front of the eyes, launches it.
3. Each tick, before vanilla moves it, `Flight` handles hitting a mob/player and TNT's impact fuse.
4. After vanilla moves it, `Settle` handles what it hit and sticks it to honey. A full bounce
   (slime's 0.8 share) only when the thrown block or the face it hit is slime, never for heavy
   blocks. Any other wall: a tiny tap back (a fifth of the speed, at most 0.25 block, 1/16 for
   heavy), remembered in `ThrownState` so the next tick drops all sideways speed and it falls
   straight down. Any other floor or ceiling: no bounce. On the ground it only slides on ice
   (floor friction above 0.9), with grip by weight and heavy blocks cut to about half a block; on
   any other floor sideways speed goes to 0. `Jitter` adds a tiny random variation (1/16 block,
   the block's own random): a sideways kick on every slime bounce and a small turn each tick while
   sliding on ice; wall taps and floor landings get none.
5. At vanilla's "has it landed?" check, `Settle` says yes as soon as the block is not going up
   and its spot can hold it (on ice only once it has stopped). If the spot can't, it nudges it to
   the nearest one that can (picking at random between equally near ones, aimed a touch off the
   line), or hands it to vanilla. 15 s limit.
6. Vanilla does the rest: damage, placing, shattering, exploding.

## Dynamic light
Glowstone, sea lantern and froglights carry their light level while they fly. At the end of each
tick `ThrowLight` puts one `minecraft:light` block in the cell the block is in (air or a water
source only) and removes the previous one in the same tick, so there is never a trail. Lights are
also removed on landing, when the block stops ticking (its chunk is about to unload: the player
left), on entity removal, chunk unload and server stop; caps are 32 total, 4 per player.

## Tree
```text
common/src/main/java/xyz/pyrehaven/throwableblocks/
  ThrowableBlocks.java   start-up wiring (Registrar), config load at server start, use-item hook
  Config.java            config/throwable-blocks.json: sneakToThrow, throwableBlocks; parse, write, load
  Throwables.java        the 33 default blocks, the table built from the config, weight classes, surface rules
  Thrower.java           leaves the hand: sneak gate, checks, spawn, launch, sound, cooldown
  Flight.java            hit a mob/player, TNT impact
  Settle.java            slime bounce, wall tap, ice slide, honey, landing, timeout
  Jitter.java            tiny random kick, turn and tie pick (1/16 block) so piles spread out
  ThrowLight.java        moving light block, caps, cleanup
  ThrownState.java       in-flight state: thrower, hit flag, wall-tap flag, light level and handle (not saved)
  ThrownEntity.java      interface the Entity mixin adds to carry ThrownState
  mixin/
    EntityThrownMixin.java          ThrownState field on every entity; releases light on removal
    EntityTickingEndMixin.java      releases light when a thrown block stops ticking (before unload)
    FallingBlockEntityInvoker.java  vanilla's private falling-block constructor
    FallingBlockEntityMixin.java    Flight/Settle hooks, light follow at tick return
    PrimedTntMixin.java             Flight hook for thrown TNT
common/src/main/resources/throwable-blocks.mixins.json   the mixins, fail-closed
fabric/src/main/java/.../fabric/ThrowableBlocksFabric.java        Fabric events
fabric/src/test/java/xyz/pyrehaven/throwableblocks/               ThrowablesTest, ConfigTest, ThrowerTest, SettleTest, JitterTest, ThrowLightTest
neoforge/src/main/java/.../neoforge/ThrowableBlocksNeoForge.java  NeoForge events
build-logic/   shared Gradle conventions
tools/         LinkCheck.java (version link check), server-smoke.py (boots real servers per version)
build.gradle   merges the loader jars; linkCheck task
```
