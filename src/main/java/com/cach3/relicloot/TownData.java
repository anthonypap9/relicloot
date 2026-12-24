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

    public static class Build {
        public int design;
        public long origin;
        public long end;
        public int facing;
        public int progress;

        /** Which premade structure, or empty for a built-in design. */
        public String structure;

        public Build(int design, long origin, long end, int facing, int progress, String structure) {
            this.structure = structure;
            this.design = design;
            this.origin = origin;
            this.end = end;
            this.facing = facing;
            this.progress = progress;
        }

        static final Codec<Build> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("design").forGetter((Build b) -> b.design),
                Codec.LONG.fieldOf("origin").forGetter((Build b) -> b.origin),
                Codec.LONG.fieldOf("end").forGetter((Build b) -> b.end),
                Codec.INT.fieldOf("facing").forGetter((Build b) -> b.facing),
                Codec.INT.fieldOf("progress").forGetter((Build b) -> b.progress),
                Codec.STRING.optionalFieldOf("structure", "").forGetter((Build b) -> b.structure)
        ).apply(i, Build::new));
    }

    public static class Field {
        public long min;
        public long max;

        public Field(long min, long max) {
            this.min = min;
            this.max = max;
        }

        static final Codec<Field> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("min").forGetter((Field f) -> f.min),
                Codec.LONG.fieldOf("max").forGetter((Field f) -> f.max)
        ).apply(i, Field::new));
    }

    public static class Mine {
        public long origin;
        public int facing;
        public int progress;
        /** UUID of the chest cart, or empty. */
        public String cart;

        public Mine(long origin, int facing, int progress, String cart) {
            this.origin = origin;
            this.facing = facing;
            this.progress = progress;
            this.cart = cart;
        }

        static final Codec<Mine> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("origin").forGetter((Mine m) -> m.origin),
                Codec.INT.fieldOf("facing").forGetter((Mine m) -> m.facing),
                Codec.INT.fieldOf("progress").forGetter((Mine m) -> m.progress),
                Codec.STRING.fieldOf("cart").forGetter((Mine m) -> m.cart)
        ).apply(i, Mine::new));
    }

    public static class Town {
        public List<Field> fields;
        public List<Mine> mines;
        public List<Build> builds;
        public long hall;
        public List<Long> chunks;
        public Map<String, Member> members;
        /** Indexed by Job: what each job has produced and not yet been collected. */
        public List<Integer> storage;

        public Town(long hall, List<Long> chunks, Map<String, Member> members, List<Integer> storage,
                    List<Build> builds, List<Field> fields, List<Mine> mines) {
            this.fields = new ArrayList<>(fields);
            this.mines = new ArrayList<>(mines);
            this.builds = new ArrayList<>(builds);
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
                Codec.INT.listOf().fieldOf("storage").forGetter((Town t) -> t.storage),
                Build.CODEC.listOf().optionalFieldOf("builds", List.of()).forGetter((Town t) -> t.builds),
                Field.CODEC.listOf().optionalFieldOf("fields", List.of()).forGetter((Town t) -> t.fields),
                Mine.CODEC.listOf().optionalFieldOf("mines", List.of()).forGetter((Town t) -> t.mines)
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
