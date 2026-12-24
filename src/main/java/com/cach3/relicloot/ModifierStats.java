package com.cach3.relicloot;

import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Fabric has no attribute event, so melee stats are written onto the weapon itself. */
public final class ModifierStats {
    private ModifierStats() {}

    public static void apply(ItemStack stack, WeaponModifier mod) {
        remove(stack);
        stack.set(RelicLoot.MODIFIER, mod.name());
        ItemAttributeModifiers attributes =
                stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (mod.damage != 0) {
            attributes = attributes.withModifierAdded(Attributes.ATTACK_DAMAGE,
                    percent("damage", mod.damage), EquipmentSlotGroup.MAINHAND);
        }
        if (mod.speed != 0) {
            attributes = attributes.withModifierAdded(Attributes.ATTACK_SPEED,
                    percent("speed", mod.speed), EquipmentSlotGroup.MAINHAND);
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, attributes);
    }

    /** Removes only this mod's bonuses, keeping anything other mods or commands added. */
    public static void remove(ItemStack stack) {
        stack.remove(RelicLoot.MODIFIER);
        ItemAttributeModifiers attributes = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (attributes == null) return;
        List<ItemAttributeModifiers.Entry> kept = attributes.modifiers().stream()
                .filter(entry -> !entry.modifier().id().getNamespace().equals(RelicLoot.ID))
                .toList();
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(kept));
    }

    private static AttributeModifier percent(String name, double amount) {
        return new AttributeModifier(Weapons.id("modifier_" + name), amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
