# Throwable Blocks

Right-click the air while holding one of the blocks below, and you throw it. Aim at a block and you place it as normal. It's server-side: players join with a normal vanilla client, nothing to install.

## What you can throw (34 blocks by default)

- **Falling blocks:** sand, red sand, gravel, suspicious sand and gravel (when they carry no data), all 16 concrete powders, the three anvils, the dragon egg.
- **TNT:** goes off the moment it touches a block or hits someone, with no fuse running in flight (both can be changed in the config, see below).
- **Spikes:** pointed dripstone and the sulfur spike (the sulfur spike only on Minecraft 26.2 and later; on 26.1 it is skipped). They are ordinary directional blocks: they point the way they fly like an end rod (tilting down as they fall) and land turned to up or down, whichever is closer to their last direction. Vanilla decides whether a spike can stay where it lands: pointing up it stands on a solid floor; pointing down it needs a solid block right above it, so on an open floor it breaks with vanilla's stalactite sound and drops as an item.
- **Slime block:** bounces off everything, and anything thrown at a slime block bounces off it.
- **Honey block:** sticks where it hits (see "Honey" below).
- **Glowing blocks:** the end rod and the three froglights light up the air (and water) they fly through (see "Light" below). The end rod turns to point along its flight.

Nothing else is throwable unless you add it to the config.

## How it plays

Everything a block does in flight comes from the block itself, so modded blocks added to the list work on their own:

- **Light.** Any thrown block that gives off light when placed lights up the air (and water) it flies through, at its own level: froglights 15, the end rod 14, glowstone and sea lanterns 15 (if you add them), magma 3, a lit candle 3 per candle, a lit redstone lamp 15, the dragon egg 1. The light moves with the block, one light per block, no trail, and it's gone when the block lands. At most 32 lights at once, 4 per player; past that blocks fly unlit.
- **Weight** comes from the block's hardness: speed, damage, wall taps, hops and ice grip (see "Weight" below).
- **Turning.** A block with a direction or axis (logs, pillars, chains, pistons, observers, end rods, spikes, anvils, furnaces...) points the way it is going, all the way along its flight, diagonals included: thrown in a high arc it starts pointing forward and tilts down smoothly as it falls. It is drawn with a block display that is turned every tick toward its velocity (about its centre, so it doesn't swing around). It lands turned to the nearest side or axis of the way it was last moving: logs, pillars and chains lie along it, pistons, observers, dispensers and end rods face it, furnaces and anvils face the side it moves toward (never up or down), spikes point up or down, whichever is closer. A block only ever takes a value it allows (a hopper never faces up); one that is nearly still keeps the way it was. Blocks without a direction (sand, gravel, slime, honey, TNT, froglights) are not turned and are drawn as the vanilla falling block.
- **Smooth flight.** A vanilla client draws a falling block shifted by the random offset of each block column it crosses for blocks whose model has one (flowers, some modded blocks), so they would jitter sideways. Those, and every block that turns, are drawn with a vanilla block display instead, so they glide. Every other block is just the vanilla falling block.
- **Vanilla damage.** Every block harder than gravel hurts by its weight, up to an anvil's 2 per block fallen (max 40): anvils 2, pointed dripstone about 0.41, the dragon egg about 1.09; sand, gravel, powders, slime, honey, TNT, the end rod and froglights don't hurt. The damage is vanilla's own falling-block damage, so a landing anvil still wears down (chipped, damaged) like a vanilla falling anvil. A block that flies into someone drops right onto them.
- **Bounce, slide, settle.** Only slime really bounces: a thrown slime block bounces off anything, and any block bounces off slime (anvils never do). Everything else just taps off a wall (a fifth of its speed back, at most a quarter block, down to a pixel for anvils and anything as heavy) and drops straight down it, and stops dead on the floor, no bounce, no slide. Only ice (and anything as slippery) lets blocks slide, heavier blocks less; anvils barely, about half a block. As soon as a block is on the ground somewhere that holds it, it's placed (on ice once it has stopped). If that spot won't hold it (a slab, a torch, a corner), it picks the nearest spot that does once and slides there along the ground, slowing down so it stops on the spot instead of overshooting, and dropping off an edge if the spot is lower. It only hops when it can't slide: the spot is a step up, or it is stuck against a wall. Heavier blocks hop lower, blocks too heavy to hop onto a step don't go for spots a step up, and heavy blocks never hop. It keeps the same spot until it gets there, so it doesn't bounce from corner to corner. If there's no spot nearby, it places or drops as an item like a vanilla falling block. Anything still flying after 15 s drops as an item. Slime bounces and ice slides have a tiny random variation so piles spread out.
- **Honey.** A thrown honey block sticks to the first wall, ceiling or floor it hits: it stops dead and is placed right there, even on a wall or hanging under a ceiling. Anything thrown at a honey block sticks to it the same way on any face (top, side or bottom): it's placed in the cell next to the honey, no bounce, tap or slide. Honey wins over slime: slime thrown at honey sticks, and honey thrown at slime sticks. If that cell can't take the block, it carries on as normal. Gravity blocks (sand, gravel, powders, anvils...) stuck with nothing under them then fall like vanilla falling blocks; honey itself stays put.
- **Plays fair with vanilla.** Aim at a block and you place it like normal. Concrete powder still hardens in water, adventure-mode players can't throw, and there's a 0.5 s cooldown between throws.

## Weight

Every block's weight comes from its own hardness (the time it takes to break), built-in or modded: one mapping for every block, no per-block numbers. Weight runs from 1.0 (sand) to 3.0 (anvil) and sets everything below, evenly in between:

| Hardness | Weight | Launch speed (blocks/tick) | Damage per block fallen (max 40) | Wall tap, at most | Hop (share of the old hop) | Examples |
|---|---|---|---|---|---|---|
| below 0 (unbreakable) | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | bedrock |
| 0 to 0.5 | 1.0 | 1.2 | none | 1/4 block | all | sand, concrete powder, suspicious sand and gravel, slime, honey, TNT, end rod, froglights, dirt |
| 0.55 | 1.25 | 0.96 | none | 1/4 block | 7/8 | |
| 0.6 | 1.5 | 0.8 | none | 1/4 block | 3/4 | gravel |
| 1.5 | 1.81 | 0.66 | 0.41 | 0.21 block | 0.60 | pointed dripstone, stone |
| 3 | 2.32 | 0.52 | 1.09 | 0.15 block | 0.34 | dragon egg |
| 5 and up | 3.0 (heavy) | 0.4 | 2 | 1/16 block | never | anvils, obsidian |

- Weight goes up steeply from 1.0 at hardness 0.5 to 1.5 at 0.6 (so sand and gravel stay as they were), then evenly to 3.0 at 5.
- Launch speed is 1.2 divided by the weight. Damage is none up to 1.5, then rises evenly to the anvil's 2 per block at 3.0. The wall tap cap goes from 1/4 block at 1.5 down to 1/16 at 3.0. The hop is the old hop times (3 - weight) / 2, and a block only goes for a spot a step up if its hop still clears a block (up to weight about 1.6, hardness about 0.9). Ice grip grows with the weight.
- Heavy blocks (weight 3.0: hardness 5 and up, or unbreakable) never bounce off slime, never hop and slide at most about half a block on ice.
- **Special cases are behaviour only**, never weight, speed or damage: slime gives a full bounce (unless the block is heavy); honey sticks; TNT is primed and follows the TNT options; anvils wear down on landing the vanilla way. Their numbers come from the table like any block: anvils (hardness 5) are heavy with 2 per block, max 40; slime, honey, TNT and the end rod (0) are 1.0 and harmless; pointed dripstone (1.5) is 1.81 with 0.41 per block, max 40.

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
- **`throwableBlocks`**: the blocks you can throw, starting with the 34 above. Remove one and it can't be thrown any more; an empty list turns throwing off. Add any other block id, modded ones too, and it flies by its own properties: weight and damage from its hardness, light from its own light level, turned to its flight. The special ones (TNT, slime, honey) keep their own behaviour as long as they are in the list; their weight and damage come from their hardness like any other block.
- A missing key takes its default. Unknown block ids are skipped with a warning in the log (built-in ones a version doesn't have, like the sulfur spike on 26.1, are skipped quietly). If the file isn't valid JSON, or a key has the wrong type (e.g. `"yes"` instead of `true`), the defaults are used and the file is left as it is so you can fix it.

One jar for **Fabric and NeoForge**, **Minecraft 26.1 to 26.3**, Java 25. On Fabric it needs Fabric API.

## Building

```
./gradlew build
```

The jar is `build/libs/throwable-blocks-<version>.jar`. `./gradlew linkCheck -PmcJars=<folder>` checks it against every supported Minecraft version (see `tools/LinkCheck.java`), and `python3 tools/server-smoke.py build/libs/throwable-blocks-<version>.jar` boots a real Fabric and NeoForge server on each version with it.

Made by [PyreHaven](https://pyrehaven.xyz).
