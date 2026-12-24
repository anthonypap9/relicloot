# Relic Loot (v0.2.0) - Minecraft 1.21.10, Fabric (needs Fabric API)

## Build
Push to `fabric-1.21.10`. GitHub Actions builds the jar and attaches it to a new Release.
Put the jar in your `mods` folder.

## In game
- Relic Chests spawn on the ground in newly generated Overworld chunks (about 1 in 48 chunks).
- Right-click to open: a case-style reel. Odds: Common 50%, Uncommon 30%, Rare 14%, Epic 5%, Legendary (netherite) 1%.
- Every weapon gets a random modifier, and half get enchantments.
- Salvage Station: hold a weapon, click once to see the XP, click again to confirm. Curses stay.
- Recipe: top: grindstone in the middle; middle: gold, lapis block, gold; bottom: 3 planks.

## Tuning
- Rarity: `data/relicloot/worldgen/placed_feature/relic_chest.json` (`chance`)
- Modifiers: `WeaponModifier.java`
- Add or ban weapons: `data/relicloot/tags/item/loot_weapons.json` / `loot_blacklist.json`

## Test checklist
1. Both blocks appear in the creative Functional Blocks tab.
2. Opening a chest drops a weapon with a coloured prefix.
3. A modified sword shows changed damage/speed.
4. Salvage asks for confirmation, then gives XP.
5. A new world has chests; `/place feature relicloot:relic_chest` places one.
6. With a weapon mod installed, its weapons can drop.

## Roadmap
Reforging/rarity tiers (optional), boss arenas with warnings, mercenaries.
