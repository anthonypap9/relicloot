package com.cach3.relicloot;

import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;

/** Terraria-style prefixes. Add a line here to add a new one. */
public enum WeaponModifier {
    //        label        damage  speed  weight xp  color
    BROKEN   ("Broken",    -0.30,  0.00,  6,     0,  ChatFormatting.DARK_GRAY),
    DULL     ("Dull",      -0.15,  0.00,  10,    0,  ChatFormatting.GRAY),
    SLUGGISH ("Sluggish",   0.00, -0.15,  10,    0,  ChatFormatting.GRAY),
    KEEN     ("Keen",       0.08,  0.00,  18,    3,  ChatFormatting.GREEN),
    NIMBLE   ("Nimble",     0.00,  0.10,  18,    3,  ChatFormatting.GREEN),
    SAVAGE   ("Savage",     0.18,  0.00,  12,    7,  ChatFormatting.BLUE),
    AGILE    ("Agile",      0.05,  0.18,  10,    7,  ChatFormatting.BLUE),
    DEMONIC  ("Demonic",    0.25,  0.05,  5,    15,  ChatFormatting.LIGHT_PURPLE),
    LEGENDARY("Legendary",  0.30,  0.15,  2,    30,  ChatFormatting.GOLD);

    public final String label;
    public final double damage;
    public final double speed;
    public final int weight;
    public final int salvageXp;
    public final ChatFormatting color;

    WeaponModifier(String label, double damage, double speed, int weight, int salvageXp, ChatFormatting color) {
        this.label = label;
        this.damage = damage;
        this.speed = speed;
        this.weight = weight;
        this.salvageXp = salvageXp;
        this.color = color;
    }

    public static WeaponModifier roll(RandomSource random) {
        int total = 0;
        for (WeaponModifier m : values()) total += m.weight;
        int pick = random.nextInt(total);
        for (WeaponModifier m : values()) {
            pick -= m.weight;
            if (pick < 0) return m;
        }
        return KEEN;
    }

    public static WeaponModifier byId(String id) {
        if (id == null) return null;
        for (WeaponModifier m : values()) {
            if (m.name().equals(id)) return m;
        }
        return null;
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        if (damage != 0) text.append(signed(damage)).append(" damage");
        if (speed != 0) {
            if (!text.isEmpty()) text.append(", ");
            text.append(signed(speed)).append(" melee speed");
        }
        return text.toString();
    }

    private static String signed(double value) {
        long percent = Math.round(value * 100);
        return (percent > 0 ? "+" : "") + percent + "%";
    }
}
