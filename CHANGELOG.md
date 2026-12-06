# Changelog

## 1.0.0

First release. A fresh build: none of the old, never-released Throwable Blocks code is used.

- Right-click the air throws one of 33 blocks by default: falling blocks (sand, red sand, gravel, suspicious sand and gravel, the 16 concrete powders, anvils, dragon egg), TNT, pointed dripstone, slime, glowstone, sea lantern and the froglights. Aiming at a block places it as normal.
- Glowing blocks light up the air and water they fly through: one moving light per block, no trail, removed on landing.
- Thrown TNT explodes on impact. Anvils and dripstone do vanilla falling-block damage; dripstone flies point-down and shatters.
- Thrown dripstone is drawn with a vanilla block display, so it flies smoothly instead of jittering sideways like a vanilla falling dripstone. Still no client mod needed.
- Only slime bounces (off everything when thrown, and things thrown at it bounce too); anvils never do. Other blocks tap off a wall (at most a quarter block back, a pixel for anvils) and drop straight down it, and stop dead on the floor. Only ice lets blocks slide (anvils about half a block at most). Honey sticks.
- A block is placed as soon as it is on the ground somewhere that holds it (on ice once it has stopped); otherwise it moves to the nearest spot that does.
- Thrown blocks that can't land give up after 15 s and drop as an item.
- Slime bounces and ice slides have a tiny random variation (about 1/16 block), and a stuck block picks at random between equally near spots, so piles spread out instead of locking up.
- Small config, `config/throwable-blocks.json`, read at server start: `sneakToThrow` (off by default; on means only sneak + right-click throws) and `throwableBlocks`, the list of throwable blocks. Remove entries to turn them off; any other block, modded ones too, can be added and flies like sand. Unknown ids are skipped with a warning; a broken file is left alone and the defaults are used.
- No commands. Vanilla clients need nothing installed.
- One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3.
