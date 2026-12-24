package com.cach3.relicloottest;

import java.util.ArrayList;
import java.util.List;

import com.cach3.relicloot.BuildPayloads;
import com.cach3.relicloot.Construction;
import com.cach3.relicloot.Design;
import com.cach3.relicloot.Job;
import com.cach3.relicloot.Mercenary;
import com.cach3.relicloot.RelicLoot;
import com.cach3.relicloot.Structures;
import com.cach3.relicloot.TownData;
import com.cach3.relicloot.Towns;
import com.cach3.relicloot.Workplaces;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Citizens on stepped ground, a builder making a mine and a village house, and the structure browser. */
public class ModelShots implements FabricClientGameTest {
    private static Mercenary spawn(ServerLevel level, ServerPlayer player, TownData.Town town, Job job, BlockPos at) {
        Mercenary citizen = RelicLoot.MERCENARY.create(level, EntitySpawnReason.MOB_SUMMONED);
        citizen.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        citizen.settle(player, at);
        level.addFreshEntity(citizen);
        town.members.put(citizen.getUUID().toString(), new TownData.Member(job.ordinal(), List.of(8, 8, 8, 8), 0));
        player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
        citizen.handleAction(player, job.ordinal());
        return citizen;
    }

    private static void files() {
        try {
            // A tiny .schem: 3x3x3 cube of bricks.
            CompoundTag schem = new CompoundTag();
            schem.putShort("Width", (short) 3);
            schem.putShort("Height", (short) 3);
            schem.putShort("Length", (short) 3);
            CompoundTag palette = new CompoundTag();
            palette.putInt("minecraft:bricks", 0);
            schem.put("Palette", palette);
            schem.putByteArray("BlockData", new byte[27]);
            NbtIo.writeCompressed(schem, Structures.folder().resolve("brick_cube.schem"));
            // A tiny .litematic: 2x2x2 of glass with a negative size.
            CompoundTag region = new CompoundTag();
            CompoundTag pos = new CompoundTag();
            pos.putInt("x", 0);
            pos.putInt("y", 0);
            pos.putInt("z", 0);
            CompoundTag size = new CompoundTag();
            size.putInt("x", -2);
            size.putInt("y", 2);
            size.putInt("z", 2);
            ListTag states = new ListTag();
            for (String name : new String[]{"minecraft:air", "minecraft:glass"}) {
                CompoundTag s = new CompoundTag();
                s.putString("Name", name);
                states.add(s);
            }
            region.put("Position", pos);
            region.put("Size", size);
            region.put("BlockStatePalette", states);
            region.putLongArray("BlockStates", new long[]{0x5555L});
            CompoundTag regions = new CompoundTag();
            regions.put("main", region);
            CompoundTag root = new CompoundTag();
            root.put("Regions", regions);
            NbtIo.writeCompressed(root, Structures.folder().resolve("glass_box.litematic"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        files();
        context.runOnClient(client -> client.options.menuBackgroundBlurriness().set(0));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("time set noon");
            server.runCommand("gamemode creative @a");
            server.runCommand("tp @a 0 110 0");
            context.waitTicks(40);
            server.runCommand("fill -30 90 -14 30 94 46 minecraft:stone");
            server.runCommand("fill -30 95 -14 30 100 46 minecraft:stone");
            // A field in three steps.
            server.runCommand("fill 10 100 2 11 100 7 minecraft:grass_block");
            server.runCommand("fill 12 101 2 13 101 7 minecraft:grass_block");
            server.runCommand("fill 14 102 2 15 102 7 minecraft:dirt");
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                ServerPlayer player = s.getPlayerList().getPlayers().get(0);
                List<Long> chunks = new ArrayList<>();
                for (int x = -2; x <= 2; x++) {
                    for (int z = -1; z <= 3; z++) chunks.add(new ChunkPos(x, z).toLong());
                }
                TownData.Town town = new TownData.Town(new BlockPos(0, 100, 0).asLong(), chunks, java.util.Map.of(),
                        List.of(), List.of(), List.of(), List.of());
                Towns.data(s).towns.put(player.getUUID().toString(), town);
                Workplaces.addField(level, player, new BlockPos(10, 100, 2), new BlockPos(15, 100, 7));
                spawn(level, player, town, Job.FARMER, new BlockPos(8, 101, 4));
                spawn(level, player, town, Job.FARMER, new BlockPos(8, 101, 5));
                Mercenary miner = spawn(level, player, town, Job.MINER, new BlockPos(2, 101, -3));
                spawn(level, player, town, Job.BUILDER, new BlockPos(-6, 101, -3));
                spawn(level, player, town, Job.BUILDER, new BlockPos(-7, 101, -3));
                player.getInventory().setSelectedSlot(0);
                player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                player.teleportTo(2.5, 101, -1.5);
                player.interactOn(miner, InteractionHand.MAIN_HAND);
            });
            context.waitTicks(10);
            context.takeScreenshot("miner_status");
            context.setScreen(() -> null);

            server.runCommand("item replace entity @a weapon.mainhand with relicloot:builder_plan");
            server.runCommand("tp @a 0 104 -6 0 30");
            context.waitTicks(20);
            server.runOnServer(s -> Construction.openScreen(s.getPlayerList().getPlayers().get(0)));
            context.waitTicks(20);
            context.clickScreenButton("Premade structures...");
            context.waitTicks(40);
            context.takeScreenshot("browser");
            context.clickScreenButton("Glass box  (your file)");
            context.waitTicks(20);
            context.takeScreenshot("litematic");
            context.clickScreenButton("Premade structures...");
            context.waitTicks(20);
            context.clickScreenButton("Brick cube  (your file)");
            context.waitTicks(20);
            context.takeScreenshot("schem");
            context.setScreen(() -> null);

            String house = "minecraft:village/plains/houses/plains_small_house_1";
            context.runOnClient(client -> {
                // South-facing: mine at the origin, house off to the side.
                ClientPlayNetworking.send(new BuildPayloads.Order(Design.MINE.ordinal(),
                        new BlockPos(0, 100, 0), new BlockPos(0, 100, 0), 0, false, ""));
                ClientPlayNetworking.send(new BuildPayloads.Order(Design.STRUCTURE.ordinal(),
                        new BlockPos(-14, 100, 2), new BlockPos(-14, 100, 2), 0, false, house));
            });
            context.waitTicks(20);
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a -2 116 -12 0 45");
            context.waitTicks(2400);
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                TownData.Town town = Towns.data(s).towns.values().iterator().next();
                int crops = 0;
                for (BlockPos p : BlockPos.betweenClosed(new BlockPos(10, 101, 2), new BlockPos(15, 103, 7))) {
                    if (level.getBlockState(p).is(Blocks.WHEAT)) crops++;
                }
                int house1 = 0;
                for (BlockPos p : BlockPos.betweenClosed(new BlockPos(-20, 101, 2), new BlockPos(-8, 110, 14))) {
                    if (!level.getBlockState(p).isAir()) house1++;
                }
                System.out.println("RESULT crops " + crops + "/36 mines " + town.mines.size() + " queued "
                        + town.builds.size() + " houseBlocks " + house1
                        + " list " + Structures.list(s).size());
            });
            context.takeScreenshot("town");
        }
    }
}
