# Throwable Blocks structure

One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3, server-side only. `common/` holds all
gameplay and only uses vanilla Minecraft, compiled once against 26.3. `fabric/` and `neoforge/`
only wire each loader's events to `common/`. Mixins hook vanilla's falling block, primed TNT,
block display and `Entity`. The root build merges both loader jars into one, and `tools/LinkCheck.java` proves that
jar only uses game code present in every supported version. One small config file
(`config/throwable-blocks.json`, read once the server has started), no commands.

## Config
`Config` reads the file at SERVER_STARTED, when every mod's blocks are registered. A missing file
is written with the defaults; a broken one is logged and left alone, and the defaults are used.
`sneakToThrow` (default false) makes throwing need sneaking. `disableTntFuse` and
`tntExplodeOnImpact` (both default true) pick thrown TNT's `Thrower.TntMode`. `throwableBlocks` is the list of
throwable blocks, pre-filled with the 34 defaults in `Throwables.defaultIds()`. Every listed block gets its `Kind`
from `Kind.of(block)`: weight and damage from its hardness, no per-block numbers. Unknown ids are skipped: a warning, or
only a debug line for a built-in id the running version lacks (`Throwables.warnUnknown`; the sulfur
spike before 26.2, which is why it is an id string, never a `Blocks` field). The only special cases
are behaviour, by block: TNT priming when thrown, and the slime bounce and honey sticking, which are surface rules independent of the list. Nothing is thrown before the config has loaded.

## From the block's own properties
- **Weight** (`Throwables.Weight`, a number 1.0 to 3.0): `Weight.fromHardness(block.defaultDestroyTime())`,
  piecewise linear: below 0 (unbreakable) 3.0; up to 0.5 1.0; 0.5 to 0.6 up to 1.5; 0.6 to 5.0 up to
  3.0; 5.0 and up 3.0. `heavy()` is 3.0. Launch speed 1.2 / weight. Damage for every block
  (`Kind.of`): 0 up to 1.5, then evenly to 2 per block at 3.0, max 40, through vanilla's
  `setHurtsEntities` (`Thrower.hurtsEntities`), so vanilla's own anvil wear on landing still runs
  for anvils (hardness 5: weight 3.0, 2 per block). In `Settle`: wall-tap cap (`wallCap`) 0.25 up to 1.5, evenly down to 1/16 at
  3.0; ice grip by sqrt(weight), the half-block ice cap only for heavy; hop speed (`hopScale`) times
  (3 - weight) / 2; a block only searches a step up if its scaled step hop rises a full block
  (`climbs`, up to weight about 1.6); heavy never full-bounces or hops.
- **Light** (`Throwables.lightLevel(BlockState)`): the thrown state's own `getLightEmission()`, 0..15.
- **Turning** (`Orient.toFlight`): before the falling block is created, its state is turned to the
  launch velocity: `axis` the allowed axis the flight moves along most, and any direction property
  (`facing` of every kind, a spike's up/down `vertical_direction`) the allowed direction with the
  largest dot product with the flight. No per-block rules: a spike's thickness stays its default. Only allowed values; a tie keeps the current value; other properties untouched. Set once,
  vanilla places the entity's state as is. A pointable block's real state is re-turned to its
  velocity every tick (`ThrowDisplay.landFacing`), so it lands the way it was last moving.
- **Display** (`ThrowDisplay.wanted`): any thrown state with `hasOffsetFunction()` or that is pointable
  (`Orient.pointable`: a direction or `axis` property). A pointable block is shown in its base pose
  (`Orient.base`: directions up, axis vertical) and rotated onto its velocity (see below).

## Throw to land
1. Right-click the air (with sneaking, if `sneakToThrow` is on) holding a block from the config list.
2. `Thrower` checks it, spawns a vanilla falling block (or primed TNT) in front of the eyes, launches it.
   TNT follows `Thrower.tntMode(disableTntFuse, tntExplodeOnImpact)`, kept in `ThrownState`:
   HELD_FUSE_IMPACT (default) and FUSE_AND_IMPACT are primed TNT that explodes on impact (4 s fuse
   only in the latter), FUSE_ONLY is vanilla primed TNT with an 80-tick fuse, PLAIN_BLOCK is a
   plain falling `minecraft:tnt` block (weight 1.0 from its hardness, Settle rules, no priming sound). The launch
   velocity is worked out first, the falling block's state is turned to it (`Orient`), then the
   entity is created with that state; its light level is that state's own.
3. Each tick, before vanilla moves it, `Flight` handles hitting a mob/player and TNT's impact fuse
   (via `PrimedTntMixin`, only in the impact modes). In HELD_FUSE_IMPACT it first puts the fuse
   back to 80 so it never runs out, and at the 15 s limit removes the TNT and drops one TNT item.
4. After vanilla moves it, `Settle` handles what it hit. First honey (`Settle.sticks`): on a real collision this tick, if the thrown
   block is honey or it touches a honey face (any side, `touching` with the margin box), it stops dead
   and `stick` places it in its own cell when `stickyPlaceable` (replaceable, not a moving piston, and
   `canSurvive`; no "would keep falling" check, so it may hang unsupported). Honey beats slime both
   ways and comes before every bounce, wall-tap, floor, ice, jitter and settle-slide rule. A gravity
   block stuck unsupported then falls as a vanilla falling block (not prevented). If the cell can't
   take it, the normal rules run. A full bounce
   (slime's 0.8 share) only when the thrown block or the face it hit is slime, never for heavy
   blocks. Any other wall: a tiny tap back (a fifth of the speed, at most `wallCap`: 0.25 block,
   down to 1/16 for heavy), remembered in `ThrownState` so the next tick drops all sideways speed and it falls
   straight down. Any other floor or ceiling: no bounce. On the ground it only slides on ice
   (floor friction above 0.9), with grip by weight and heavy blocks cut to about half a block; on
   any other floor sideways speed goes to 0. `Jitter` adds a tiny random variation (1/16 block,
   the block's own random): a sideways kick on every slime bounce and a small turn each tick while
   sliding on ice; wall taps and floor landings get none.
5. At vanilla's "has it landed?" check, `Settle` says yes as soon as the block is not going up
   and its spot can hold it (on ice only once it has stopped). If the spot can't, it picks the
   nearest one that can (at random between equally near ones) once and remembers it in
   `ThrownState`, then settle-slides there: y 0 (gravity only), 0.1 to 0.2 blocks a tick, capped to
   the distance left so it never overshoots; the floor and wall-tap rules are off while it does,
   and on ice it doesn't wait to stop. The spot is only picked again when it stops holding the
   block or is out of reach (or a heavy block is stuck). A non-heavy block hops (the old small hop
   scaled by `hopScale`) only for a step up or after 3 ticks moving under 0.01 block, then slides
   again; only blocks that `climbs` look a step up; heavy blocks never hop. A slime bounce forgets the spot. No spot: it hands it to vanilla. 15 s limit.
6. Vanilla does the rest: damage, placing (or breaking and dropping a block that can't survive there, such as a spike pointing down onto an open floor), exploding.

## Display for column-offset and pointable blocks
A vanilla client draws a falling block with the random model offset of the block column it is in,
so a thrown block whose model has one (`hasOffsetFunction()`: spikes, flowers, modded
offset blocks) would jump sideways every column, and a block that points should tilt with its flight. So `ThrowDisplay` draws it with a vanilla
`block_display` instead (never waterlogged, teleport_duration 2 ticks so it glides, tag
`throwableblocks_display`). A pointable block is shown in its base pose and, at the end of every tick, its
transformation is set to the rotation `rotationFor` that turns its pointing direction onto its velocity
(shortest arc; a half turn about X when exactly opposite), with the translation `translationFor` =
(0, 0.5, 0) - rotation * (0.5, 0.5, 0.5) so it turns about the block's centre; interpolation_duration 2 and
start_interpolation 0 let the client smooth it. It is only sent when the turn is over a degree from the
last one sent (so at most one transformation update per tick, usually fewer), and a nearly still block (under
0.01 blocks per tick) keeps its last rotation. Blocks with neither an offset nor a direction have no display and are drawn as the falling block. It is added just
before the falling block, and the falling block's spawn packet (`getAddEntityPacket`, the
`Block.getId` call wrapped) then says air, so clients draw nothing for the real entity; the real
one still does all flying, damage and landing. At the end of every falling-block tick the
display is moved to it. It is removed with the falling block (any removal, via `Entity.setRemoved`),
when it stops ticking, on chunk unload and on server stop; if it goes missing while the block still
flies, a new one is made. Displays are never saved (`Entity.shouldBeSaved` and `Entity.save` answer
false for them), and one that finds its falling block gone removes itself on its own tick. A thrown
block loaded from disk is just a vanilla falling block and is drawn normally.

## Dynamic light
Any thrown block whose state gives off light (froglights 15, end rod 14, glowstone and sea lantern 15 if added, magma 3,
lit candles, modded light blocks...) carries that level while it flies. At the end of each
tick `ThrowLight` puts one `minecraft:light` block in the cell the block is in (air or a water
source only) and removes the previous one in the same tick, so there is never a trail. Lights are
also removed on landing, when the block stops ticking (its chunk is about to unload: the player
left), on entity removal, chunk unload and server stop; caps are 32 total, 4 per player.

## Tree
```text
common/src/main/java/xyz/pyrehaven/throwableblocks/
  ThrowableBlocks.java   start-up wiring (Registrar), config load at server start, use-item hook
  Config.java            config/throwable-blocks.json: sneakToThrow, TNT options, throwableBlocks; parse, write, load
  Throwables.java        the 34 default blocks, the table built from the config, kind (weight, damage) from hardness, light level, surface rules
  Thrower.java           leaves the hand: sneak gate, checks, TNT mode, launch, turn, spawn, sound, cooldown
  Orient.java            turns the thrown state to its flight (axis, any direction property); pointable, base pose
  Flight.java            hit a mob/player, TNT impact, held fuse, held-fuse timeout
  Settle.java            slime bounce, wall tap and hop by weight, ice slide, honey, landing, settle slide/hop, timeout
  Jitter.java            tiny random kick, turn and tie pick (1/16 block) so piles spread out
  ThrowLight.java        moving light block, caps, cleanup
  ThrowDisplay.java      block_display that draws thrown column-offset and pointable blocks, turns them, follow, cleanup
  DisplayEntity.java     interface the Entity mixin adds: a display's falling block (never saved)
  ThrownState.java       in-flight state: thrower, hit flag, wall-tap flag, TNT mode, settle spot, light level and handle, display (not saved)
  ThrownEntity.java      interface the Entity mixin adds to carry ThrownState
  mixin/
    BlockDisplayInvoker.java        block display's private block-state setter
    DisplayInvoker.java             display's private transformation, interpolation and teleport-duration setters
    DisplayMixin.java               a display with no falling block removes itself
    EntityDisplayMixin.java         display owner field on every entity; such entities are never saved
    EntityThrownMixin.java          ThrownState field on every entity; releases light and display on removal
    EntityTickingEndMixin.java      releases light and display when a thrown block stops ticking (before unload)
    FallingBlockEntityInvoker.java  vanilla's private falling-block constructor
    FallingBlockEntityMixin.java    Flight/Settle hooks, light and display follow at tick return, air spawn packet while a display draws it
    PrimedTntMixin.java             Flight hook for thrown TNT (held fuse, timeout cancels the tick)
common/src/main/resources/throwable-blocks.mixins.json   the mixins, fail-closed
fabric/src/main/java/.../fabric/ThrowableBlocksFabric.java        Fabric events
fabric/src/test/java/xyz/pyrehaven/throwableblocks/               ThrowablesTest, ConfigTest, ThrowerTest, OrientTest, FlightTest, SettleTest, JitterTest, ThrowLightTest, ThrowDisplayTest
neoforge/src/main/java/.../neoforge/ThrowableBlocksNeoForge.java  NeoForge events
build-logic/   shared Gradle conventions
tools/         LinkCheck.java (version link check), server-smoke.py (boots real servers per version)
build.gradle   merges the loader jars; linkCheck task
```
