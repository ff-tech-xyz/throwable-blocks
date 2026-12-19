# Throwable Blocks structure

A short map of the code. What the mod does for players is in README.md; the details of each rule
live in the javadoc of the class that owns it.

One jar for Fabric and NeoForge, Minecraft 26.1 to 26.4, server-side only. `common/` holds all
gameplay and only uses vanilla Minecraft, compiled once against 26.3. `fabric/` and `neoforge/`
only wire each loader's events to `common/`. The root build merges both loader jars into one, and
`tools/LinkCheck.java` proves that jar only uses game code present in every supported version.

## Flow of a throw
1. `ThrowableBlocks` gets the use-item event; `Thrower` checks the player and the config list,
   applies the held stack's block state, turns it to the launch velocity (`Orient`), spawns a
   vanilla falling block (or primed TNT) carrying a `ThrownState`, attaches a display
   (`ThrowDisplay`) and a light (`ThrowLight`) if wanted, then plays the sound, notes the throw time
   and uses up the item (only if the spawn succeeded).
2. Each tick, `FallingBlockEntityMixin` / `PrimedTntMixin` call `Flight` before vanilla moves it
   (hitting someone, TNT impact and held fuse), `Bounce` right after (honey via `Surface`, slime,
   wall taps, floor and ice), `Orient.keepTurned` (lands the way it was last moving), `Landing` at
   vanilla's "has it landed?" check (with `SettleSlide` when its spot can't hold it), and at the end
   of the tick `ThrowLight` and `ThrowDisplay` follow it.
3. Every placement goes through `Landing.allowed` (the thrower is online and may build there);
   otherwise it drops as an item. Two-block blocks (half / bed part) are placed only by `Landing`,
   both halves through the block's own `setPlacedBy`.

## Classes
```text
common/src/main/java/xyz/pyrehaven/throwableblocks/
  ThrowableBlocks.java  start-up wiring (Registrar), config load at server start, use-item hook
  Config.java           config/throwable-blocks.json: parse, write, load, unknown-key warnings
  Throwables.java       the 34 default ids, the table built from the config, weight/damage from hardness, light level, may-not-work warnings
  Thrower.java          the throw: checks, held state, TNT mode, launch, spawn, per-player throw spacing
  Orient.java           turns a state to a velocity (axis, any direction property); pointable, base pose
  Flight.java           before the move: hit a mob/player, TNT impact, held fuse
  Bounce.java           after the move: slime bounce, wall tap (wallCap), floor
  Surface.java          ice grip and honey sticking
  Landing.java          has it landed, placing (incl. two-block blocks), thrower permission, 15 s limit
  SettleSlide.java      spot search, slide and hop when the landing spot can't hold the block
  Jitter.java           tiny random kick/turn/tie pick so piles spread out (pure maths)
  ThrowLight.java       one moving minecraft:light per glowing block, caps, cleanup (off with movingLight=false)
  ThrowDisplay.java     block_display for column-offset and pointable blocks, rotation, follow, cleanup (queued, discarded at tick end)
  ThrownState.java      in-memory flight state (thrower, flags, TNT mode, settle spot, light, display)
  ThrownEntity.java     interface the falling block / primed TNT mixins add to carry ThrownState
  DisplayEntity.java    interface BlockDisplayMixin adds: the falling block a display draws
  mixin/
    FallingBlockEntityMixin.java  ThrownState field and the tick hooks above; air spawn packet while a display draws it
    PrimedTntMixin.java           ThrownState field and the Flight hook for thrown TNT
    BlockDisplayMixin.java        display owner field; such displays are never saved
    DisplayMixin.java             a display whose falling block is gone is queued for discard
    EntityTickingEndMixin.java    releases light and display when a thrown block stops ticking (instanceof-gated)
    ChunkMapMixin.java            takes moving lights out of a chunk before it is saved
    *Invoker.java                 private vanilla setters and the falling-block constructor
fabric/src/main/java/.../fabric/ThrowableBlocksFabric.java        Fabric events
neoforge/src/main/java/.../neoforge/ThrowableBlocksNeoForge.java  NeoForge events
fabric/src/test/       unit tests (JUnit, fabric-loader-junit)
fabric/src/gametest/   Fabric GameTests, run by ./gradlew build (:fabric:runGameTest)
tools/                 LinkCheck.java (version link check), server-smoke.py (boots real servers per version)
build.gradle           merges the loader jars; linkCheck task
```
