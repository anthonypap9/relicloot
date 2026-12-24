package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Every player's town. Stored with the world, so it keeps working when chunks are unloaded. */
public class TownData extends SavedData {
    public static class Member {
        public int job;
        public List<Integer> stats;
        public int work;

        public Member(int job, List<Integer> stats, int work) {
            this.job = job;
            this.stats = new ArrayList<>(stats);
            this.work = work;
        }

        static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("job").forGetter((Member m) -> m.job),
                Codec.INT.listOf().fieldOf("stats").forGetter((Member m) -> m.stats),
                Codec.INT.fieldOf("work").forGetter((Member m) -> m.work)
        ).apply(i, Member::new));
    }

    public static class Town {
        public long hall;
        public List<Long> chunks;
        public Map<String, Member> members;
        /** Indexed by Job: what each job has produced and not yet been collected. */
        public List<Integer> storage;

        public Town(long hall, List<Long> chunks, Map<String, Member> members, List<Integer> storage) {
            this.hall = hall;
            this.chunks = new ArrayList<>(chunks);
            this.members = new HashMap<>(members);
            this.storage = new ArrayList<>(storage);
            while (this.storage.size() < Job.values().length) this.storage.add(0);
        }

        static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("hall").forGetter((Town t) -> t.hall),
                Codec.LONG.listOf().fieldOf("chunks").forGetter((Town t) -> t.chunks),
                Codec.unboundedMap(Codec.STRING, Member.CODEC).fieldOf("members").forGetter((Town t) -> t.members),
                Codec.INT.listOf().fieldOf("storage").forGetter((Town t) -> t.storage)
        ).apply(i, Town::new));
    }

    private static final Codec<TownData> CODEC = Codec.unboundedMap(Codec.STRING, Town.CODEC)
            .xmap(TownData::new, data -> data.towns);

    public static final SavedDataType<TownData> TYPE = new SavedDataType<>(
            "relicloot_towns", TownData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    /** Keyed by the owner's UUID. */
    public final Map<String, Town> towns = new HashMap<>();

    public TownData() {}

    private TownData(Map<String, Town> saved) {
        towns.putAll(saved);
    }

    public String ownerOfChunk(long chunk) {
        for (Map.Entry<String, Town> entry : towns.entrySet()) {
            if (entry.getValue().chunks.contains(chunk)) return entry.getKey();
        }
        return null;
    }
}
