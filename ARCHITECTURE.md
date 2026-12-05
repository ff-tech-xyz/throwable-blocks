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
│       │   │   # Start-up and wiring: the Registrar each loader implements, config load,
│       │   │   # use-item hook, /throwableblocks reload. No gameplay rules, no loader classes.
│       │   ├── Config.java
│       │   │   # The one config owner: schema (8 settings per block), defaults (every falling block
│       │   │   # but scaffolding, plus TNT), reading, checking, writing, the live value, and the
│       │   │   # seconds/speed maths.
│       │   ├── ThrowableList.java
│       │   │   # Turns config block ids into blocks once registries are ready; the only answer to
│       │   │   # "can this block be thrown, and with what weight and damage?".
│       │   ├── Thrower.java
│       │   │   # The one place a block leaves the hand: checks, point-down spike state, spawn spot,
│       │   │   # switching on vanilla fall damage, launch, sound, vanilla item cooldown, using up the item.
│       │   ├── Settle.java
│       │   │   # How a thrown falling block comes to rest: wall/floor/ceiling bounces (slime aware),
│       │   │   # floor-slipperiness slide, honey sticking, hop toward a placeable spot, vanilla's
│       │   │   # placement checks, and holding vanilla's in-air timeout while it settles.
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
│           │   # Defaults (vanilla damage numbers, movement feel), every block setting, sparse files,
│           │   # block list replacement, maths, error messages, reload safety.
│           ├── SettleTest.java
│           │   # Slide distance on stone vs ice, weight and slide effects, bounce shares and cut-off.
│           └── DefaultBlocksTest.java
│               # Defaults match the real game's falling blocks (minus scaffolding, plus TNT); spikes
│               # fly point-down; unknown ids are skipped.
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
│   ├── CONFIGURATION.md
│   │   # Every setting in plain words.
│   └── throwable-blocks-config.json
│       # The default config file; a test proves it equals Config.defaults().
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
