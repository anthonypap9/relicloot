package com.cach3.relicloot;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Opens once: throws out one random weapon with a random modifier, then disappears. */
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
        ItemStack loot = Weapons.random(random);
        if (loot.isEmpty()) return InteractionResult.CONSUME;

        if (random.nextFloat() < ENCHANT_CHANCE) {
            Optional<HolderSet.Named<Enchantment>> options = server.registryAccess()
                    .registryOrThrow(Registries.ENCHANTMENT).getTag(EnchantmentTags.ON_RANDOM_LOOT);
            loot = EnchantmentHelper.enchantItem(random, loot, 5 + random.nextInt(26),
                    server.registryAccess(), options);
        }
        loot.set(RelicLoot.MODIFIER.get(), WeaponModifier.roll(random).name());

        server.removeBlock(pos, false);
        popResource(server, pos, loot);
        server.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 1.0F);
        server.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.2);
        return InteractionResult.CONSUME;
    }
}
