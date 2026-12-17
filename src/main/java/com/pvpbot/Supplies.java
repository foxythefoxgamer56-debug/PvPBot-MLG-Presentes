package com.pvpbot;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

/** Balde de água (MLG) e poções (HARD/EXPERT). */
final class Supplies {

    private Supplies() {}

    static void ensure(Player bot, Difficulty diff) {
        PlayerInventory inv = bot.getInventory();
        if (inv.first(Material.WATER_BUCKET) < 0) put(inv, new ItemStack(Material.WATER_BUCKET));
        if (!diff.usesPotions()) return;
        for (PotionType type : new PotionType[]{PotionType.STRONG_STRENGTH, PotionType.STRONG_SWIFTNESS}) {
            if (find(inv, type) >= 0) continue;
            put(inv, splash(type));
            put(inv, splash(type));
        }
    }

    static ItemStack splash(PotionType type) {
        ItemStack it = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) it.getItemMeta();
        meta.setBasePotionType(type);
        it.setItemMeta(meta);
        return it;
    }

    /** Slot de uma poção arremessável desse efeito (qualquer nível/duração), ou -1. */
    static int find(PlayerInventory inv, PotionType wanted) {
        String key = wanted == PotionType.STRONG_STRENGTH ? "STRENGTH" : "SWIFTNESS";
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType() != Material.SPLASH_POTION) continue;
            if (it.getItemMeta() instanceof PotionMeta m && m.getBasePotionType() != null
                    && m.getBasePotionType().name().endsWith(key)) return i;
        }
        return -1;
    }

    /** Guarda no inventário principal primeiro, para não bagunçar a hotbar. */
    private static void put(PlayerInventory inv, ItemStack item) {
        for (int i = 9; i < 36; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur == null || cur.getType().isAir()) {
                inv.setItem(i, item);
                return;
            }
        }
        inv.addItem(item);
    }
}
