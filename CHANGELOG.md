# Changelog

## 1.0.0

First release. A fresh build: none of the old, never-released Throwable Blocks code is used.

- Right-click the air to throw any full vanilla block or falling block (scaffolding left out), or TNT. Aiming at a block still places it. Each block gets a weight and feel from what it's made of: stone and metal are heavy, wood is in between, sand, dirt, glass and wool are light.
- Thrown TNT explodes on impact.
- Damage is vanilla's falling-block damage, using vanilla's own numbers (anvils 2 per block, dripstone and sulfur spikes 6 per block, max 40). A block that flies into someone drops onto them.
- Pointed dripstone and sulfur spikes fly point-down and shatter on landing, like falling stalactites.
- Thrown blocks bounce off what they hit, as bouncy as that block (slime 0.8, the same maths as vanilla slime), slide on the ground (much further on ice) and stick to sticky blocks (honey). Heavy blocks never bounce. Blocks place only once stopped somewhere that holds them, moving to a nearby spot if needed (light blocks hop, heavy ones slide), instead of breaking.
- Simple config: one short line per block with only what differs (`weight`, `bouncy`, `sticky`, `slide`, `damagePerBlock`, `maxDamage`, `shatters`, `throwable`), built from the running game on first start. `/throwableblocks reload` to apply changes.
- Uses vanilla's item cooldown, falling blocks and TNT, so vanilla clients need nothing installed.
- One jar for Fabric and NeoForge, Minecraft 26.1 to 26.3.
