package com.cach3.relicloottest;

import com.cach3.relicloot.Mercenary;
import com.cach3.relicloot.RelicLoot;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Lines up characters and photographs them from the front, side and back. */
public class ModelShots implements FabricClientGameTest {
    // A man, then women: no hair piece, bun, braid, ponytail, long, and one in armour.
    private static final int[] LOOKS = {5, 102, 104, 109, 114, 111, 170};

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            world.getServer().runCommand("time set noon");
            context.runOnClient(client -> client.options.hideGui = true);
            shoot(context, world, 180, "front");
            shoot(context, world, 90, "side");
            shoot(context, world, 0, "back");
        }
    }

    private void shoot(ClientGameTestContext context, TestSingleplayerContext world, float yaw, String name) {
        world.getServer().runOnServer(server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ServerLevel level = server.overworld();
            double x = player.getX();
            double y = player.getY();
            double z = player.getZ();
            level.getEntitiesOfClass(Mercenary.class, player.getBoundingBox().inflate(32)).forEach(m -> m.discard());
            for (int i = 0; i < LOOKS.length; i++) {
                Mercenary m = RelicLoot.MERCENARY.create(level, EntitySpawnReason.COMMAND);
                m.setLook(LOOKS[i]);
                m.setNoAi(true);
                m.snapTo(x + (3 - i) * 1.15, y, z + 4.2, yaw, 0);
                m.setYHeadRot(yaw);
                m.setYBodyRot(yaw);
                if (i == LOOKS.length - 1) {
                    m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                }
                level.addFreshEntity(m);
            }
            player.connection.teleport(x, y, z, 0, 8);
        });
        context.waitTicks(40);
        context.takeScreenshot(name);
    }
}
