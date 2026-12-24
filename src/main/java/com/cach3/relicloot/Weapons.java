package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.item.SwordItem;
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
        return item instanceof SwordItem || item instanceof AxeItem || item instanceof BowItem
                || item instanceof CrossbowItem || item instanceof TridentItem || item instanceof MaceItem
                || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)
                || stack.is(COMMON_MELEE) || stack.is(COMMON_RANGED) || stack.is(ALLOW);
    }

    /** Scanned on each chest opening, so tag and datapack reloads are always respected. */
    public static ItemStack random(RandomSource random) {
        List<Item> pool = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (isWeapon(new ItemStack(item))) pool.add(item);
        }
        return pool.isEmpty() ? ItemStack.EMPTY : new ItemStack(pool.get(random.nextInt(pool.size())));
    }
}
