# Throwable Blocks config

The file is `config/throwable-blocks.json`. It's written the first time a world or server starts. Change it, then run `/throwableblocks reload` (operators only). If the file has a mistake, the reload tells you what's wrong and keeps the old settings. At start-up, a mistake stops the game with the same message, so nothing runs on settings you didn't mean.

It looks like this (shortened):

```json
{
  "throwSpeed": 1.2,
  "cooldownSeconds": 0.5,
  "consumeItem": true,
  "tnt": { "explodeOnImpact": true, "fuseSeconds": 4.0 },
  "blocks": {
    "minecraft:stone": { "weight": 2.5 },
    "minecraft:grass_block": {},
    "minecraft:dirt": {},
    "minecraft:oak_planks": { "weight": 1.5 },
    "minecraft:sand": {},
    "minecraft:white_wool": { "bouncy": 0.05 },
    "minecraft:slime_block": { "bouncy": 0.8 },
    "minecraft:honey_block": { "sticky": true },
    "minecraft:anvil": { "weight": 3.0, "damagePerBlock": 2.0 },
    "minecraft:pointed_dripstone": { "weight": 1.5, "damagePerBlock": 6.0, "shatters": true }
  }
}
```

## General

| Setting | Default | What it does |
|---|---|---|
| `throwSpeed` | `1.2` | How fast a weight-1 block leaves your hand, in blocks per tick (a snowball is 1.5). |
| `cooldownSeconds` | `0.5` | Wait between throws. Uses vanilla's item cooldown, so you see the grey sweep on the hotbar. It also blocks placing that item for the same moment. `0` turns it off. |
| `consumeItem` | `true` | Throwing uses up one item (never in creative). |
| `tnt.explodeOnImpact` | `true` | Thrown TNT goes off as soon as it touches a block or hits someone. |
| `tnt.fuseSeconds` | `4.0` | The fuse. With impact on, it's the most time TNT can fly before going off anyway. |

## Blocks

Every block in the list can be thrown. Each line only lists what's different from normal, so `{}` means a plain, light block. Remove a line and that block can't be thrown anymore (and is a plain surface).

| Setting | `{}` means | What it does |
|---|---|---|
| `weight` | `1` | Sand is 1. Heavier blocks are thrown slower (`throwSpeed ÷ weight`) and stop sliding sooner. **2 or more is heavy:** heavy blocks never bounce, and they slide (instead of hop) into a spot where they fit. |
| `bouncy` | `0.15` | How bouncy this block is to things thrown at it, the same maths as slime: they keep this much of their speed and go back the other way. Slime is `0.8`, soft blocks `0.05`, `0` is a dead stop, max `0.95`. |
| `sticky` | `false` | Anything thrown that touches this block gets placed right there, on top or on the side, like honey. Sand stuck to a wall then just falls like normal sand. |
| `slide` | `1` | How far it slides once it's on the ground. At 1, sand slides about a block after a flat throw on stone. 2 is about twice as far. Ice, packed ice and blue ice make everything slide several times further. |
| `damagePerBlock` | `0` | Vanilla's falling-block damage, worked out by vanilla's own code every time the block lands: `(blocks fallen − 1, rounded up) × damagePerBlock` half-hearts (10 = 5 hearts). A high lob hurts more than a flat throw, and every bounce that drops onto someone hurts again. |
| `maxDamage` | `40` | The most one landing can do (vanilla's cap). |
| `shatters` | `false` | It breaks the moment it lands and never places, like a falling stalactite. |
| `throwable` | `true` | `false` keeps the block's `bouncy` and `sticky` but stops it being thrown. |

`bouncy` and `sticky` are about the block being **hit**. Everything else is about the block being **thrown**. Any block id works, modded ones too. Ids that don't exist in the game (a removed mod, or `sulfur_spike` on 26.1) are skipped with a line in the log. Items that carry contents (a filled shulker box, say) are never thrown, so nothing gets lost.

## How a thrown block lands

Vanilla places a falling block the instant it touches the ground and breaks it if that exact spot won't hold it. A thrown block works differently:

1. It bounces off whatever it hits, as much as that block's `bouncy` says. Heavy blocks don't bounce.
2. On the ground it slides and slows down, depending on the floor and its `weight` and `slide`.
3. Once it has stopped, vanilla places it if the spot works.
4. If it stopped somewhere that doesn't work (a torch, a slab, the edge of a drop; grass and flowers are fine, vanilla replaces those), it moves toward the nearest spot that does and tries again, for as long as it takes. Light blocks hop there; heavy blocks slide there.

Exceptions: touching a `sticky` block places it on the spot, shattering blocks break on their first landing, and TNT goes off on first touch. A thrown block that flies into a mob or player stops and drops straight onto them.

Everything is server-side and works in singleplayer too. Players without the mod see it as well, though a sliding block can look slightly jumpy to them because their game guesses the motion.

## The default list

The first time the file is written, the list is built from the game you're running, so it always matches your Minecraft version:

- **What's listed:** every vanilla full-size block you can hold, plus every vanilla falling block except scaffolding, plus honey. Doors, torches, beds, slabs and other odd shapes are left out, because they'd land broken or half-placed.
- **Heavy (weight 2.5):** stone-like blocks (stone, cobblestone, bricks, ores, concrete, terracotta, sandstone, quartz, obsidian, deepslate), metal blocks (iron, gold, copper, netherite), and other hard blocks like diamond or emerald.
- **Normal (weight 1.5):** wood (planks, logs) and other medium blocks like pumpkins.
- **Light (weight 1):** anything quick to break: sand, gravel, concrete powder, dirt, grass, glass, leaves, wool, ice, snow.
- **Soft to land on (`bouncy` 0.05):** wool, hay, leaves, moss, snow, sponge. **Slime** is `bouncy` 0.8, **honey** is `sticky`.
- **Hand-tuned falling blocks:**
  - Gravel: weight 1.2, slides a bit less.
  - Concrete powder: slides a bit less, soft-ish to land on.
  - Dragon egg: weight 1.5, rolls further.
  - Anvils: weight 3, vanilla damage 2 per block, max 40.
  - Pointed dripstone and sulfur spikes: fly point-down and shatter like a falling stalactite, vanilla damage 6 per block, max 40.
  - TNT: weight 1.5.

The heavy, normal and light groups come from the game itself: each block's note-block sound is vanilla's label for what it's made of, and its mining time separates light from heavier blocks.
