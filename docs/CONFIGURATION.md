# Throwable Blocks config

The file is `config/throwable-blocks.json`. It's written with the defaults on first start ([full default file](throwable-blocks-config.json)). Every setting is optional: anything left out uses its default. After editing, run `/throwableblocks reload`. If the file has a mistake, the reload tells you what's wrong and keeps the old settings. At start-up, a mistake stops the game with the same message, so nothing runs on settings you didn't mean.

| Setting | Default | What it does |
|---|---|---|
| `throwSpeed` | `1.2` | How fast a weight-1 block leaves your hand, in blocks per tick (a snowball is 1.5). |
| `cooldownSeconds` | `0.5` | Wait between throws. Uses vanilla's item cooldown, so you see the grey sweep on the hotbar. It also blocks placing that item for the same moment. `0` turns it off. |
| `consumeItem` | `true` | Throwing uses up one item (never in creative). |
| `tnt.explodeOnImpact` | `true` | Thrown TNT goes off as soon as it touches a block or hits someone. |
| `tnt.fuseSeconds` | `4.0` | The fuse. With impact on, it's the most time TNT can fly before going off anyway. |
| `blocks` | every falling block except scaffolding, plus TNT | Which blocks can be thrown and how. |

## Blocks

Each entry is a block id with its own settings:

```json
"blocks": {
  "minecraft:sand": { "weight": 1.0, "slide": 1.0, "bounce": 0.15, "slimeBounce": 0.8 },
  "minecraft:stone": { "weight": 2.0, "damagePerBlock": 1.5, "maxDamage": 20, "bounce": 0.1 }
}
```

Anything an entry leaves out gets the default in brackets.

| Setting | Default | What it does |
|---|---|---|
| `weight` | `1` | Sand is 1. Throw speed is `throwSpeed ÷ weight`, so weight 2 flies at half speed. Heavier blocks also grip the ground harder and stop sooner. |
| `damagePerBlock` | `0` | Vanilla's falling-block damage, worked out by vanilla's own code every time the block lands: `(blocks fallen − 1, rounded up) × damagePerBlock` half-hearts (10 = 5 hearts). A high lob hurts more than a flat throw, and every bounce that drops onto someone hurts again. 0 never hurts, like sand in vanilla. |
| `maxDamage` | `40` | The most one landing can do (vanilla's cap). |
| `slide` | `1` | How far it slides once it's on the ground. At 1, sand slides about a block after a flat throw on stone. 2 slides about twice as far. Ice, packed ice and blue ice (and slippery modded blocks) make everything slide several times further. |
| `bounce` | `0.15` | How much of its speed it keeps when it hits a wall, the floor or a ceiling. 0 is a dead stop. Max `0.95`. |
| `slimeBounce` | `0.8` | The same, for slime blocks (floor or wall). Max `0.95`. |
| `sticksToHoney` | `true` | Touching honey, on the floor or the side, places it right there. Sand placed on a honey wall then falls like normal sand. |
| `shatters` | `false` | It breaks the moment it lands and never places, like a falling stalactite. Bounce and slide don't matter then. |

## How a thrown block lands

Vanilla places a falling block the instant it touches the ground and breaks it if that exact spot won't hold it. A thrown block works differently:

1. It bounces off walls, floors and ceilings (`bounce`, or `slimeBounce` on slime).
2. On the ground it slides and slows down, depending on the floor and its `weight` and `slide`.
3. Once it has stopped, vanilla places it if the spot works.
4. If it stopped somewhere that doesn't work (a torch, a slab, the edge of a drop; grass and flowers are fine, vanilla replaces those), it hops toward the nearest spot that does and tries again. It keeps going until it finds one.

Exceptions: honey places it on the spot (`sticksToHoney`), and shattering blocks break on their first landing. When a thrown block flies into a mob or player, it stops and drops straight onto them.

Everything is server-side. Players without the mod see it too, though a sliding block can look slightly jumpy to them because their game guesses the motion.

## The defaults

- **Damage** uses vanilla's numbers: anvils 2 per block, pointed dripstone and sulfur spikes 6 per block (a falling stalactite), both capped at 40. Everything else does no damage, as in vanilla.
- **Sand** (and red/suspicious sand) is the baseline: slides about a block, keeps 15% on a bounce and 80% on slime.
- **Gravel** is a bit heavier and grippier.
- **Concrete powder** is soft: it slides a little less and bounces less (10%, 75% on slime).
- **Anvils** are heavy (weight 3), so they stop almost right away, and barely bounce (5%, 50% on slime).
- **The dragon egg** is smooth and round: it rolls further and bounces more (30%, 85% on slime).
- **Pointed dripstone and sulfur spikes** fly point-down and shatter on landing, like a falling stalactite.
- **TNT** goes off on first touch, so only its weight is used.

If your file has a `blocks` list, it replaces the default list completely: leave a block out and it can't be thrown. Any block id works, modded ones too. Ids that don't exist in the game (a removed mod, or `sulfur_spike` on 26.1) are skipped with a line in the log.

Things to know before adding your own blocks:

- `minecraft:tnt` (or any TNT block) is thrown lit, not as a falling block, so only its `weight` matters. It blows up on whatever it hits.
- A thrown block lands like falling sand. Two-block-tall things (doors, beds, tall flowers) land as half a block, so don't add them.
- Items that carry contents (a filled shulker box, a chest picked with its items) are never thrown, so nothing gets lost.
