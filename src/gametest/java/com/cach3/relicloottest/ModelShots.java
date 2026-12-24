package com.cach3.relicloottest;

import java.util.ArrayList;
import java.util.List;

import com.cach3.relicloot.Construction;
import com.cach3.relicloot.Design;
import com.cach3.relicloot.Job;
import com.cach3.relicloot.TownData;
import com.cach3.relicloot.Towns;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Builds a mine on a stone platform, lets it run, and photographs it and the builder screen. */
public class ModelShots implements FabricClientGameTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 100, 0);

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.menuBackgroundBlurriness().set(0));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("time set noon");
            server.runCommand("tp @a 0 110 0");
            context.waitTicks(40);
            server.runCommand("fill -20 80 -12 20 90 46 minecraft:stone");
            server.runCommand("fill -20 91 -12 20 100 46 minecraft:stone");
            server.runCommand("effect give @a minecraft:night_vision 9999 0 true");
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                for (Design.Placement p : Design.MINE.plan(level, ORIGIN, ORIGIN, Direction.SOUTH)) {
                    level.setBlock(p.pos(), p.state(),
                            p.state().is(Blocks.RAIL) ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL);
                }
                ServerPlayer player = s.getPlayerList().getPlayers().get(0);
                List<Long> chunks = new ArrayList<>();
                for (int x = -2; x <= 2; x++) {
                    for (int z = -1; z <= 3; z++) chunks.add(new ChunkPos(x, z).toLong());
                }
                TownData.Town town = new TownData.Town(ORIGIN.asLong(), chunks, java.util.Map.of(), List.of(),
                        List.of(), List.of(), List.of());
                for (int i = 0; i < 3; i++) {
                    town.members.put("test" + i, new TownData.Member(Job.MINER.ordinal(), List.of(5, 5, 5, 5), 0));
                }
                town.mines.add(new TownData.Mine(ORIGIN.asLong(), Direction.SOUTH.get2DDataValue(), 0, ""));
                Towns.data(s).towns.put(player.getUUID().toString(), town);
            });
            server.runCommand("fill 8 100 2 13 100 7 minecraft:dirt");
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                ServerPlayer player = s.getPlayerList().getPlayers().get(0);
                com.cach3.relicloot.Workplaces.addField(level, player, new BlockPos(8, 100, 2), new BlockPos(13, 100, 7));
                TownData.Town town = Towns.townOf(s, player.getUUID());
                town.members.clear();
                Job[] jobs = {Job.FARMER, Job.MINER, Job.FARMER};
                for (int i = 0; i < jobs.length; i++) {
                    var citizen = com.cach3.relicloot.RelicLoot.MERCENARY.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                    BlockPos at = new BlockPos(6 - i, 101, 10);
                    citizen.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                    citizen.settle(player, at);
                    level.addFreshEntity(citizen);
                    town.members.put(citizen.getUUID().toString(), new TownData.Member(jobs[i].ordinal(), List.of(5, 5, 5, 5), 0));
                    try {
                        var m = citizen.getClass().getDeclaredMethod("setJob", net.minecraft.world.entity.player.Player.class, Job.class, List.class);
                        m.setAccessible(true);
                        m.invoke(citizen, player, jobs[i], List.of(5, 5, 5, 5));
                    } catch (ReflectiveOperationException e) {
                        throw new RuntimeException(e);
                    }
                }
            });
            context.runOnClient(client -> client.options.hideGui = true);
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a -9 108 -3 -45 35");
            context.waitTicks(300);
            context.takeScreenshot("mine_top");
            context.waitTicks(1500);
            server.runOnServer(s -> {
                TownData.Town town = Towns.data(s).towns.values().iterator().next();
                StringBuilder out = new StringBuilder("MINE progress " + town.mines.get(0).progress + " chests:");
                for (int x = -3; x <= -2; x++) {
                    for (int z = 1; z <= 3; z++) {
                        if (s.overworld().getBlockEntity(ORIGIN.offset(-x, 1, z)) instanceof Container c) {
                            for (int i = 0; i < c.getContainerSize(); i++) {
                                if (!c.getItem(i).isEmpty()) out.append(' ').append(c.getItem(i));
                            }
                        }
                    }
                }
                System.out.println(out);
            });
            context.takeScreenshot("mine_later");
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                int crops = 0;
                for (BlockPos p : BlockPos.betweenClosed(new BlockPos(8, 101, 2), new BlockPos(13, 101, 7))) {
                    if (level.getBlockState(p).is(Blocks.WHEAT)) crops++;
                }
                StringBuilder out = new StringBuilder("FARM crops " + crops + "/36");
                for (var e : level.getAllEntities()) {
                    if (e instanceof com.cach3.relicloot.Mercenary) out.append(" citizen at ").append(e.blockPosition().toShortString());
                }
                System.out.println(out);
            });
            server.runCommand("tp @a 11 106 -3 0 40");
            context.waitTicks(40);
            context.takeScreenshot("farm");
            server.runCommand("tp @a 0 92 13 0 20");
            context.waitTicks(40);
            context.takeScreenshot("mine_bottom");

            server.runCommand("gamemode creative @a");
            server.runCommand("tp @a 0 101 -5 0 20");
            server.runCommand("item replace entity @a weapon.mainhand with relicloot:builder_plan");
            context.waitTicks(20);
            context.runOnClient(client -> client.options.hideGui = false);
            server.runOnServer(s -> Construction.openScreen(s.getPlayerList().getPlayers().get(0)));
            context.waitTicks(20);
            context.takeScreenshot("builder_house");
            context.clickScreenButton("Castle keep");
            context.waitTicks(10);
            context.takeScreenshot("builder_keep");
            context.clickScreenButton("Pay with emeralds");
            server.runCommand("tp @a 0 104 -8 0 25");
            context.waitTicks(30);
            context.takeScreenshot("ghost");
        }
    }
}
