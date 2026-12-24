package com.cach3.relicloot;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(RelicLoot.ID)
public class RelicLoot {
    public static final String ID = "relicloot";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ID);

    public static final DeferredBlock<RelicChestBlock> RELIC_CHEST = BLOCKS.register("relic_chest",
            () -> new RelicChestBlock(BlockBehaviour.Properties.of()
                    .strength(2.5F).sound(SoundType.WOOD).lightLevel(state -> 7)));

    public static final DeferredBlock<SalvageStationBlock> SALVAGE_STATION = BLOCKS.register("salvage_station",
            () -> new SalvageStationBlock(BlockBehaviour.Properties.of()
                    .strength(3.0F).sound(SoundType.STONE)));

    /** The id of the Terraria-style modifier stored on a weapon. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MODIFIER =
            COMPONENTS.register("modifier", () -> DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());

    static {
        ITEMS.registerSimpleBlockItem("relic_chest", RELIC_CHEST);
        ITEMS.registerSimpleBlockItem("salvage_station", SALVAGE_STATION);
    }

    public RelicLoot(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener(this::addToCreativeTab);

        NeoForge.EVENT_BUS.addListener(this::applyMeleeStats);
        NeoForge.EVENT_BUS.addListener(this::applyRangedStats);
        NeoForge.EVENT_BUS.addListener(this::showModifier);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(RELIC_CHEST.get());
            event.accept(SALVAGE_STATION.get());
        }
    }

    private static WeaponModifier modifierOf(ItemStack stack) {
        return WeaponModifier.byId(stack.get(MODIFIER.get()));
    }

    private void applyMeleeStats(ItemAttributeModifierEvent event) {
        WeaponModifier mod = modifierOf(event.getItemStack());
        if (mod == null) return;
        if (mod.damage != 0) {
            event.addModifier(Attributes.ATTACK_DAMAGE, percent("damage", mod.damage), EquipmentSlotGroup.MAINHAND);
        }
        if (mod.speed != 0) {
            event.addModifier(Attributes.ATTACK_SPEED, percent("speed", mod.speed), EquipmentSlotGroup.MAINHAND);
        }
    }

    private static AttributeModifier percent(String name, double amount) {
        return new AttributeModifier(Weapons.id("modifier_" + name), amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** Bows, crossbows and thrown weapons don't use attack damage, so scale the hit instead. */
    private void applyRangedStats(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof Projectile)) return;
        ItemStack weapon = event.getSource().getWeaponItem();
        if (weapon == null) return;
        WeaponModifier mod = modifierOf(weapon);
        if (mod != null) {
            event.setAmount((float) (event.getAmount() * (1 + mod.damage)));
        }
    }

    private void showModifier(ItemTooltipEvent event) {
        WeaponModifier mod = modifierOf(event.getItemStack());
        if (mod == null || event.getToolTip().isEmpty()) return;
        Component name = event.getToolTip().get(0);
        event.getToolTip().set(0, Component.literal(mod.label + " ").withStyle(mod.color).append(name));
        event.getToolTip().add(1, Component.literal(mod.summary()).withStyle(ChatFormatting.GRAY));
    }
}
