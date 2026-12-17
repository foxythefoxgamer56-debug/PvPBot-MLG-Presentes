package com.pvpbot;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Itens aleatórios; o preset só fixa o material da armadura. */
public enum RandomGear {
    ALEATORIO(null, "random"),
    NETHERITE("NETHERITE", "netherita"),
    DIAMANTE("DIAMOND", "diamond"),
    FERRO("IRON", "iron"),
    MALHA("CHAINMAIL", "chainmail"),
    OURO("GOLDEN", "gold"),
    COURO("LEATHER", "leather");

    private static final String[] ARMORS = {"LEATHER", "GOLDEN", "CHAINMAIL", "IRON", "DIAMOND", "NETHERITE"};
    private static final String[] WEAPONS = {"STONE", "IRON", "DIAMOND", "NETHERITE"};
    private static final Material[] EXTRAS = {Material.ENDER_PEARL, Material.ARROW, Material.COBBLESTONE,
            Material.OAK_PLANKS, Material.COBWEB, Material.EXPERIENCE_BOTTLE, Material.STICK};

    private final String armor;
    private final String[] aliases;

    RandomGear(String armor, String... aliases) {
        this.armor = armor;
        this.aliases = aliases;
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RandomGear parse(String input) {
        if (input == null) return null;
        String s = input.toLowerCase(Locale.ROOT).replace("ó", "o");
        for (RandomGear g : values()) {
            if (g.label().equals(s)) return g;
            for (String a : g.aliases) if (a.equals(s)) return g;
        }
        return null;
    }

    /** Aceita "random", "randomgear" ou "random:netherite" (usado no spawn e no default-kit). */
    public static RandomGear parseKit(String input) {
        if (input == null) return null;
        String s = input.toLowerCase(Locale.ROOT);
        if (s.equals("random") || s.equals("aleatorio") || s.equals("randomgear")) return ALEATORIO;
        int i = s.indexOf(':');
        if (i < 0) return null;
        String head = s.substring(0, i);
        return head.equals("random") || head.equals("aleatorio") || head.equals("randomgear")
                ? parse(s.substring(i + 1)) : null;
    }

    public void apply(Player bot, Random r) {
        PlayerInventory inv = bot.getInventory();
        inv.clear();

        String[] parts = {"BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET"};
        ItemStack[] wear = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            String mat = armor != null ? armor : ARMORS[r.nextInt(ARMORS.length)];
            wear[i] = new ItemStack(Material.valueOf(mat + "_" + parts[i]));
            enchant(wear[i], "protection", r.nextInt(5));
            enchant(wear[i], "unbreaking", r.nextInt(4));
        }
        inv.setArmorContents(wear);

        ItemStack weapon = new ItemStack(Material.valueOf(
                WEAPONS[r.nextInt(WEAPONS.length)] + (r.nextInt(4) == 0 ? "_AXE" : "_SWORD")));
        enchant(weapon, "sharpness", r.nextInt(6));
        inv.setItem(0, weapon);
        inv.setItem(1, new ItemStack(Material.GOLDEN_APPLE, 2 + r.nextInt(11)));
        inv.setItem(2, new ItemStack(r.nextBoolean() ? Material.COOKED_BEEF : Material.BREAD, 8 + r.nextInt(33)));
        if (r.nextInt(10) == 0) inv.setItem(3, new ItemStack(Material.ENCHANTED_GOLDEN_APPLE));

        List<Material> extras = new ArrayList<>(List.of(EXTRAS));
        Collections.shuffle(extras, r);
        int n = 2 + r.nextInt(3);
        for (int i = 0; i < n; i++) inv.setItem(4 + i, new ItemStack(extras.get(i), 1 + r.nextInt(16)));

        if (r.nextBoolean()) inv.setItemInOffHand(new ItemStack(Material.SHIELD));
        inv.setHeldItemSlot(0);
    }

    private static void enchant(ItemStack item, String key, int level) {
        Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
        if (e != null && level > 0) item.addUnsafeEnchantment(e, level);
    }
}
