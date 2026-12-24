package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;

/** Finds every weapon in the game, including ones added by other mods. */
public final class Weapons {
    private static final TagKey<Item> ALLOW = tag(id("loot_weapons"));
    private static final TagKey<Item> BLOCK = tag(id("loot_blacklist"));
    private static final TagKey<Item> COMMON_MELEE = tag(ResourceLocation.fromNamespaceAndPath("c", "tools/melee_weapon"));
    private static final TagKey<Item> COMMON_RANGED = tag(ResourceLocation.fromNamespaceAndPath("c", "tools/ranged_weapon"));

    private Weapons() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(RelicLoot.ID, path);
    }

    private static TagKey<Item> tag(ResourceLocation location) {
        return TagKey.create(Registries.ITEM, location);
    }

    public static boolean isWeapon(ItemStack stack) {
        if (stack.isEmpty() || stack.is(BLOCK)) return false;
        Item item = stack.getItem();
        return item instanceof AxeItem || item instanceof BowItem
                || item instanceof CrossbowItem || item instanceof TridentItem || item instanceof MaceItem
                || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)
                || stack.is(COMMON_MELEE) || stack.is(COMMON_RANGED) || stack.is(ALLOW);
    }

    /** Built on each chest opening, so tag and datapack reloads are always respected. */
    public static Map<WeaponTier, List<Item>> pool() {
        Map<WeaponTier, List<Item>> pool = new EnumMap<>(WeaponTier.class);
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (isWeapon(stack)) pool.computeIfAbsent(WeaponTier.of(stack), tier -> new ArrayList<>()).add(item);
        }
        return pool;
    }

    /** Picks a tier by its chance, then any weapon in that tier. */
    public static ItemStack random(Map<WeaponTier, List<Item>> pool, RandomSource random) {
        int total = 0;
        for (WeaponTier tier : pool.keySet()) total += tier.chance;
        if (total == 0) return ItemStack.EMPTY;
        int pick = random.nextInt(total);
        for (Map.Entry<WeaponTier, List<Item>> entry : pool.entrySet()) {
            pick -= entry.getKey().chance;
            if (pick < 0) return new ItemStack(entry.getValue().get(random.nextInt(entry.getValue().size())));
        }
        return ItemStack.EMPTY;
    }
}
