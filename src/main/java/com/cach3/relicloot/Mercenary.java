package com.cach3.relicloot;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A hired fighter. Skins 0 and 1 are male, 2 and 3 are female. */
public class Mercenary extends PathfinderMob implements RangedAttackMob {
    public static final int SKINS = 204;
    /** Skins below this index are men, the rest women. */
    public static final int MALE_SKINS = 102;
    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(Mercenary.class, EntityDataSerializers.INT);

    private UUID owner;
    private boolean staying;
    private boolean archer;
    private boolean citizen;
    private boolean royal;
    private Job job = Job.NONE;
    private BlockPos home = BlockPos.ZERO;
    private Goal combat;

    public Mercenary(EntityType<? extends Mercenary> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.ATTACK_SPEED, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    public void hire(Player player, boolean ranged) {
        owner = player.getUUID();
        archer = ranged;
        entityData.set(SKIN, random.nextInt(SKINS));
        ItemStack weapon = new ItemStack(ranged ? Items.BOW : Items.IRON_SWORD);
        weapon.set(RelicLoot.ISSUED, true);
        setItemSlot(EquipmentSlot.MAINHAND, weapon);
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        setPersistenceRequired();
        setCustomName(Component.literal(ranged ? "Hired Archer" : "Hired Blade"));
        randomHeight();
        addCombatGoal();
    }

    private static final String[] MALE = {"Aldric", "Borin", "Cassian", "Doran", "Emeric", "Stavros", "Nikos", "Osric"};
    private static final String[] FEMALE = {"Alys", "Brenna", "Celia", "Daphne", "Elena", "Maren", "Thalia", "Wren"};

    public void settle(Player player, BlockPos where) {
        owner = player.getUUID();
        citizen = true;
        home = where;
        int skin = random.nextInt(SKINS);
        entityData.set(SKIN, skin);
        String[] names = skin < MALE_SKINS ? MALE : FEMALE;
        setCustomName(Component.literal(names[random.nextInt(names.length)]));
        setPersistenceRequired();
        randomHeight();
    }

    private void randomHeight() {
        var scale = getAttribute(Attributes.SCALE);
        if (scale != null) {
            double base = skin() < MALE_SKINS ? 0.95 : 0.89;
            scale.setBaseValue(base + random.nextDouble() * 0.14);
        }
    }

    private boolean fights() {
        return !citizen || job.fights();
    }

    private boolean follows() {
        return !citizen || royal;
    }

    /** Changes a citizen's job, swapping tools and combat behaviour. */
    private void setJob(Player player, Job next, List<Integer> stats) {
        giveBack(player, EquipmentSlot.MAINHAND);
        job = next;
        if (!next.fights()) royal = false;
        archer = next == Job.ARCHER;
        ItemStack tool = new ItemStack(next.tool);
        if (!tool.isEmpty()) {
            tool.set(RelicLoot.ISSUED, true);
            setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
        setItemSlot(EquipmentSlot.MAINHAND, tool);
        // Endurance makes tougher fighters, strength hits harder.
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(20 + stats.get(3) * 2);
        var damage = getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(1 + stats.get(0) * 0.3);
        setHealth(getMaxHealth());
        addCombatGoal();
    }

    public void handleAction(ServerPlayer player, int action) {
        if (!citizen || !player.getUUID().equals(owner) || distanceToSqr(player) > 64) return;
        TownData.Town town = Towns.townOf(player.level().getServer(), owner);
        if (town == null) return;
        TownData.Member member = town.members.get(getUUID().toString());
        if (member == null) return;

        if (action == CitizenPayloads.Action.ROYAL) {
            if (!job.fights()) return;
            if (!royal && royalGuards(player) >= 4) {
                say(player, "You already have 4 royal guards.");
                return;
            }
            royal = !royal;
            say(player, royal ? "My life for yours." : "Back to guarding the town.");
        } else if (action >= 0 && action < Job.values().length) {
            member.job = action;
            member.work = 0;
            setJob(player, Job.byIndex(action), member.stats);
            Towns.data(player.level().getServer()).setDirty();
        }
    }

    private int royalGuards(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Mercenary.class, player.getBoundingBox().inflate(64),
                other -> other.royal && player.getUUID().equals(other.owner)).size();
    }

    private void openScreen(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        TownData.Town town = Towns.townOf(serverPlayer.level().getServer(), owner);
        TownData.Member member = town == null ? null : town.members.get(getUUID().toString());
        if (member == null) {
            say(player, "I have no town to serve.");
            return;
        }
        int[] stats = member.stats.stream().mapToInt(Integer::intValue).toArray();
        ServerPlayNetworking.send(serverPlayer,
                new CitizenPayloads.Open(getId(), getName().getString(), member.job, stats, royal, status(town)));
    }

    /** What this citizen is doing, or what they are missing. */
    private String status(TownData.Town town) {
        ServerLevel level = (ServerLevel) level();
        return switch (job) {
            case FARMER -> town.fields.isEmpty() ? "No field yet: click two corners with the Field Marker."
                    : Workplaces.farmTarget(level, town, workerIndex(town), blockPosition()) == null
                    ? "No dirt or grass to farm in my field." : "Working the field.";
            case MINER -> !town.mines.isEmpty() ? "Working the mine."
                    : town.builds.stream().anyMatch(b -> b.design == Design.MINE.ordinal())
                    ? "Waiting for the builders to finish the mine."
                    : "No mine yet: order one in the Builder's Plan.";
            case BUILDER -> town.builds.isEmpty() ? "Nothing ordered in the Builder's Plan." : "Building.";
            case NONE -> "Give me a job.";
            default -> "";
        };
    }

    private void leaveTown() {
        if (!citizen || !(level() instanceof ServerLevel level)) return;
        TownData.Town town = Towns.townOf(level.getServer(), owner);
        if (town != null && town.members.remove(getUUID().toString()) != null) {
            Towns.data(level.getServer()).setDirty();
        }
    }

    @Override
    public void die(DamageSource source) {
        leaveTown();
        super.die(source);
    }

    /** Used by the screenshot test. */
    public void setLook(int look) {
        entityData.set(SKIN, look);
    }

    public int skin() {
        return entityData.get(SKIN);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new FollowOwnerGoal());
        goalSelector.addGoal(3, new WorkGoal());
        goalSelector.addGoal(4, new TownLifeGoal());
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
    }

    private void addCombatGoal() {
        if (combat != null) goalSelector.removeGoal(combat);
        combat = null;
        if (!fights()) {
            setTarget(null);
            return;
        }
        combat = archer
                ? new RangedAttackGoal(this, 1.0, 30, 16.0F)
                : new MeleeAttackGoal(this, 1.15, true);
        goalSelector.addGoal(2, combat);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 100 == 0 && getTarget() == null) heal(1.0F);
        if (tickCount % 10 != 0 || !fights()) return;
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || distanceToSqr(target) > 32 * 32)) setTarget(null);
        if (getTarget() != null) return;

        Player boss = follows() ? owner() : null;
        LivingEntity next = null;
        if (boss != null) {
            next = boss.getLastHurtByMob();
            if (next == null) next = boss.getLastHurtMob();
        }
        if (next == null) next = getLastHurtByMob();
        if (next == null) {
            next = level.getEntitiesOfClass(Monster.class, getBoundingBox().inflate(12),
                            monster -> !(monster instanceof Creeper) && hasLineOfSight(monster))
                    .stream().findFirst().orElse(null);
        }
        if (next != null && next.isAlive() && canFight(next)) setTarget(next);
    }

    private boolean canFight(LivingEntity target) {
        return !(target instanceof Mercenary) && !(target instanceof Player) && distanceToSqr(target) < 24 * 24;
    }

    private Player owner() {
        return owner == null ? null : level().getPlayerByUUID(owner);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() != null && source.getEntity().getUUID().equals(owner)) return false;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel level)) return;
        ItemStack weapon = getMainHandItem();
        ItemStack ammo = new ItemStack(Items.ARROW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo, power, weapon);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        double dy = target.getY(0.333) - arrow.getY() + Math.sqrt(dx * dx + dz * dz) * 0.2;
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, dx, dy, dz, 1.6F, 3.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getUUID().equals(owner)) return super.mobInteract(player, hand);
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        ItemStack held = player.getItemInHand(hand);

        if (held.isEmpty() && player.isShiftKeyDown()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) giveBack(player, slot);
            say(player, "Here's your gear.");
        } else if (held.isEmpty() && citizen) {
            openScreen(player);
        } else if (held.isEmpty()) {
            staying = !staying;
            getNavigation().stop();
            say(player, staying ? "Holding here." : "Following you.");
        } else if (held.is(Items.PAPER) && player.isShiftKeyDown()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) giveBack(player, slot);
            say(player, "Contract over. Farewell.");
            leaveTown();
            discard();
        } else {
            Equippable equippable = held.get(DataComponents.EQUIPPABLE);
            EquipmentSlot slot = null;
            if (equippable != null && equippable.slot().isArmor()) slot = equippable.slot();
            // Archers keep using bows and blades keep using melee weapons.
            else if (Weapons.isWeapon(held) && archer == held.is(Items.BOW)) slot = EquipmentSlot.MAINHAND;
            if (slot == null) {
                say(player, archer ? "I only shoot a bow." : "I can't use that.");
            } else {
                giveBack(player, slot);
                setItemSlot(slot, held.split(1));
                setDropChance(slot, 2.0F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Returns your gear. Issued starter weapons stay with the mercenary. */
    private void giveBack(Player player, EquipmentSlot slot) {
        ItemStack stack = getItemBySlot(slot);
        if (stack.isEmpty() || stack.has(RelicLoot.ISSUED)) return;
        ItemStack copy = stack.copy();
        setItemSlot(slot, ItemStack.EMPTY);
        if (!player.getInventory().add(copy)) player.drop(copy, false);
    }

    private void say(Player player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (owner != null) output.putString("Owner", owner.toString());
        output.putBoolean("Staying", staying);
        output.putBoolean("Archer", archer);
        output.putBoolean("Citizen", citizen);
        output.putBoolean("Royal", royal);
        output.putInt("Job", job.ordinal());
        output.putLong("Home", home.asLong());
        output.putInt("Look", skin());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        owner = input.getString("Owner").map(UUID::fromString).orElse(null);
        staying = input.getBooleanOr("Staying", false);
        archer = input.getBooleanOr("Archer", false);
        citizen = input.getBooleanOr("Citizen", false);
        royal = input.getBooleanOr("Royal", false);
        job = Job.byIndex(input.getIntOr("Job", 0));
        home = BlockPos.of(input.getLongOr("Home", 0L));
        int look = input.getIntOr("Look", -1);
        if (look < 0) {
            // Saves from 0.4 and older had 4 skins: 0-1 men, 2-3 women.
            int old = input.getIntOr("Skin", 0);
            look = (old < 2 ? 0 : MALE_SKINS) + Math.floorMod(getUUID().hashCode(), MALE_SKINS);
        }
        entityData.set(SKIN, Math.min(look, SKINS - 1));
        addCombatGoal();
    }

    /** Citizens stroll around home and walk back if they stray. */
    private class TownLifeGoal extends Goal {
        TownLifeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (job == Job.BUILDER && getTarget() == null && site() != null && random.nextInt(10) == 0) return true;
            return citizen && !royal && getTarget() == null && random.nextInt(60) == 0;
        }

        @Override
        public void start() {
            BlockPos site = job == Job.BUILDER ? site() : null;
            if (site != null) {
                getNavigation().moveTo(site.getX() + 0.5 + random.nextInt(9) - 4, site.getY() + 1,
                        site.getZ() + 0.5 + random.nextInt(9) - 4, 0.9);
                swing(InteractionHand.MAIN_HAND);
                return;
            }
            if (job == Job.MINER && level() instanceof ServerLevel) return;
            boolean strayed = distanceToSqr(home.getX(), home.getY(), home.getZ()) > 144;
            double x = home.getX() + 0.5 + (strayed ? 0 : random.nextInt(17) - 8);
            double z = home.getZ() + 0.5 + (strayed ? 0 : random.nextInt(17) - 8);
            getNavigation().moveTo(x, home.getY(), z, 0.8);
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() == null && !royal && !getNavigation().isDone();
        }
    }

    /** Where the town is currently building, if anywhere. */
    private BlockPos site() {
        if (!(level() instanceof ServerLevel level)) return null;
        TownData.Town town = Towns.townOf(level.getServer(), owner);
        return town == null || town.builds.isEmpty() ? null : BlockPos.of(town.builds.get(0).origin);
    }

    /** Position among citizens with the same job, used to share out workplaces. */
    private int workerIndex(TownData.Town town) {
        String me = getUUID().toString();
        return (int) town.members.entrySet().stream()
                .filter(e -> e.getValue().job == job.ordinal() && e.getKey().compareTo(me) < 0).count();
    }

    /** Farmers tend their field; miners go to the working face. */
    private class WorkGoal extends Goal {
        private BlockPos target;
        private int time;
        private int nextLook;

        WorkGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!citizen || (job != Job.FARMER && job != Job.MINER) || tickCount < nextLook) return false;
            nextLook = tickCount + 20;
            if (!(level() instanceof ServerLevel level)) return false;
            TownData.Town town = Towns.townOf(level.getServer(), owner);
            if (town == null) return false;
            target = job == Job.FARMER
                    ? Workplaces.farmTarget(level, town, workerIndex(town), blockPosition())
                    : Workplaces.mineFace(town, workerIndex(town));
            return target != null;
        }

        @Override
        public void start() {
            time = 0;
            getNavigation().moveTo(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5, 0.8);
        }

        @Override
        public boolean canContinueToUse() {
            return time < 200 && citizen && (job == Job.FARMER || job == Job.MINER);
        }

        @Override
        public void tick() {
            time++;
            if (!(level() instanceof ServerLevel level)) return;
            boolean there = distanceToSqr(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5) < 6.5;
            if (there && time % 20 == 10) {
                swing(InteractionHand.MAIN_HAND);
                if (job == Job.FARMER) {
                    TownData.Town town = Towns.townOf(level.getServer(), owner);
                    if (town != null && !town.fields.isEmpty()) Workplaces.farm(level, town, workerIndex(town), target);
                    time = 200;
                }
            } else if (!there && getNavigation().isDone() && time % 20 == 0) {
                getNavigation().moveTo(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5, 0.8);
                // Stuck for a long time (deep mine, odd terrain): move there directly.
                if (time >= 160) teleportTo(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5);
            }
        }
    }

    private class FollowOwnerGoal extends Goal {
        FollowOwnerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Player player = owner();
            return follows() && !staying && getTarget() == null && player != null && distanceToSqr(player) > 36;
        }

        @Override
        public void tick() {
            Player player = owner();
            if (player == null) return;
            if (distanceToSqr(player) > 24 * 24 && player.onGround()) {
                teleportTo(player.getX(), player.getY(), player.getZ());
            } else if (tickCount % 5 == 0) {
                getNavigation().moveTo(player, 1.2);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }
}
