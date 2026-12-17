package com.pvpbot;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Kits salvos em kits.yml. Um kit é uma foto do inventário de um jogador. */
public final class KitManager {

    public static final class Kit {
        public final ItemStack[] storage = new ItemStack[36];
        public final ItemStack[] armor = new ItemStack[4]; // bota, calça, peitoral, capacete (ordem do Bukkit)
        public ItemStack offhand;
    }

    private final PvPBotPlugin plugin;
    private final File file;
    private YamlConfiguration yaml;

    public KitManager(PvPBotPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            yaml = new YamlConfiguration();
            createDefaults();
        } else {
            yaml = YamlConfiguration.loadConfiguration(file);
        }
    }

    public Set<String> names() {
        ConfigurationSection sec = yaml.getConfigurationSection("kits");
        return sec == null ? new TreeSet<>() : new TreeSet<>(sec.getKeys(false));
    }

    public Kit get(String name) {
        if (name == null) return null;
        ConfigurationSection sec = yaml.getConfigurationSection("kits." + name.toLowerCase(Locale.ROOT));
        if (sec == null) return null;
        Kit kit = new Kit();
        read(sec.getList("storage"), kit.storage);
        read(sec.getList("armor"), kit.armor);
        kit.offhand = sec.getItemStack("offhand");
        return kit;
    }

    public boolean exists(String name) {
        return get(name) != null;
    }

    public void saveFromPlayer(String name, Player p) {
        PlayerInventory inv = p.getInventory();
        Kit kit = new Kit();
        copy(inv.getStorageContents(), kit.storage);
        copy(inv.getArmorContents(), kit.armor);
        kit.offhand = inv.getItemInOffHand().getType().isAir() ? null : inv.getItemInOffHand().clone();
        save(name, kit);
    }

    public boolean delete(String name) {
        String path = "kits." + name.toLowerCase(Locale.ROOT);
        if (!yaml.contains(path)) return false;
        yaml.set(path, null);
        write();
        return true;
    }

    /** Aplica o kit no inventário do bot (substitui tudo). */
    public void apply(Kit kit, Player botPlayer) {
        PlayerInventory inv = botPlayer.getInventory();
        inv.setStorageContents(cloneArray(kit.storage));
        inv.setArmorContents(cloneArray(kit.armor));
        inv.setItemInOffHand(kit.offhand == null ? null : kit.offhand.clone());
        inv.setHeldItemSlot(0);
    }

    // ------------------------------------------------------------------ interno

    private void save(String name, Kit kit) {
        String base = "kits." + name.toLowerCase(Locale.ROOT);
        yaml.set(base + ".storage", toList(kit.storage));
        yaml.set(base + ".armor", toList(kit.armor));
        yaml.set(base + ".offhand", kit.offhand);
        write();
    }

    private void write() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Não consegui salvar kits.yml: " + e.getMessage());
        }
    }

    private static List<ItemStack> toList(ItemStack[] arr) {
        List<ItemStack> out = new ArrayList<>(arr.length);
        for (ItemStack it : arr) out.add(it == null || it.getType().isAir() ? null : it.clone());
        return out;
    }

    private static void read(List<?> src, ItemStack[] dst) {
        if (src == null) return;
        for (int i = 0; i < dst.length && i < src.size(); i++) {
            Object o = src.get(i);
            dst[i] = o instanceof ItemStack s ? s : null;
        }
    }

    private static void copy(ItemStack[] src, ItemStack[] dst) {
        for (int i = 0; i < dst.length && i < src.length; i++) {
            dst[i] = src[i] == null || src[i].getType().isAir() ? null : src[i].clone();
        }
    }

    private static ItemStack[] cloneArray(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
        return out;
    }

    private void createDefaults() {
        save("iron", build(Material.IRON_SWORD, Material.IRON_HELMET, Material.IRON_CHESTPLATE,
                Material.IRON_LEGGINGS, Material.IRON_BOOTS));
        save("diamond", build(Material.DIAMOND_SWORD, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE,
                Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS));
        save("netherite", build(Material.NETHERITE_SWORD, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE,
                Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS));
    }

    private static Kit build(Material sword, Material helmet, Material chest, Material legs, Material boots) {
        Kit k = new Kit();
        k.storage[0] = new ItemStack(sword);
        k.storage[1] = new ItemStack(Material.GOLDEN_APPLE, 8);
        k.storage[2] = new ItemStack(Material.COOKED_BEEF, 32);
        k.armor[0] = new ItemStack(boots);
        k.armor[1] = new ItemStack(legs);
        k.armor[2] = new ItemStack(chest);
        k.armor[3] = new ItemStack(helmet);
        k.offhand = new ItemStack(Material.SHIELD);
        return k;
    }
}
