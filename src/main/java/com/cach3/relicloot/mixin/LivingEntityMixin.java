package com.cach3.relicloot.mixin;

import com.cach3.relicloot.RelicLoot;
import com.cach3.relicloot.WeaponModifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Bows, crossbows and thrown weapons don't use attack damage, so scale the hit instead. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float relicloot$scaleRanged(float amount, ServerLevel level, DamageSource source) {
        if (!(source.getDirectEntity() instanceof Projectile)) return amount;
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null) return amount;
        WeaponModifier mod = WeaponModifier.byId(weapon.get(RelicLoot.MODIFIER));
        return mod == null ? amount : (float) (amount * (1 + mod.damage));
    }
}
