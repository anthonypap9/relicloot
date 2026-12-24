package com.cach3.relicloot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Click once to see the XP value, click again within 5 seconds to strip the weapon. */
public class SalvageStationBlock extends Block {
    private static final double ENCHANT_XP_MULTIPLIER = 1.5;
    private static final int CONFIRM_TICKS = 100;

    private record Pending(BlockPos pos, ItemStack stack, long expires) {}

    private final Map<UUID, Pending> pending = new HashMap<>();

    public SalvageStationBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        ItemStack held = player.getMainHandItem();
        int xp = Weapons.isWeapon(held) ? valueOf(held) : 0;
        if (xp <= 0) {
            player.displayClientMessage(Component.literal("Hold an enchanted or modified weapon to salvage it."), true);
            return InteractionResult.CONSUME;
        }

        Pending last = pending.get(player.getUUID());
        boolean confirmed = last != null && last.pos().equals(pos) && server.getGameTime() <= last.expires()
                && ItemStack.matches(last.stack(), held);
        if (!confirmed) {
            pending.put(player.getUUID(), new Pending(pos.immutable(), held.copy(), server.getGameTime() + CONFIRM_TICKS));
            player.displayClientMessage(Component.literal("Salvage for " + xp + " XP? Click again to confirm.")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        pending.remove(player.getUUID());
        // Curses stay on the weapon.
        EnchantmentHelper.updateEnchantments(held,
                enchantments -> enchantments.removeIf(enchantment -> !enchantment.is(EnchantmentTags.CURSE)));
        held.remove(RelicLoot.MODIFIER.get());
        ExperienceOrb.award(server, Vec3.atCenterOf(pos.above()), xp);
        server.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    private static int valueOf(ItemStack stack) {
        int enchantXp = 0;
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (!enchantment.is(EnchantmentTags.CURSE)) {
                enchantXp += enchantment.value().getMinCost(entry.getIntValue());
            }
        }
        WeaponModifier mod = WeaponModifier.byId(stack.get(RelicLoot.MODIFIER.get()));
        return (int) Math.ceil(enchantXp * ENCHANT_XP_MULTIPLIER) + (mod == null ? 0 : mod.salvageXp);
    }
}
