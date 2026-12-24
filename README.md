# Relic Loot (v0.7.0) - Minecraft 1.21.10, Fabric (needs Fabric API)

## Build
Push to `fabric-1.21.10`. GitHub Actions builds the jar and attaches it to a new Release.
Put the jar in your `mods` folder.

## In game
- Relic Chests spawn on the ground in newly generated Overworld chunks (about 1 in 128 chunks).
- Right-click to open: a case-style reel. Odds: Common 50%, Uncommon 30%, Rare 14%, Epic 5%, Legendary (netherite) 1%.
- Every weapon gets a random modifier, and half get enchantments.
- Salvage Station: hold a weapon, click once to see the XP, click again to confirm. Curses stay.
- Recipe: top: grindstone in the middle; middle: gold, lapis block, gold; bottom: 3 planks.

## Bosses (v0.3)
- One hidden arena per 640x640 block square of the Overworld. A warning shows within 80 blocks; the boss appears within 36.
- With cheats: `/relicloot locate`, `/relicloot boss warlord`.
- Each drops a Rare-or-better relic weapon, emeralds and XP.

## Mercenaries (v0.3)
- Blade Contract: paper + 8 emeralds. Archer Contract: paper + bow + 6 emeralds. Use on the ground.
- Right-click with armor or a weapon to equip. Empty hand: follow/stay. Sneak + empty hand: take gear back.
- Sneak + paper: dismiss.

## Towns (v0.4)
- Town Hall (banner, gold block, 5 planks) founds a town and claims its chunk. One per player.
- Claim Deed (paper + 4 emeralds) claims an adjacent chunk. Holding it shows your border.
- Settler Contract (paper, bread, 4 emeralds) adds a citizen. Needs one bed per citizen.
- Right-click a citizen with an empty hand: stats and jobs. Guards and archers can join the royal guard (max 4).
- Every 5 minutes: each worker pays 1 emerald and produces goods. Right-click the Town Hall to collect.
- With cheats: `/relicloot payday`.

## Looks (v0.5)
204 original skins (102 men, 102 women). Women have their own model: slim arms, narrow waist, wider hips, flared skirts, 3D hair, and are a bit shorter.

## Builders (v0.6)
- Give a citizen the Builder job. Craft a Builder's Plan (paper, stick, blue dye).
- Sneak + use changes the design; use on the ground orders it. Paths need a start and an end click.
- Paid from town storage and inventory in materials, or in emeralds.
- Sneak + right-click the Town Hall with an empty hand cancels the current job (no refund).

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
