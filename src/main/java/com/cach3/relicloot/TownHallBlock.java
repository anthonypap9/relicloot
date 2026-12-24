package com.cach3.relicloot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Placing it founds your town. Right-click to collect taxes and goods. */
public class TownHallBlock extends Block {
    public TownHallBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel server && placer instanceof Player player
                && !Towns.found(server, player, pos)) {
            server.destroyBlock(pos, !player.hasInfiniteMaterials());
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        TownData.Town town = Towns.townOf(server.getServer(), player.getUUID());
        if (town != null && town.hall == pos.asLong()) {
            if (!player.isShiftKeyDown() || !Construction.cancel(server, player)) Towns.collect(server, player);
        }
        else Towns.say(player, "This isn't your town hall.");
        return InteractionResult.CONSUME;
    }
}
