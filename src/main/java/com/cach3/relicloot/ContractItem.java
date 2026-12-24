package com.cach3.relicloot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Use on the ground to hire a mercenary. */
public class ContractItem extends Item {
    private final boolean archer;

    public ContractItem(Properties properties, boolean archer) {
        super(properties);
        this.archer = archer;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Mercenary mercenary = RelicLoot.MERCENARY.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (mercenary == null) return InteractionResult.FAIL;
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        mercenary.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot() + 180, 0.0F);
        mercenary.hire(player, archer);
        level.addFreshEntity(mercenary);
        level.playSound(null, pos, SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
        if (!player.hasInfiniteMaterials()) context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
