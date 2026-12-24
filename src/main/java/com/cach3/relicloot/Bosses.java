package com.cach3.relicloot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Boss areas: the world is split into squares of REGION blocks, and each square has one hidden
 * arena. Its position comes from the world seed, so nothing has to be generated in advance.
 */
public final class Bosses {
    private static final int REGION = 640;
    private static final int WARN_RANGE = 80;
    private static final int SPAWN_RANGE = 36;
    private static final String BOSS_TAG = "relicloot_boss:";
    private static final String MINION_TAG = "relicloot_minion";

    private static final Map<UUID, Mob> ACTIVE = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> BARS = new HashMap<>();
    private static final Map<UUID, String> WARNED = new HashMap<>();

    private Bosses() {}

    public static void init() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mob mob && typeOf(mob) != null) ACTIVE.put(mob.getUUID(), mob);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> forget(entity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob mob && typeOf(mob) != null) reward(mob);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ACTIVE.clear();
            BARS.clear();
            WARNED.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(Bosses::tick);
        commands();
    }

    private static void forget(Entity entity) {
        ACTIVE.remove(entity.getUUID());
        ServerBossEvent bar = BARS.remove(entity.getUUID());
        if (bar != null) bar.removeAllPlayers();
    }

    private static BossType typeOf(Mob mob) {
        for (String tag : mob.getTags()) {
            if (tag.startsWith(BOSS_TAG)) {
                for (BossType type : BossType.values()) {
                    if (tag.equals(BOSS_TAG + type.name())) return type;
                }
            }
        }
        return null;
    }

    private static BlockPos center(ServerLevel level, int regionX, int regionZ) {
        long seed = level.getSeed() ^ (regionX * 341873128712L) ^ (regionZ * 132897987541L);
        java.util.Random random = new java.util.Random(seed);
        int margin = 100;
        return new BlockPos(regionX * REGION + margin + random.nextInt(REGION - margin * 2), 0,
                regionZ * REGION + margin + random.nextInt(REGION - margin * 2));
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) return;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) checkArea(level, player);
        }
        for (Mob boss : List.copyOf(ACTIVE.values())) {
            if (boss.isAlive()) fight(server, boss);
            else forget(boss);
        }
    }

    private static void checkArea(ServerLevel level, ServerPlayer player) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        int regionX = Math.floorDiv(player.getBlockX(), REGION);
        int regionZ = Math.floorDiv(player.getBlockZ(), REGION);
        String region = regionX + "," + regionZ;
        BossData data = level.getDataStorage().computeIfAbsent(BossData.TYPE);
        if (data.isUsed(region)) return;

        BlockPos flat = center(level, regionX, regionZ);
        double dx = player.getX() - flat.getX();
        double dz = player.getZ() - flat.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > WARN_RANGE || !level.isLoaded(flat)) return;

        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, flat);
        BossType type = BossType.forBiome(level.getBiome(ground));
        if (type == null) return;

        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, ground.getX() + 0.5, ground.getY() + 6,
                ground.getZ() + 0.5, 40, 0.3, 5.0, 0.3, 0.01);
        if (!region.equals(WARNED.put(player.getUUID(), region))) warn(level, player, type);

        if (distance <= SPAWN_RANGE && spawn(level, type, ground)) data.use(region);
    }

    private static void warn(ServerLevel level, ServerPlayer player, BossType type) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.literal(type.title + " is near").withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.literal(type.area).withStyle(ChatFormatting.DARK_RED)));
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.0F, 0.8F);
    }

    private static boolean spawn(ServerLevel level, BossType type, BlockPos pos) {
        Mob boss = type.body.create(level, EntitySpawnReason.EVENT);
        if (boss == null) return false;
        boss.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        set(boss, Attributes.MAX_HEALTH, type.health);
        set(boss, Attributes.ATTACK_DAMAGE, type.damage);
        set(boss, Attributes.SCALE, type.scale);
        set(boss, Attributes.KNOCKBACK_RESISTANCE, 0.8);
        set(boss, Attributes.FOLLOW_RANGE, 40);
        boss.setHealth(boss.getMaxHealth());
        boss.setCustomName(Component.literal(type.title).withStyle(ChatFormatting.RED));
        boss.setPersistenceRequired();
        boss.addTag(BOSS_TAG + type.name());

        // A helmet stops the undead ones burning at sunrise.
        boss.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        boss.setDropChance(EquipmentSlot.HEAD, 0.0F);
        if (type == BossType.WARLORD) hold(boss, Items.IRON_AXE);
        if (type == BossType.SAND_KING) hold(boss, Items.GOLDEN_SWORD);
        if (type == BossType.FROSTWARDEN || type == BossType.BOGMOTHER || type == BossType.HUNTSMAN) {
            hold(boss, Items.BOW);
        }
        return level.addFreshEntity(boss);
    }

    private static void hold(Mob mob, net.minecraft.world.item.Item item) {
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    private static void set(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                            double value) {
        var instance = mob.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    private static void fight(MinecraftServer server, Mob boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        BossType type = typeOf(boss);
        if (type == null) return;

        ServerBossEvent bar = BARS.computeIfAbsent(boss.getUUID(), id -> new ServerBossEvent(
                Component.literal(type.title), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10));
        bar.setProgress(boss.getHealth() / boss.getMaxHealth());
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(boss) < 48 * 48) bar.addPlayer(player);
            else bar.removePlayer(player);
        }

        LivingEntity target = boss.getTarget();
        if (target == null) return;
        // A power every 8 seconds, with a 1 second warning puff first.
        int phase = server.getTickCount() % 160;
        if (phase == 140) {
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, boss.getX(), boss.getY() + boss.getBbHeight(),
                    boss.getZ(), 12, 1.0, 0.5, 1.0, 0.0);
        } else if (phase == 0) {
            boolean first = (server.getTickCount() / 160) % 2 == 0;
            use(level, boss, target, first ? type.first : type.second, type);
        }
    }

    private static void use(ServerLevel level, Mob boss, LivingEntity target, BossType.Power power, BossType type) {
        List<ServerPlayer> near = level.players().stream().filter(p -> p.distanceToSqr(boss) < 8 * 8).toList();
        switch (power) {
            case LEAP -> {
                double dx = target.getX() - boss.getX();
                double dz = target.getZ() - boss.getZ();
                double length = Math.max(1, Math.sqrt(dx * dx + dz * dz));
                boss.setDeltaMovement(dx / length * 1.3, 0.55, dz / length * 1.3);
                boss.hurtMarked = true;
            }
            case SLAM -> {
                level.sendParticles(ParticleTypes.EXPLOSION, boss.getX(), boss.getY() + 0.2, boss.getZ(),
                        12, 3.0, 0.1, 3.0, 0.0);
                for (ServerPlayer player : near) {
                    player.hurtServer(level, level.damageSources().mobAttack(boss), (float) type.damage * 0.7F);
                    player.knockback(1.5, boss.getX() - player.getX(), boss.getZ() - player.getZ());
                    player.hurtMarked = true;
                }
            }
            case SUMMON -> summon(level, boss, target, type);
            case POISON -> near.forEach(p -> p.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)));
            case SLOW -> near.forEach(p -> p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1)));
        }
    }

    private static void summon(ServerLevel level, Mob boss, LivingEntity target, BossType type) {
        long alive = level.getEntitiesOfClass(Mob.class, boss.getBoundingBox().inflate(24),
                mob -> mob.isAlive() && mob.getTags().contains(MINION_TAG)).size();
        EntityType<? extends Mob> kind = switch (type) {
            case SILKFANG -> EntityType.CAVE_SPIDER;
            case SAND_KING -> EntityType.HUSK;
            case BOGMOTHER -> EntityType.SLIME;
            default -> EntityType.SPIDER;
        };
        for (long i = alive; i < Math.min(alive + 2, 4); i++) {
            Mob minion = kind.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (minion == null) return;
            minion.snapTo(boss.getX() + level.getRandom().nextInt(5) - 2, boss.getY() + 0.5,
                    boss.getZ() + level.getRandom().nextInt(5) - 2, 0.0F, 0.0F);
            minion.addTag(MINION_TAG);
            minion.setTarget(target);
            level.addFreshEntity(minion);
        }
    }

    /** A rare-or-better relic weapon, emeralds and XP. */
    private static void reward(Mob boss) {
        forget(boss);
        if (!(boss.level() instanceof ServerLevel level)) return;
        Map<WeaponTier, List<net.minecraft.world.item.Item>> pool = Weapons.pool();
        pool.keySet().removeIf(tier -> tier.ordinal() < WeaponTier.RARE.ordinal());
        ItemStack weapon = Weapons.random(pool, level.getRandom());
        if (!weapon.isEmpty()) {
            ModifierStats.apply(weapon, WeaponModifier.roll(level.getRandom()));
            boss.spawnAtLocation(level, weapon);
        }
        boss.spawnAtLocation(level, new ItemStack(Items.EMERALD, 12 + level.getRandom().nextInt(13)));
        net.minecraft.world.entity.ExperienceOrb.award(level, boss.position(), 250);
    }

    /** /relicloot locate, and /relicloot boss <name> for testing. Both need cheats. */
    private static void commands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("relicloot").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("locate").executes(context -> locate(context.getSource())))
                        .then(Commands.literal("boss")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (BossType type : BossType.values()) {
                                                builder.suggest(type.name().toLowerCase(java.util.Locale.ROOT));
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> summonCommand(context.getSource(),
                                                StringArgumentType.getString(context, "name")))))));
    }

    private static int locate(CommandSourceStack source) {
        ServerLevel level = source.getServer().getLevel(Level.OVERWORLD);
        BossData data = level.getDataStorage().computeIfAbsent(BossData.TYPE);
        int hereX = Math.floorDiv((int) source.getPosition().x, REGION);
        int hereZ = Math.floorDiv((int) source.getPosition().z, REGION);
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = hereX - 2; x <= hereX + 2; x++) {
            for (int z = hereZ - 2; z <= hereZ + 2; z++) {
                if (data.isUsed(x + "," + z)) continue;
                BlockPos pos = center(level, x, z);
                double dx = pos.getX() - source.getPosition().x;
                double dz = pos.getZ() - source.getPosition().z;
                if (dx * dx + dz * dz < bestDistance) {
                    bestDistance = dx * dx + dz * dz;
                    best = pos;
                }
            }
        }
        if (best == null) return 0;
        String text = "Nearest boss area: x " + best.getX() + ", z " + best.getZ();
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int summonCommand(CommandSourceStack source, String name) {
        for (BossType type : BossType.values()) {
            if (type.name().equalsIgnoreCase(name)) {
                return spawn(source.getLevel(), type, BlockPos.containing(source.getPosition()).north(6)) ? 1 : 0;
            }
        }
        source.sendFailure(Component.literal("Unknown boss: " + name));
        return 0;
    }
}
