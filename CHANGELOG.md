# Changelog

## 1.0.0-alpha.1

First alpha. A fresh build: none of the old, never-released Throwable Blocks code is used.

- Right-click the air to throw one of 34 default blocks; aiming at a block places it as normal.
- Server-side only, one jar for Fabric and NeoForge, Minecraft 26.1 to 26.4.1.
- Weight, damage, light and turning come from each block's own properties, so modded blocks work when added.
- Directional blocks point the way they fly and land that way; they and column-offset blocks fly as smooth block displays.
- Glowing blocks light the air they fly through (`movingLight`, on by default); the lights are never saved to disk.
- Thrown TNT explodes on impact; slime bounces, honey sticks, ice slides; other blocks settle into the nearest spot that holds them.
- Doors, beds and tall plants land as both halves, or drop as an item if they don't fit.
- A held block's state (lit candles, a lit lamp) is kept.
- Thrown blocks only land where the thrower may build (spawn protection, world border, claims using vanilla's check); otherwise they drop as an item.
- Fixed a server freeze (watchdog crash) with entity-threading mods such as Async: block displays are now removed at the end of the tick instead of inside entity removal.
- Config: `sneakToThrow`, `disableTntFuse`, `tntExplodeOnImpact`, `movingLight`, `throwableBlocks`. Unknown keys and ids, and blocks that may not work thrown, are logged.
