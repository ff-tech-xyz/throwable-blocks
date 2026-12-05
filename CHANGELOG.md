# Changelog

## 1.0.0

First release. A fresh build: none of the old, never-released Throwable Blocks code is used.

- Right-click the air to throw any falling block (scaffolding left out) or TNT. Aiming at a block still places it.
- Thrown TNT explodes on impact.
- Damage is vanilla's falling-block damage, using vanilla's own numbers (anvils 2 per block, dripstone and sulfur spikes 6 per block, max 40). A block that flies into someone drops onto them.
- Pointed dripstone and sulfur spikes fly point-down and shatter on landing, like falling stalactites.
- Thrown blocks bounce off walls, floors and ceilings, slide on the ground (much further on ice), spring off slime and stick to honey. They place only once stopped somewhere that holds them, hopping to a nearby spot if needed, instead of breaking.
- Per-block weight, damage per block, max damage, slide, bounce, slime bounce, honey sticking and shattering, and any block can be added in the config. `/throwableblocks reload` to apply changes.
- Uses vanilla's item cooldown, falling blocks and TNT, so vanilla clients need nothing installed.
- One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3.
