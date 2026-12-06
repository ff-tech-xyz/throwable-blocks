# Throwable Blocks

Right-click the air while holding one of the blocks below, and you throw it. Aim at a block and you place it as normal. It's server-side: players join with a normal vanilla client, nothing to install.

## What you can throw (33 blocks by default)

- **Falling blocks:** sand, red sand, gravel, suspicious sand and gravel (when they carry no data), all 16 concrete powders, the three anvils, the dragon egg.
- **TNT:** goes off the moment it touches a block or hits someone (4 s fuse at the latest).
- **Pointed dripstone:** flies point-down, hurts like a falling stalactite and shatters on landing. It flies smoothly (drawn with a vanilla block display, so it doesn't jitter sideways the way a vanilla falling dripstone does).
- **Slime block:** bounces off everything, and anything thrown at a slime block bounces off it.
- **Glowing blocks:** glowstone, sea lantern and the three froglights light up the air (and water) they fly through. The light moves with the block, one light per block, no trail, and it's gone when the block lands.

Nothing else is throwable unless you add it to the config.

## How it plays

- **Vanilla damage.** Anvils (2 per block fallen) and dripstone (6 per block) hurt exactly as they do when they fall in vanilla; other blocks don't hurt. A block that flies into someone drops right onto them.
- **Bounce, slide, settle.** Only slime really bounces: a thrown slime block bounces off anything, and any block bounces off slime (anvils never do). Everything else just taps off a wall (a fifth of its speed back, at most a quarter block, a pixel for anvils) and drops straight down it, and stops dead on the floor, no bounce, no slide. Only ice (and anything as slippery) lets blocks slide; anvils barely, about half a block. Blocks stick to honey. As soon as a block is on the ground somewhere that holds it, it's placed (on ice once it has stopped); if that spot won't hold it, it moves to the nearest one that does, and if there isn't one it places or drops as an item like a vanilla falling block. Anything still flying after 15 s drops as an item. Slime bounces and ice slides have a tiny random variation so piles spread out.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, adventure-mode players can't throw, and there's a 0.5 s cooldown between throws.

## Config

`config/throwable-blocks.json` is written with the defaults the first time the server starts, and read each time it starts. There are no commands; restart the server after editing it.

```json
{
  "sneakToThrow": false,
  "throwableBlocks": [
    "minecraft:sand",
    "minecraft:red_sand",
    ...
  ]
}
```

- **`sneakToThrow`** (default `false`): when `true`, only sneak + right-click throws, and a plain right-click never does.
- **`throwableBlocks`**: the blocks you can throw, starting with the 33 above. Remove one and it can't be thrown any more; an empty list turns throwing off. Add any other block id, modded ones too, and it flies like sand: light, no damage, no light. The 33 keep their own behaviour (TNT, dripstone, anvils, slime, glowing blocks) as long as they are in the list.
- Unknown block ids are skipped with a warning in the log. If the file isn't valid JSON, the defaults are used and the file is left as it is so you can fix it.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
