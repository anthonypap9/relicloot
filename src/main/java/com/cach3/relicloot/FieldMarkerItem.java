package com.cach3.relicloot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Click two corners to declare a field. Sneak-click inside a field to remove it. */
public class FieldMarkerItem extends Item {
    private static final Map<UUID, BlockPos> CORNER = new HashMap<>();

    public FieldMarkerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();
        if (level.getBlockState(pos).canBeReplaced()) pos = pos.below();
        if (player.isShiftKeyDown()) {
            Workplaces.removeField(level, player, pos);
            return InteractionResult.SUCCESS;
        }
        BlockPos first = CORNER.remove(player.getUUID());
        if (first == null) {
            CORNER.put(player.getUUID(), pos);
            Towns.say(player, "First corner set. Click the opposite corner.");
        } else {
            Workplaces.addField(level, player, first, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
