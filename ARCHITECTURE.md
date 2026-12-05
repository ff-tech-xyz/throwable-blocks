# Throwable Blocks 1.0.0 Structure

One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3. The annotated tree is the complete
source-controlled shape. Gameplay lives in `common/` and only uses vanilla Minecraft, compiled once
against 26.3. `fabric/` and `neoforge/` hold only each loader's start-up and event wiring. The root
build merges both loader jars into one file, and `tools/LinkCheck.java` proves that file only uses
game code present in every supported version.

How a throw works: right-click the air → `Thrower` checks the held block against `ThrowableList`,
spawns a vanilla falling block (or lit TNT) in front of the eyes and launches it → each tick the
mixins hand thrown ones to `Flight` (hitting someone, TNT's impact fuse) before they move, and
falling blocks to `Settle` after they move (bounce, slide, honey) and at vanilla's "has it landed?"
check (only once stopped somewhere placeable, otherwise hop) → vanilla does the rest (flying,
damage, placing, shattering, exploding).

```text
throwable-blocks/
├── common/
│   ├── build.gradle
│   │   # Vanilla-only compile (NeoForm 26.3) that the loader projects take their sources from.
│   └── src/main/
│       ├── java/xyz/pyrehaven/throwableblocks/
│       │   ├── ThrowableBlocks.java
│       │   │   # Start-up and wiring: the Registrar each loader implements, config load at server
│       │   │   # start, use-item hook, /throwableblocks reload. No gameplay rules, no loader classes.
│       │   ├── Config.java
│       │   │   # The one config owner: schema (8 settings per block), reading, checking, the compact
│       │   │   # one-line-per-block file format, the live value, and the seconds/speed maths.
│       │   ├── DefaultBlocks.java
│       │   │   # Builds the default block list from the running game: every vanilla full block and
│       │   │   # falling block (not scaffolding), with weight/bounciness from vanilla's material
│       │   │   # (note-block instrument) and mining time; slime bouncy, honey sticky.
│       │   ├── ThrowableList.java
│       │   │   # Turns config block ids into blocks once registries are ready; the only answer to
│       │   │   # "can this block be thrown, and how?" and "how bouncy/sticky is this surface?".
│       │   ├── Thrower.java
│       │   │   # The one place a block leaves the hand: checks, point-down spike state, spawn spot,
│       │   │   # switching on vanilla fall damage, launch, sound, vanilla item cooldown, using up the item.
│       │   ├── Settle.java
│       │   │   # How a thrown falling block comes to rest: bounces as bouncy as the surface hit (none
│       │   │   # for heavy blocks), floor-slipperiness slide, sticky surfaces, hop (light) or slide
│       │   │   # (heavy) toward a placeable spot, vanilla's placement checks, and holding vanilla's
│       │   │   # in-air timeout while it settles.
│       │   ├── Flight.java
│       │   │   # Per-tick behaviour of thrown entities: stop and drop onto the first mob or player
│       │   │   # in the way; TNT impact fuse. Damage and everything else is vanilla's code.
│       │   ├── ThrownEntity.java
│       │   │   # Interface the mixins add to falling blocks and primed TNT to carry ThrownState.
│       │   ├── ThrownState.java
│       │   │   # Immutable in-flight value: thrower and already-hit flag. Not saved.
│       │   └── mixin/
│       │       ├── FallingBlockEntityInvoker.java
│       │       │   # Opens vanilla's private falling-block constructor (fall() would erase the
│       │       │   # block at the spawn spot).
│       │       ├── FallingBlockEntityMixin.java
│       │       │   # Holds ThrownState on falling blocks; calls Flight at the start of tick, Settle right
│       │       │   # after move(), and wraps vanilla's onGround() check (thrown blocks only).
│       │       └── PrimedTntMixin.java
│       │           # Holds ThrownState on primed TNT; calls Flight at the start of tick.
│       └── resources/
│           ├── throwable-blocks.mixins.json
│           │   # Declares the three mixins, fail-closed (both loaders).
│           └── assets/throwable-blocks/icon.png
│               # Mod icon.
├── fabric/
│   ├── build.gradle
│   │   # Loom build of common + Fabric start-up, Fabric API, and the JUnit suite.
│   └── src/
│       ├── main/
│       │   ├── java/xyz/pyrehaven/throwableblocks/fabric/ThrowableBlocksFabric.java
│       │   │   # Fabric start-up: UseItemCallback, command registration, server-started hook.
│       │   └── resources/fabric.mod.json
│       │       # Fabric metadata (expanded from gradle.properties).
│       └── test/java/xyz/pyrehaven/throwableblocks/
│           ├── ConfigTest.java
│           │   # Compact file round trip, {} meaning, every block setting, heavy threshold, maths,
│           │   # error messages (incl. old setting names), reload safety.
│           ├── SettleTest.java
│           │   # Slide distance on stone vs ice, weight and slide effects, bounce shares and cut-off.
│           └── DefaultBlocksTest.java
│               # Default list covers every full and falling vanilla block (no awkward shapes), material
│               # feel, vanilla damage and shattering, point-down spikes, throwable vs surface lookup.
├── neoforge/
│   ├── build.gradle
│   │   # ModDevGradle build of common + NeoForge start-up.
│   └── src/main/
│       ├── java/xyz/pyrehaven/throwableblocks/neoforge/ThrowableBlocksNeoForge.java
│       │   # NeoForge start-up: RightClickItem, RegisterCommandsEvent, ServerStartedEvent.
│       └── resources/META-INF/neoforge.mods.toml
│           # NeoForge metadata (expanded from gradle.properties); server-side only display test.
├── build-logic/
│   # Shared Gradle conventions (multiloader-common / multiloader-loader), same as Happy Artillery.
├── docs/
│   └── CONFIGURATION.md
│       # Every setting in plain words, how landing works, and how the default list is built.
├── tools/
│   ├── LinkCheck.java
│   │   # Checks the merged jar links against each supported Minecraft version.
│   └── server-smoke.py
│       # Boots a real Fabric and NeoForge server per version with the jar and checks the hooks applied.
├── build.gradle            # Merges the loader jars into one; linkCheck task.
├── settings.gradle
├── gradle.properties       # Versions, ids and the one-sentence description.
├── AGENTS.md
├── ARCHITECTURE.md
├── CHANGELOG.md
├── LICENSE
└── README.md
```
