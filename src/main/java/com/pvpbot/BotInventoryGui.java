package com.pvpbot;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Inventário do bot em formato de baú (54 slots), sincronizado com o inventário real dele.
 *
 *  Linha 0:  [capacete][peitoral][calça][bota][ ][mão secundária][ ][ ][ ]
 *  Linhas 1-3: inventário principal (slots 9-35 do bot)
 *  Linha 4:  separador
 *  Linha 5:  hotbar (slots 0-8 do bot)
 */
public final class BotInventoryGui implements InventoryHolder {

    private static final int SIZE = 54;
    private static final int OFFHAND_SLOT = 5;

    private final PvPBot bot;
    private final Inventory inventory;
    private long lastInteract = 0;

    public BotInventoryGui(PvPBot bot) {
        this.bot = bot;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.text("Inventário de " + bot.getName()));
        refresh();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public PvPBot getBot() {
        return bot;
    }

    /** Slots em que o jogador pode mexer. */
    public boolean isEditable(int slot) {
        return (slot >= 0 && slot <= 3) || slot == OFFHAND_SLOT
                || (slot >= 9 && slot <= 35)
                || (slot >= 45 && slot <= 53);
    }

    public void touch() {
        lastInteract = System.currentTimeMillis();
    }

    /** Bot -> GUI. */
    public void refresh() {
        Player p = bot.getPlayer();
        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) {
            if (!isEditable(i)) inventory.setItem(i, filler);
        }
        if (p == null) return;
        PlayerInventory pi = p.getInventory();
        inventory.setItem(0, pi.getHelmet());
        inventory.setItem(1, pi.getChestplate());
        inventory.setItem(2, pi.getLeggings());
        inventory.setItem(3, pi.getBoots());
        inventory.setItem(OFFHAND_SLOT, pi.getItemInOffHand());
        for (int i = 9; i <= 35; i++) inventory.setItem(i, pi.getItem(i));
        for (int i = 0; i < 9; i++) inventory.setItem(45 + i, pi.getItem(i));
    }

    /** Só atualiza se alguém está olhando e ninguém mexeu há pouco tempo. */
    public void refreshIfIdle() {
        if (inventory.getViewers().isEmpty()) return;
        if (System.currentTimeMillis() - lastInteract < 700) return;
        refresh();
    }

    /** GUI -> bot. */
    public void apply() {
        Player p = bot.getPlayer();
        if (p == null) return;
        PlayerInventory pi = p.getInventory();

        for (int slot = 0; slot <= 3; slot++) {
            ItemStack it = inventory.getItem(slot);
            if (!Weapons.fitsArmorSlot(it, slot)) {
                // item que não é armadura desse slot: devolve para o inventário do bot
                inventory.setItem(slot, null);
                if (it != null) {
                    for (ItemStack left : pi.addItem(it).values()) {
                        p.getWorld().dropItemNaturally(p.getLocation(), left);
                    }
                }
            }
        }

        pi.setHelmet(inventory.getItem(0));
        pi.setChestplate(inventory.getItem(1));
        pi.setLeggings(inventory.getItem(2));
        pi.setBoots(inventory.getItem(3));
        pi.setItemInOffHand(inventory.getItem(OFFHAND_SLOT));
        for (int i = 9; i <= 35; i++) pi.setItem(i, inventory.getItem(i));
        for (int i = 0; i < 9; i++) pi.setItem(i, inventory.getItem(45 + i));
    }

    private static ItemStack filler() {
        ItemStack it = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(" "));
        it.setItemMeta(meta);
        return it;
    }
}
