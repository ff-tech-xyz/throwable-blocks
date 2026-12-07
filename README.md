# Throwable Blocks

Right-click the air while holding one of the blocks below, and you throw it. Aim at a block and you place it as normal. It's server-side: players join with a normal vanilla client, nothing to install.

## What you can throw (34 blocks by default)

- **Falling blocks:** sand, red sand, gravel, suspicious sand and gravel (when they carry no data), all 16 concrete powders, the three anvils, the dragon egg.
- **TNT:** goes off the moment it touches a block or hits someone, with no fuse running in flight (both can be changed in the config, see below).
- **Spikes:** pointed dripstone and the sulfur spike (26.2 and later). They point the way they fly and land pointing up or down, whichever is closer. Vanilla decides whether a spike can stay: pointing down onto an open floor it breaks and drops as an item.
- **Slime block:** bounces off everything, and anything thrown at a slime block bounces off it.
- **Honey block:** sticks where it hits.
- **Glowing blocks:** the end rod and the three froglights light up the air (and water) they fly through. The end rod turns to point along its flight.

Nothing else is throwable unless you add it to the config.

## How it plays

Everything a block does in flight comes from the block itself, so modded blocks added to the list work on their own:

- **Weight** comes from the block's hardness and sets its speed, damage, wall taps, hops and ice grip (see "Weight" below).
- **Light.** Any thrown block that gives off light when placed lights up the air (and water) it flies through, at its own level: froglights 15, the end rod 14, glowstone and sea lanterns 15 (if you add them), magma 3, a lit candle 3 per candle, the dragon egg 1. One light per block, no trail, gone when it lands. At most 32 lights at once, 4 per player; past that blocks fly unlit. `movingLight` in the config turns this off.
- **Turning.** A block with a direction or axis (logs, pillars, chains, pistons, observers, end rods, spikes, anvils, furnaces, doors, beds...) points the way it is going all along its flight, diagonals included, and lands turned to the nearest side or axis of the way it was last moving: logs lie along it, pistons and end rods face it, furnaces, anvils, doors and beds face the side it moves toward, spikes point up or down. A block only takes a value it allows (a hopper never faces up).
- **Smooth flight.** Turning blocks, and blocks whose model is shifted per block column (flowers, some modded blocks), are drawn with a vanilla block display so they glide instead of jittering. Every other block is just the vanilla falling block.
- **Vanilla damage.** Every block harder than gravel hurts by its weight, up to an anvil's 2 per block fallen (max 40). It is vanilla's own falling-block damage, so a landing anvil still wears down. A block that flies into someone drops right onto them.
- **Bounce, slide, settle.** Only slime really bounces: a thrown slime block bounces off anything, and any block bounces off slime (anvils never do). Everything else taps off a wall (at most a quarter block back, down to a pixel for anvils) and drops straight down it, and stops dead on the floor. Only ice (and anything as slippery) lets blocks slide, heavier blocks less. As soon as a block is on the ground somewhere that holds it, it's placed (on ice once it has stopped). If that spot won't hold it (a slab, a torch, a corner), it slides to the nearest spot that does, hopping only up a step or when stuck. If there's no spot nearby, it places or drops as an item like a vanilla falling block. Anything still flying after 15 s, or that leaves the world, drops as an item. Slime bounces and ice slides have a tiny random variation so piles spread out.
- **Honey.** A thrown honey block sticks to the first wall, ceiling or floor it hits, and anything thrown at a honey block sticks to it on any face. Honey wins over slime. Gravity blocks (sand, anvils...) stuck with nothing under them then fall like vanilla falling blocks.
- **Doors, beds and tall plants.** Added to the list, doors, beds, tall flowers (sunflower, lilac, rose bush, peony, pitcher plant), tall grass, large ferns and small dripleaf fly as their lower half (a bed as its foot) and land whole: both halves, a bed with its head the way it flew. They only land where both halves fit; if there's no such spot nearby, they drop as an item.
- **Held state.** A held block that carries a block state (lit candles, a lit redstone lamp) flies, glows and lands that way.
- **Plays fair.** Aim at a block and you place it like normal. A thrown block only lands where its thrower could build: spawn protection, the world border and adventure mode count (claim mods that use vanilla's own check too). If the thrower may not build there, or has logged off, it drops as an item instead. Thrown TNT explodes by vanilla's explosion rules. Concrete powder still hardens in water, adventure-mode players can't throw, and a player throws at most once every 0.5 s (placing blocks normally is never slowed down).

## Weight

Every block's weight comes from its own hardness (the time it takes to break): one mapping for every block, no per-block numbers. Weight runs from 1.0 (sand) to 3.0 (anvil), evenly in between:

| Hardness | Weight | Launch speed (blocks/tick) | Damage per block fallen (max 40) | Wall tap, at most | Hop (share of sand's) | Examples |
|---|---|---|---|---|---|---|
| below 0 (unbreakable) | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | bedrock |
| 0 to 0.5 | 1.0 | 1.2 | none | 1/4 block | all | sand, concrete powder, slime, honey, TNT, end rod, froglights, dirt |
| 0.55 | 1.25 | 0.96 | none | 1/4 block | 7/8 | |
| 0.6 | 1.5 | 0.8 | none | 1/4 block | 3/4 | gravel |
| 1.5 | 1.81 | 0.66 | 0.41 | 0.21 block | 0.60 | pointed dripstone, stone |
| 3 | 2.32 | 0.52 | 1.09 | 0.15 block | 0.34 | dragon egg |
| 5 and up | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | anvils, obsidian |

- Launch speed is 1.2 divided by the weight. Damage is none up to weight 1.5, then rises evenly to the anvil's 2 per block at weight 3.0. Hops get lower the heavier the block, and a block only goes for a spot a step up if its hop still clears a block (up to weight about 1.6).
- Heavy blocks (weight 3.0) never bounce off slime, never hop and slide at most about half a block on ice.
- Special cases are behaviour only, never numbers: slime bounces, honey sticks, TNT is primed, anvils wear down.

## Config

`config/throwable-blocks.json` is written with the defaults the first time the server starts, and read each time it starts. There are no commands; restart the server after editing it.

```json
{
  "sneakToThrow": false,
  "disableTntFuse": true,
  "tntExplodeOnImpact": true,
  "movingLight": true,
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
- **`movingLight`** (default `true`): glowing blocks light up the air they fly through. `false` turns that off: no light blocks are placed at all.
- **`throwableBlocks`**: the blocks you can throw, starting with the 34 above. Remove one and it can't be thrown any more; an empty list turns throwing off. Add any other block id, modded ones too, and it flies by its own properties: weight and damage from its hardness, light from its own light level, turned to its flight. The special ones (TNT, slime, honey) keep their own behaviour as long as they are in the list; their weight and damage come from their hardness like any other block.
- Any block can be added, but some don't work well thrown, and the log says so once for each at start-up: crops and plants that need special ground (wheat and other crops, stems, nether wart, cocoa, sugar cane, the pitcher crop), water plants (seagrass, tall seagrass, kelp), and two-block blocks other than the ones above. They stay throwable; they just usually drop as an item where they can't stay.
- A missing key takes its default; an unknown key is ignored with a warning in the log. Unknown block ids are skipped with a warning (built-in ones a version doesn't have, like the sulfur spike on 26.1, are skipped quietly). If the file isn't valid JSON, or a key has the wrong type (e.g. `"yes"` instead of `true`), the defaults are used and the file is left as it is so you can fix it.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
