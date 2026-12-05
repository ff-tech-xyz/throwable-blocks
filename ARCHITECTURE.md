# Throwable Blocks structure

One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3, server-side only. `common/` holds all
gameplay and only uses vanilla Minecraft, compiled once against 26.3. `fabric/` and `neoforge/`
only wire each loader's events to `common/`. Mixins hook vanilla's falling block, primed TNT and
`Entity`. The root build merges both loader jars into one, and `tools/LinkCheck.java` proves that
jar only uses game code present in every supported version. No config, no commands.

## Throw to land
1. Sneak + right-click the air with one of the 33 blocks in `Throwables`.
2. `Thrower` checks it, spawns a vanilla falling block (or primed TNT) in front of the eyes, launches it.
3. Each tick, before vanilla moves it, `Flight` handles hitting a mob/player and TNT's impact fuse.
4. After vanilla moves it, `Settle` bounces, slides and sticks to honey.
5. At vanilla's "has it landed?" check, `Settle` only says yes once it has stopped somewhere
   placeable; otherwise it nudges it to the nearest spot, or hands it to vanilla. 15 s limit.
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
  ThrowableBlocks.java   start-up wiring (Registrar), use-item hook
  Throwables.java        the 33 blocks, weight classes, surface rules
  Thrower.java           leaves the hand: checks, spawn, launch, sound, cooldown
  Flight.java            hit a mob/player, TNT impact
  Settle.java            bounce, slide, honey, landing, timeout
  ThrowLight.java        moving light block, caps, cleanup
  ThrownState.java       in-flight state: thrower, hit flag, light level and handle (not saved)
  ThrownEntity.java      interface the Entity mixin adds to carry ThrownState
  mixin/
    EntityThrownMixin.java          ThrownState field on every entity; releases light on removal
    EntityTickingEndMixin.java      releases light when a thrown block stops ticking (before unload)
    FallingBlockEntityInvoker.java  vanilla's private falling-block constructor
    FallingBlockEntityMixin.java    Flight/Settle hooks, light follow at tick return
    PrimedTntMixin.java             Flight hook for thrown TNT
common/src/main/resources/throwable-blocks.mixins.json   the mixins, fail-closed
fabric/src/main/java/.../fabric/ThrowableBlocksFabric.java        Fabric events
fabric/src/test/java/xyz/pyrehaven/throwableblocks/               ThrowablesTest, SettleTest, ThrowLightTest
neoforge/src/main/java/.../neoforge/ThrowableBlocksNeoForge.java  NeoForge events
build-logic/   shared Gradle conventions
tools/         LinkCheck.java (version link check), server-smoke.py (boots real servers per version)
build.gradle   merges the loader jars; linkCheck task
```
