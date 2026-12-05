# Throwable Blocks

Right-click the air while holding sand, gravel, concrete powder, an anvil, pointed dripstone or TNT, and you throw it. It's server-side: players join with a normal vanilla client, nothing to install.

- **Every falling block by default.** That's sand, red sand, gravel, suspicious sand and gravel, all 16 concrete powders, the three anvils, the dragon egg, pointed dripstone and sulfur spikes (26.2+). Scaffolding is left out.
- **Impact TNT.** Thrown TNT goes off the moment it touches a block or hits someone.
- **Vanilla damage.** Anvils and stalactites hurt exactly as when they fall in vanilla (same maths, same code), and other blocks don't. A block that flies into someone drops right onto them. Dripstone and sulfur spikes fly point-down.
- **Everything per block.** Weight, damage, slide, bounce, slime bounce, honey and shattering can be set for each block, including any block you add.
- **Any block you like.** Add any block id to the config, modded ones included.
- **Bounce, slide, settle.** Thrown blocks bounce off walls and floors, slide along the ground (much further on ice), spring off slime and stick to honey. They only place once they've stopped somewhere that holds them, and hop to a better spot if needed, instead of breaking.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, and adventure-mode players can't throw.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Config

`config/throwable-blocks.json` is written on first start. Change it, then run `/throwableblocks reload` (operators only). See [docs/CONFIGURATION.md](docs/CONFIGURATION.md).

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
