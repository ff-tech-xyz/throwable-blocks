# Throwable Blocks

Right-click the air while holding one of the blocks below, and you throw it. Aim at a block and you place it as normal. It's server-side: players join with a normal vanilla client, nothing to install.

## What you can throw (33 blocks by default)

- **Falling blocks:** sand, red sand, gravel, suspicious sand and gravel (when they carry no data), all 16 concrete powders, the three anvils, the dragon egg.
- **TNT:** goes off the moment it touches a block or hits someone, with no fuse running in flight (both can be changed in the config, see below).
- **Pointed dripstone:** flies point-down, hurts like a falling stalactite and shatters on landing. It flies smoothly (drawn with a vanilla block display, so it doesn't jitter sideways the way a vanilla falling dripstone does).
- **Slime block:** bounces off everything, and anything thrown at a slime block bounces off it.
- **Glowing blocks:** glowstone, sea lantern and the three froglights light up the air (and water) they fly through. The light moves with the block, one light per block, no trail, and it's gone when the block lands.

Nothing else is throwable unless you add it to the config.

## How it plays

- **Vanilla damage.** Anvils (2 per block fallen) and dripstone (6 per block) hurt exactly as they do when they fall in vanilla; other blocks don't hurt. A block that flies into someone drops right onto them.
- **Bounce, slide, settle.** Only slime really bounces: a thrown slime block bounces off anything, and any block bounces off slime (anvils never do). Everything else just taps off a wall (a fifth of its speed back, at most a quarter block, a pixel for anvils) and drops straight down it, and stops dead on the floor, no bounce, no slide. Only ice (and anything as slippery) lets blocks slide; anvils barely, about half a block. Blocks stick to honey. As soon as a block is on the ground somewhere that holds it, it's placed (on ice once it has stopped). If that spot won't hold it (a slab, a torch, a corner), it picks the nearest spot that does once and slides there along the ground, slowing down so it stops on the spot instead of overshooting, and dropping off an edge if the spot is lower. It only hops when it can't slide: the spot is a step up, or it is stuck against a wall (anvils never hop). It keeps the same spot until it gets there, so it doesn't bounce from corner to corner. If there's no spot nearby, it places or drops as an item like a vanilla falling block. Anything still flying after 15 s drops as an item. Slime bounces and ice slides have a tiny random variation so piles spread out.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, adventure-mode players can't throw, and there's a 0.5 s cooldown between throws.

## Weight

Every block's weight comes from its own hardness (the time it takes to break), so modded blocks work on their own. Weight runs from 1.0 (sand) to 3.0 (anvil) and sets everything below, evenly in between:

| Hardness | Weight | Launch speed (blocks/tick) | Damage per block fallen (max 40) | Wall tap, at most | Hop | Examples |
|---|---|---|---|---|---|---|
| below 0 (unbreakable) | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | bedrock |
| 0 to 0.5 | 1.0 | 1.2 | none | 1/4 block | as before | sand, concrete powder, suspicious sand and gravel, dirt, glowstone, sea lantern, froglights |
| 0.55 | 1.25 | 0.96 | none | 1/4 block | 7/8 | |
| 0.6 | 1.5 | 0.8 | none | 1/4 block | 3/4 | gravel |
| 1.5 | 1.81 | 0.66 | 0.41 | 0.21 block | 0.60 | stone |
| 3 | 2.32 | 0.52 | 1.09 | 0.15 block | 0.34 | dragon egg |
| 5 and up | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | obsidian |

- Weight goes up steeply from 1.0 at hardness 0.5 to 1.5 at 0.6 (so sand and gravel stay as they were), then evenly to 3.0 at 5.
- Launch speed is 1.2 divided by the weight. Damage is none up to 1.5, then rises evenly to the anvil's 2 per block at 3.0. The wall tap cap goes from 1/4 block at 1.5 down to 1/16 at 3.0. The hop is the old hop times (3 - weight) / 2, and a block only goes for a spot a step up if its hop still clears a block (up to weight about 1.6, hardness about 0.9). Ice grip grows with the weight.
- Heavy blocks (weight 3.0: hardness 5 and up, or unbreakable) never bounce off slime, never hop and slide at most about half a block on ice.
- **Special cases** (built-in blocks, whatever their hardness): the three anvils are heavy with vanilla anvil damage (2 per block, max 40, and vanilla's own anvil wear on landing); slime is 1.0 and keeps its full bounce; TNT is 1.5; pointed dripstone is 1.5, hurts like a falling stalactite (6 per block, max 40) and shatters.

## Config

`config/throwable-blocks.json` is written with the defaults the first time the server starts, and read each time it starts. There are no commands; restart the server after editing it.

```json
{
  "sneakToThrow": false,
  "disableTntFuse": true,
  "tntExplodeOnImpact": true,
  "throwableBlocks": [
    "minecraft:sand",
    "minecraft:red_sand",
    ...
  ]
}
```

- **`sneakToThrow`** (default `false`): when `true`, only sneak + right-click throws, and a plain right-click never does.
- **`disableTntFuse`** (default `true`): thrown TNT's fuse doesn't run in flight. With impact on, TNT that never touches anything (thrown into the void) drops as a TNT item after 15 s instead of exploding.
- **`tntExplodeOnImpact`** (default `true`): thrown TNT explodes the moment it touches a block or hits someone.

  | `disableTntFuse` | `tntExplodeOnImpact` | Thrown TNT |
  |---|---|---|
  | `true` | `true` | Primed, explodes on impact, the fuse never runs out (the default). |
  | `false` | `true` | Primed, explodes on impact or after the 4 s fuse, whichever comes first. |
  | `false` | `false` | Vanilla primed TNT: flies, lands and rolls, explodes when the 4 s fuse runs out. |
  | `true` | `false` | Not primed: flies like any other block and lands as a TNT block. |

  Only TNT thrown with this mod is affected; TNT lit any other way is vanilla.
- **`throwableBlocks`**: the blocks you can throw, starting with the 33 above. Remove one and it can't be thrown any more; an empty list turns throwing off. Add any other block id, modded ones too, and it flies like sand: light, no damage, no light. The 33 keep their own behaviour (TNT, dripstone, anvils, slime, glowing blocks) as long as they are in the list.
- A missing key takes its default. Unknown block ids are skipped with a warning in the log. If the file isn't valid JSON, or a key has the wrong type (e.g. `"yes"` instead of `true`), the defaults are used and the file is left as it is so you can fix it.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
