package com.pvpbot;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Traz um item para a mão e depois devolve cada coisa ao seu lugar. */
final class HandSwap {

    private int from = -1, held = -1;

    void take(Player self, int slot) {
        restore(self);
        PlayerInventory inv = self.getInventory();
        held = inv.getHeldItemSlot();
        if (slot == held) return;
        from = slot;
        swap(inv, from, held);
    }

    void restore(Player self) {
        if (from >= 0) swap(self.getInventory(), from, held);
        from = -1;
    }

    private static void swap(PlayerInventory inv, int a, int b) {
        ItemStack x = inv.getItem(a);
        inv.setItem(a, inv.getItem(b));
        inv.setItem(b, x);
    }
}
