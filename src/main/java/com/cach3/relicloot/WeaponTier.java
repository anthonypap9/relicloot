package com.cach3.relicloot;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TridentItem;

/** How rare a weapon is in a relic chest. Change the chances here (they add up to 100). */
public enum WeaponTier {
    COMMON("Common", 50, 0xFF9E9E9E),
    UNCOMMON("Uncommon", 30, 0xFF4C9BFF),
    RARE("Rare", 14, 0xFFA45CFF),
    EPIC("Epic", 5, 0xFFFF4FA3),
    LEGENDARY("Legendary", 1, 0xFFFFB627);

    public final String label;
    public final int chance;
    public final int color;

    WeaponTier(String label, int chance, int color) {
        this.label = label;
        this.chance = chance;
        this.color = color;
    }

    /** Durability is a good stand-in for material, and it also works for most modded weapons. */
    public static WeaponTier of(ItemStack stack) {
        if (stack.getItem() instanceof TridentItem || stack.getItem() instanceof MaceItem) return EPIC;
        int durability = stack.getOrDefault(DataComponents.MAX_DAMAGE, 0);
        if (durability == 0) return RARE;
        WeaponTier tier = durability < 200 ? COMMON
                : durability < 1000 ? UNCOMMON
                : durability < 1800 ? RARE
                : LEGENDARY;
        return stack.getRarity() == Rarity.EPIC && tier.ordinal() < EPIC.ordinal() ? EPIC : tier;
    }
}
