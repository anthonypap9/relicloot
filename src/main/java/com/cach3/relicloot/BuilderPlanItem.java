package com.cach3.relicloot;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Sneak-use to change design, use on the ground to order it. */
public class BuilderPlanItem extends Item {
    public BuilderPlanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel) Construction.cycle(player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel level) {
            if (player.isShiftKeyDown()) Construction.cycle(player);
            else Construction.order(level, player, context.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }
}
