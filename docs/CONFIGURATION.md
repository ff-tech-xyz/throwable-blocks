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
  "minecraft:anvil": { "weight": 3.0, "damage": 10.0 },
  "minecraft:stone": { "weight": 2.0, "damage": 4.0 }
}
```

- **weight** (default `1`): sand is 1. Throw speed is `throwSpeed ÷ weight`, so weight 2 flies at half speed and weight 0.5 at double.
- **damage** (default `0`): damage of a direct hit on a mob or player, in half-hearts (vanilla's unit, so 10 = 5 hearts). The block stops where it hits and drops down there. With 0 it still stops but doesn't hurt.

If your file has a `blocks` list, it replaces the default list completely: leave a block out and it can't be thrown. Any block id works, modded ones too. Ids that don't exist in the game (a removed mod, or `sulfur_spike` on 26.1) are skipped with a line in the log.

Things to know before adding your own blocks:

- `minecraft:tnt` (or any TNT block) is thrown lit, not as a falling block. Its `damage` is for the direct hit before the bang.
- A thrown block lands like falling sand. Two-block-tall things (doors, beds, tall flowers) land as half a block, so don't add them.
- Items that carry contents (a filled shulker box, a chest picked with its items) are never thrown, so nothing gets lost.
