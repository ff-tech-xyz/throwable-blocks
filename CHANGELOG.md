# Changelog

## 1.0.0

First release. A fresh build: none of the old, never-released Throwable Blocks code is used.

- Right-click the air throws one of 33 blocks by default: falling blocks (sand, red sand, gravel, suspicious sand and gravel, the 16 concrete powders, anvils, dragon egg), TNT, pointed dripstone, slime, glowstone, sea lantern and the froglights. Aiming at a block places it as normal.
- Blocks behave by their own properties, so modded blocks work on their own: any block that gives off light lights up the air and water it flies through at its own level (one moving light per block, no trail, removed on landing); weight comes from hardness (1.0 for sand to 3.0 for anvils and anything as hard) and sets launch speed, damage (none up to gravel, up to an anvil's 2 per block), wall taps, hops and ice grip; a thrown block turns to its flight (logs along it, pistons and observers facing it, furnaces and anvils toward its side, spikes down) and lands that way.
- Thrown TNT explodes on impact, with no fuse running in flight; if it never touches anything it drops as a TNT item after 15 s. Anvils and dripstone do vanilla falling-block damage; dripstone flies point-down and shatters.
- Thrown blocks whose model is offset per block column (pointed dripstone, flowers, modded ones) are drawn with a vanilla block display, so they fly smoothly instead of jittering sideways like a vanilla falling block. Still no client mod needed.
- Only slime bounces (off everything when thrown, and things thrown at it bounce too); anvils never do. Other blocks tap off a wall (at most a quarter block back, down to a pixel for anvils) and drop straight down it, and stop dead on the floor. Only ice lets blocks slide (anvils about half a block at most). Honey sticks.
- A block is placed as soon as it is on the ground somewhere that holds it (on ice once it has stopped); otherwise it picks the nearest spot that does once and slides there along the ground (slowing down so it doesn't overshoot), hopping only up a step or when stuck against a wall, so it doesn't bounce from corner to corner.
- Thrown blocks that can't land give up after 15 s and drop as an item.
- Slime bounces and ice slides have a tiny random variation (about 1/16 block), and a stuck block picks at random between equally near spots, so piles spread out instead of locking up.
- Small config, `config/throwable-blocks.json`, read at server start: `sneakToThrow` (off by default; on means only sneak + right-click throws), `disableTntFuse` and `tntExplodeOnImpact` (both on by default; fuse on + impact off is vanilla primed TNT, both off throws TNT as a plain block that lands as a TNT block; TNT not thrown by the mod is untouched), and `throwableBlocks`, the list of throwable blocks. Remove entries to turn them off; any other block, modded ones too, can be added and flies by its own hardness, light and orientation. Unknown ids are skipped with a warning; a missing key takes its default; a broken file (or a key of the wrong type) is left alone and the defaults are used.
- No commands. Vanilla clients need nothing installed.
- One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3.
