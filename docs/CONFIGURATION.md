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
  "minecraft:anvil": { "weight": 3.0, "damagePerBlock": 2.0, "maxDamage": 40 },
  "minecraft:stone": { "weight": 2.0, "damagePerBlock": 1.5, "maxDamage": 20 }
}
```

- **weight** (default `1`): sand is 1. Throw speed is `throwSpeed ÷ weight`, so weight 2 flies at half speed and weight 0.5 at double.
- **damagePerBlock** (default `0`) and **maxDamage** (default `40`): vanilla's falling-block damage, worked out by vanilla's own code. Whatever the block lands on takes `(blocks fallen − 1, rounded up) × damagePerBlock`, never more than `maxDamage`, in half-hearts (10 = 5 hearts). It's the same rule as a dropped anvil, so a high lob hurts more than a flat throw. `damagePerBlock` 0 means it never hurts, like sand in vanilla.

When a thrown block flies into a mob or player, it stops and drops straight onto them, then the damage above applies when it lands.

The defaults use vanilla's numbers: anvils 2 per block, pointed dripstone and sulfur spikes 6 per block (a falling stalactite), both capped at 40. Everything else does no damage, as in vanilla. Dripstone and sulfur spikes fly point-down like a falling stalactite, and so does any block with a tip direction.

If your file has a `blocks` list, it replaces the default list completely: leave a block out and it can't be thrown. Any block id works, modded ones too. Ids that don't exist in the game (a removed mod, or `sulfur_spike` on 26.1) are skipped with a line in the log.

Things to know before adding your own blocks:

- `minecraft:tnt` (or any TNT block) is thrown lit, not as a falling block, so only its `weight` matters. It blows up on whatever it hits.
- A thrown block lands like falling sand. Two-block-tall things (doors, beds, tall flowers) land as half a block, so don't add them.
- Items that carry contents (a filled shulker box, a chest picked with its items) are never thrown, so nothing gets lost.
