package com.pvpbot;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/** Tabelas de dano/cooldown de armas e utilidades de armadura. */
public final class Weapons {

    private Weapons() {}

    /** Dano base (como se fosse um golpe com a barra de cooldown cheia). */
    public static double baseDamage(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return 1.0;
        String n = stack.getType().name();
        double d;
        if (n.endsWith("_SWORD")) {
            d = switch (tier(n)) {
                case 1, 2 -> 4.0;      // madeira / ouro
                case 3 -> 5.0;         // pedra
                case 4 -> 6.0;         // ferro
                case 5 -> 7.0;         // diamante
                default -> 8.0;        // netherite
            };
        } else if (n.endsWith("_AXE")) {
            d = switch (tier(n)) {
                case 1, 2 -> 7.0;
                case 3, 4, 5 -> 9.0;
                default -> 10.0;
            };
        } else if (n.endsWith("_PICKAXE")) {
            d = switch (tier(n)) {
                case 1, 2 -> 2.0;
                case 3 -> 3.0;
                case 4 -> 4.0;
                case 5 -> 5.0;
                default -> 6.0;
            };
        } else {
            return 1.0;
        }
        int sharp = sharpness(stack);
        if (sharp > 0) d += 0.5 * sharp + 0.5;
        return d;
    }

    /** Ticks para a barra de cooldown encher. */
    public static double cooldownTicks(Material m) {
        String n = m.name();
        if (n.endsWith("_SWORD")) return 12.5;
        if (n.endsWith("_AXE")) {
            int t = tier(n);
            if (t <= 3) return 25.0;
            if (t == 4) return 22.0;
            return 20.0;
        }
        if (n.endsWith("_PICKAXE")) return 16.7;
        return 5.0;
    }

    public static boolean isMeleeWeapon(ItemStack stack) {
        if (stack == null) return false;
        String n = stack.getType().name();
        return n.endsWith("_SWORD") || n.endsWith("_AXE");
    }

    /** 1=madeira 2=ouro 3=pedra 4=ferro 5=diamante 6=netherite. */
    private static int tier(String name) {
        if (name.startsWith("WOODEN")) return 1;
        if (name.startsWith("GOLDEN")) return 2;
        if (name.startsWith("STONE")) return 3;
        if (name.startsWith("IRON")) return 4;
        if (name.startsWith("DIAMOND")) return 5;
        if (name.startsWith("NETHERITE")) return 6;
        return 1;
    }

    private static int sharpness(ItemStack stack) {
        Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("sharpness"));
        return e == null ? 0 : stack.getEnchantmentLevel(e);
    }

    // ---------- armaduras ----------

    /** 0=capacete 1=peitoral 2=calça 3=bota, -1 se não for armadura. */
    public static int armorSlot(Material m) {
        String n = m.name();
        if (n.endsWith("_HELMET") || m == Material.CARVED_PUMPKIN) return 0;
        if (n.endsWith("_CHESTPLATE") || m == Material.ELYTRA) return 1;
        if (n.endsWith("_LEGGINGS")) return 2;
        if (n.endsWith("_BOOTS")) return 3;
        return -1;
    }

    public static int armorRank(Material m) {
        String n = m.name();
        if (n.startsWith("NETHERITE")) return 6;
        if (n.startsWith("DIAMOND")) return 5;
        if (n.startsWith("IRON")) return 4;
        if (n.startsWith("CHAINMAIL") || n.startsWith("TURTLE")) return 3;
        if (n.startsWith("GOLDEN")) return 2;
        if (n.startsWith("LEATHER")) return 1;
        return 0;
    }

    /** Aceita o item nesse slot de armadura da GUI? (0=capacete ... 3=bota) */
    public static boolean fitsArmorSlot(ItemStack item, int slot) {
        if (item == null || item.getType().isAir()) return true;
        String n = item.getType().name();
        if (slot == 0 && (n.endsWith("_HEAD") || n.endsWith("_SKULL"))) return true;
        return armorSlot(item.getType()) == slot;
    }
}
