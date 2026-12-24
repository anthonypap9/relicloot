package com.cach3.relicloot;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** One boss per biome family. Health, damage and size are set here. */
public enum BossType {
    WARLORD("Grukk the Warlord", "Plains war camp", EntityType.VINDICATOR, 160, 9, 1.5, Power.LEAP, Power.SLAM),
    SILKFANG("Silkfang, the Broodmother", "Forest nest", EntityType.SPIDER, 140, 7, 2.0, Power.SUMMON, Power.POISON),
    SAND_KING("Ankhar, the Sand King", "Buried throne", EntityType.HUSK, 180, 9, 1.6, Power.SUMMON, Power.SLOW),
    FROSTWARDEN("The Frostwarden", "Frozen watch", EntityType.STRAY, 130, 6, 1.6, Power.SLOW, Power.SLAM),
    BOGMOTHER("The Bogmother", "Sunken grove", EntityType.BOGGED, 140, 6, 1.6, Power.POISON, Power.SUMMON),
    STONEHORN("Stonehorn", "Mountain den", EntityType.RAVAGER, 250, 12, 1.25, Power.SLAM, Power.LEAP),
    STALKER("The Venom Stalker", "Jungle hollow", EntityType.CAVE_SPIDER, 140, 8, 2.8, Power.LEAP, Power.POISON),
    HUNTSMAN("The Pale Huntsman", "Hunting ground", EntityType.SKELETON, 150, 7, 1.5, Power.SUMMON, Power.LEAP);

    public enum Power { LEAP, SLAM, SUMMON, POISON, SLOW }

    public final String title;
    public final String area;
    public final EntityType<? extends Mob> body;
    public final double health;
    public final double damage;
    public final double scale;
    public final Power first;
    public final Power second;

    BossType(String title, String area, EntityType<? extends Mob> body, double health, double damage, double scale,
             Power first, Power second) {
        this.title = title;
        this.area = area;
        this.body = body;
        this.health = health;
        this.damage = damage;
        this.scale = scale;
        this.first = first;
        this.second = second;
    }

    /** Null means no boss lives in this biome (oceans and rivers). */
    public static BossType forBiome(Holder<Biome> biome) {
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) return null;
        if (biome.is(Biomes.DESERT)) return SAND_KING;
        if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) return BOGMOTHER;
        if (biome.is(Biomes.SNOWY_PLAINS) || biome.is(Biomes.ICE_SPIKES) || biome.is(Biomes.SNOWY_TAIGA)
                || biome.is(Biomes.FROZEN_PEAKS) || biome.is(Biomes.SNOWY_SLOPES)) return FROSTWARDEN;
        if (biome.is(BiomeTags.IS_JUNGLE)) return STALKER;
        if (biome.is(BiomeTags.IS_MOUNTAIN)) return STONEHORN;
        if (biome.is(BiomeTags.IS_TAIGA)) return HUNTSMAN;
        if (biome.is(BiomeTags.IS_FOREST)) return SILKFANG;
        return WARLORD;
    }
}
