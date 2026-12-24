package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Opens once: rolls one weapon by rarity, with a random modifier, then disappears. */
public class RelicChestBlock extends Block {
    private static final float ENCHANT_CHANCE = 0.5F;

    public RelicChestBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        RandomSource random = server.getRandom();
        Map<WeaponTier, List<Item>> pool = Weapons.pool();
        ItemStack loot = Weapons.random(pool, random);
        if (loot.isEmpty()) return InteractionResult.CONSUME;

        if (random.nextFloat() < ENCHANT_CHANCE) {
            Optional<HolderSet.Named<Enchantment>> options = server.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT);
            loot = EnchantmentHelper.enchantItem(random, loot, 5 + random.nextInt(26),
                    server.registryAccess(), options);
        }
        ModifierStats.apply(loot, WeaponModifier.roll(random));

        server.removeBlock(pos, false);
        List<ItemStack> reel = new ArrayList<>();
        for (int i = 0; i < CaseOpenPayload.LENGTH; i++) {
            reel.add(i == CaseOpenPayload.WINNER ? loot.copy() : Weapons.random(pool, random));
        }
        // Handed over right away, so closing the screen or disconnecting can't lose it.
        if (!player.getInventory().add(loot)) player.drop(loot, false);
        if (player instanceof ServerPlayer serverPlayer) {
            ServerPlayNetworking.send(serverPlayer, new CaseOpenPayload(reel));
        }
        server.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 1.0F);
        server.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.2);
        return InteractionResult.CONSUME;
    }
}
