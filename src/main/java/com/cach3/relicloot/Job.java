package com.cach3.relicloot;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Citizen jobs. "stat" is an index into Member.stats: 0 STR, 1 DEX, 2 INT, 3 END. */
public enum Job {
    NONE("No job", -1, Items.AIR, Items.AIR),
    FARMER("Farmer", 1, Items.IRON_HOE, Items.BREAD),
    MINER("Miner", 0, Items.IRON_PICKAXE, Items.COBBLESTONE),
    LUMBERJACK("Lumberjack", 3, Items.IRON_AXE, Items.OAK_LOG),
    MERCHANT("Merchant", 2, Items.BOOK, Items.EMERALD),
    GUARD("Guard", 0, Items.IRON_SWORD, Items.AIR),
    ARCHER("Archer", 1, Items.BOW, Items.AIR),
    BUILDER("Builder", 3, Items.IRON_SHOVEL, Items.AIR);

    public final String label;
    public final int stat;
    public final Item tool;
    public final Item produces;

    Job(String label, int stat, Item tool, Item produces) {
        this.label = label;
        this.stat = stat;
        this.tool = tool;
        this.produces = produces;
    }

    public boolean fights() {
        return this == GUARD || this == ARCHER;
    }

    public static Job byIndex(int index) {
        return index >= 0 && index < values().length ? values()[index] : NONE;
    }
}
