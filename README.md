# Throwable Blocks

Sneak and right-click the air while holding one of the blocks below, and you throw it. A plain right-click places or uses the block as normal. It's server-side: players join with a normal vanilla client, nothing to install.

## What you can throw (33 blocks)

- **Falling blocks:** sand, red sand, gravel, suspicious sand and gravel (when they carry no data), all 16 concrete powders, the three anvils, the dragon egg.
- **TNT:** goes off the moment it touches a block or hits someone (4 s fuse at the latest).
- **Pointed dripstone:** flies point-down, hurts like a falling stalactite and shatters on landing.
- **Slime block:** bounces off everything.
- **Glowing blocks:** glowstone, sea lantern and the three froglights light up the air (and water) they fly through. The light moves with the block, one light per block, no trail, and it's gone when the block lands.

Nothing else is throwable.

## How it plays

- **Vanilla damage.** Anvils (2 per block fallen) and dripstone (6 per block) hurt exactly as they do when they fall in vanilla; other blocks don't hurt. A block that flies into someone drops right onto them.
- **Bounce, slide, settle.** Blocks bounce a little off what they hit (a lot off slime), slide along the ground (much further on ice) and stick to honey. Anvils are heavy: short throws, no bounce. A block only places once it has stopped somewhere that holds it, and moves to the nearest spot that does; if there isn't one, it places or drops as an item like a vanilla falling block. Anything still flying after 15 s drops as an item.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, adventure-mode players can't throw, and there's a 0.5 s cooldown between throws.
- **No config, no commands.**

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
