package com.cach3.relicloot;

import java.util.function.Function;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;

public class RelicLoot implements ModInitializer {
    public static final String ID = "relicloot";

    /** The id of the Terraria-style modifier stored on a weapon. */
    public static final DataComponentType<String> MODIFIER = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, Weapons.id("modifier"),
            DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build());

    public static final Block RELIC_CHEST = block("relic_chest", RelicChestBlock::new,
            BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).lightLevel(state -> 7));

    public static final Block SALVAGE_STATION = block("salvage_station", SalvageStationBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F).sound(SoundType.STONE));

    /** Marks a mercenary's starter weapon so it can't be taken and farmed. */
    public static final DataComponentType<Boolean> ISSUED = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, Weapons.id("issued"),
            DataComponentType.<Boolean>builder()
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL)
                    .build());

    public static final EntityType<Mercenary> MERCENARY = mercenaryType();
    public static final Item BLADE_CONTRACT = contract("blade_contract", false);
    public static final Item ARCHER_CONTRACT = contract("archer_contract", true);

    public static final Block TOWN_HALL = block("town_hall", TownHallBlock::new,
            BlockBehaviour.Properties.of().strength(4.0F).sound(SoundType.WOOD));
    public static final Item CLAIM_DEED = item("claim_deed", ClaimDeedItem::new);
    public static final Item SETTLER_CONTRACT = item("settler_contract", SettlerItem::new);

    public static final Item BUILDER_PLAN = item("builder_plan", BuilderPlanItem::new);

    public static final Item FIELD_MARKER = item("field_marker", FieldMarkerItem::new);

    private static Item item(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Weapons.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }

    private static EntityType<Mercenary> mercenaryType() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Weapons.id("mercenary"));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                EntityType.Builder.<Mercenary>of(Mercenary::new, MobCategory.MISC)
                        .sized(0.6F, 1.95F).clientTrackingRange(10).build(key));
    }

    private static Item contract(String name, boolean archer) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Weapons.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key,
                new ContractItem(new Item.Properties().setId(key), archer));
    }

    private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory,
                               BlockBehaviour.Properties properties) {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, Weapons.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, blockKey, factory.apply(properties.setId(blockKey)));
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Weapons.id(name));
        Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
        return block;
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(CaseOpenPayload.TYPE, CaseOpenPayload.CODEC);
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
            entries.accept(RELIC_CHEST);
            entries.accept(SALVAGE_STATION);
            entries.accept(BLADE_CONTRACT);
            entries.accept(ARCHER_CONTRACT);
            entries.accept(TOWN_HALL);
            entries.accept(CLAIM_DEED);
            entries.accept(SETTLER_CONTRACT);
            entries.accept(BUILDER_PLAN);
            entries.accept(FIELD_MARKER);
        });
        FabricDefaultAttributeRegistry.register(MERCENARY, Mercenary.createAttributes());
        Bosses.init();
        Towns.init();
        Construction.init();
        Workplaces.init();
        Structures.init();
        PayloadTypeRegistry.playS2C().register(BuildPayloads.Open.TYPE, BuildPayloads.Open.CODEC);
        PayloadTypeRegistry.playC2S().register(BuildPayloads.Order.TYPE, BuildPayloads.Order.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuildPayloads.Order.TYPE, (payload, context) ->
                Construction.order(context.player(), context.player().level(), payload));
        PayloadTypeRegistry.playS2C().register(CitizenPayloads.Open.TYPE, CitizenPayloads.Open.CODEC);
        PayloadTypeRegistry.playC2S().register(CitizenPayloads.Action.TYPE, CitizenPayloads.Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CitizenPayloads.Action.TYPE, (payload, context) -> {
            if (context.player().level().getEntity(payload.entityId()) instanceof Mercenary citizen) {
                citizen.handleAction(context.player(), payload.action());
            }
        });
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
                ResourceKey.create(Registries.PLACED_FEATURE, Weapons.id("relic_chest")));
    }
}
