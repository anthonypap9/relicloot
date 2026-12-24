package com.cach3.relicloot;

import java.util.EnumSet;
import java.util.UUID;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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
    public static final int SKINS = 4;
    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(Mercenary.class, EntityDataSerializers.INT);

    private UUID owner;
    private boolean staying;
    private boolean archer;

    public Mercenary(EntityType<? extends Mercenary> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30)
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
        addCombatGoal();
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
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
    }

    private void addCombatGoal() {
        goalSelector.addGoal(2, archer
                ? new RangedAttackGoal(this, 1.0, 30, 16.0F)
                : new MeleeAttackGoal(this, 1.15, true));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 100 == 0 && getTarget() == null) heal(1.0F);
        if (tickCount % 10 != 0) return;
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || distanceToSqr(target) > 32 * 32)) setTarget(null);
        if (getTarget() != null) return;

        Player boss = owner();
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
        } else if (held.isEmpty()) {
            staying = !staying;
            getNavigation().stop();
            say(player, staying ? "Holding here." : "Following you.");
        } else if (held.is(Items.PAPER) && player.isShiftKeyDown()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) giveBack(player, slot);
            say(player, "Contract over. Farewell.");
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
        output.putInt("Skin", skin());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        owner = input.getString("Owner").map(UUID::fromString).orElse(null);
        staying = input.getBooleanOr("Staying", false);
        archer = input.getBooleanOr("Archer", false);
        entityData.set(SKIN, input.getIntOr("Skin", 0));
        addCombatGoal();
    }

    private class FollowOwnerGoal extends Goal {
        FollowOwnerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Player player = owner();
            return !staying && getTarget() == null && player != null && distanceToSqr(player) > 36;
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
