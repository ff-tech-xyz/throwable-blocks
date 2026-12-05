# Throwable Blocks

Sneak and right-click the air while holding a block, and you throw it (a plain right-click places or uses it as normal): sand, stone, wood, wool, anvils, pointed dripstone, TNT... It's server-side: players join with a normal vanilla client, nothing to install.

- **Every full block by default.** Every vanilla full-size block plus every falling block (except scaffolding) can be thrown, each with a feel that fits what it's made of. Odd shapes like doors and torches are left out.
- **Impact TNT.** Thrown TNT goes off the moment it touches a block or hits someone.
- **Vanilla damage.** Anvils and stalactites hurt exactly as when they fall in vanilla (same maths, same code), and other blocks don't. A block that flies into someone drops right onto them. Dripstone and sulfur spikes fly point-down.
- **Simple config.** One short line per block, listing only what's different: `"minecraft:stone": { "weight": 2.5 }`, `"minecraft:slime_block": { "bouncy": 0.8 }`, `"minecraft:honey_block": { "sticky": true }`. Any block can be bouncy or sticky, and any block can be added.
- **Any block you like.** Add any block id to the config, modded ones included.
- **Bounce, slide, settle.** Thrown blocks bounce off what they hit (a lot off slime), slide along the ground (much further on ice) and stick to honey. Heavy blocks like stone and anvils don't bounce. Blocks only place once they've stopped somewhere that holds them, and move to a better spot if needed, instead of breaking.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, and adventure-mode players can't throw.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Config

`config/throwable-blocks.json` is written the first time a world or server starts. Change it, then run `/throwableblocks reload` (operators only). See [docs/CONFIGURATION.md](docs/CONFIGURATION.md).

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
