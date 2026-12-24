package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;

/** Use inside your claim to move in a new citizen. Needs a free bed. */
public class SettlerItem extends Item {
    public SettlerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (town == null || !town.chunks.contains(new ChunkPos(pos).toLong())) {
            Towns.say(player, "Use this inside your own claim.");
            return InteractionResult.FAIL;
        }
        if (town.members.size() >= Towns.beds(level, town)) {
            Towns.say(player, "No free bed. Place another one.");
            return InteractionResult.FAIL;
        }
        Mercenary citizen = RelicLoot.MERCENARY.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (citizen == null) return InteractionResult.FAIL;
        citizen.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot() + 180, 0.0F);
        citizen.settle(player, pos);
        level.addFreshEntity(citizen);

        List<Integer> stats = new ArrayList<>();
        for (int i = 0; i < 4; i++) stats.add(1 + (level.getRandom().nextInt(10) + level.getRandom().nextInt(10)) / 2);
        town.members.put(citizen.getUUID().toString(), new TownData.Member(Job.NONE.ordinal(), stats, 0));
        Towns.data(level.getServer()).setDirty();
        Towns.say(player, "A new citizen arrived. Right-click them to give a job.");
        if (!player.hasInfiniteMaterials()) context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
