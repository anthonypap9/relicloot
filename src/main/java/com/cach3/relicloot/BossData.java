package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers which boss areas have already had their boss. */
public class BossData extends SavedData {
    private static final Codec<BossData> CODEC = Codec.STRING.listOf()
            .xmap(BossData::new, data -> new ArrayList<>(data.used));

    public static final SavedDataType<BossData> TYPE = new SavedDataType<>(
            "relicloot_bosses", BossData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Set<String> used = new HashSet<>();

    public BossData() {}

    private BossData(List<String> saved) {
        used.addAll(saved);
    }

    public boolean isUsed(String region) {
        return used.contains(region);
    }

    public void use(String region) {
        if (used.add(region)) setDirty();
    }
}
