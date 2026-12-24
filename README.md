# Relic Loot (v0.9.0) - Minecraft 1.21.10, Fabric (needs Fabric API)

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
- Town Hall (gold ingot, 6 planks) founds a town and claims 3x3 chunks. One per player.
- Claim Deed (paper + 1 emerald) claims an adjacent chunk. Holding it shows your border.
- Settler Contract (paper, bread, 1 emerald) adds a citizen. Needs one bed per citizen.
- Right-click a citizen with an empty hand: stats and jobs. Guards and archers can join the royal guard (max 4).
- Every 5 minutes: each worker pays 1 emerald and produces goods. Right-click the Town Hall to collect.
- With cheats: `/relicloot payday`.

## Looks (v0.5)
204 original skins (102 men, 102 women). Women have their own model: slim arms, narrow waist, wider hips, flared skirts, 3D hair, and are a bit shorter.

## Builders
- Give a citizen the Builder job and craft a Builder's Plan (paper, stick).
- Use it to open the screen: pick a design, choose materials or emeralds, then aim and click.
- Sneak-click rotates the outline; sneak-click the sky cancels. Green outline fits your claim, flames don't.
- Sneak + right-click the Town Hall with an empty hand cancels the current job (no refund).

## Workplaces
- Field Marker (stick, seeds): click two corners (up to 24x24). Farmers till, plant and harvest into the barrel at the corner. Sneak-click a field to remove it.
- Mine: order it from the Builder's Plan. Miners dig at the bottom; chest carts haul finds to the chests on top.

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
