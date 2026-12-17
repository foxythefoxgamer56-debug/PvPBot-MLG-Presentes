package com.pvpbot;

import net.citizensnpcs.api.event.NPCDespawnEvent;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.List;

public final class BotListener implements Listener {

    /** Marca as poções que o bot joga em si mesmo. */
    static final String SELF_BUFF = "pvpbot_selfbuff";

    private final PvPBotPlugin plugin;

    public BotListener(PvPBotPlugin plugin) {
        this.plugin = plugin;
    }

    private BotManager manager() {
        return plugin.getBotManager();
    }

    // ------------------------------------------------------------------ revide quando apanha

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBotDamaged(EntityDamageByEntityEvent e) {
        PvPBot bot = manager().getByEntity(e.getEntity());
        if (bot == null) return;

        bot.onHurt(manager().currentTick());

        Player attacker = null;
        Entity damager = e.getDamager();
        if (damager instanceof Player p) {
            attacker = p;
        } else if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || manager().getByEntity(attacker) != null) return;

        bot.aggro(attacker, manager().currentTick());
    }

    // a poção do bot não deve fortalecer o adversário que está colado nele
    @EventHandler
    public void onSplash(PotionSplashEvent e) {
        if (!e.getPotion().getScoreboardTags().contains(SELF_BUFF)) return;
        for (LivingEntity other : e.getAffectedEntities()) {
            if (!other.equals(e.getPotion().getShooter())) e.setIntensity(other, 0);
        }
    }

    // ------------------------------------------------------------------ morte

    @EventHandler
    public void onBotDeath(EntityDeathEvent e) {
        LivingEntity entity = e.getEntity();
        PvPBot bot = manager().getByEntity(entity);
        if (bot == null) return;

        // drops: o conteúdo inteiro do inventário (inclui armadura e mão secundária)
        List<ItemStack> drops = e.getDrops();
        drops.clear();
        PlayerInventory inv = ((Player) entity).getInventory();
        if (plugin.getConfig().getBoolean("drop-items-on-death", true)) {
            for (ItemStack it : inv.getContents()) {
                if (it != null && !it.getType().isAir()) drops.add(it.clone());
            }
        }
        inv.clear();

        boolean showMessage = plugin.getConfig().getBoolean("death-messages", true);
        if (e instanceof PlayerDeathEvent pde) {
            if (!showMessage) pde.deathMessage(null);
        } else if (showMessage) {
            Player killer = entity.getKiller();
            Component msg = killer != null
                    ? Component.translatable("death.attack.player", Component.text(bot.getName()), Component.text(killer.getName()))
                    : Component.translatable("death.attack.generic", Component.text(bot.getName()));
            Bukkit.broadcast(msg);
        }

        // remove o NPC um tick depois (sem mensagem de "saiu do jogo": ele morreu)
        Bukkit.getScheduler().runTask(plugin, () -> manager().remove(bot, false));
    }

    // ------------------------------------------------------------------ Shift + botão direito abre o inventário

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        PvPBot bot = manager().getByEntity(e.getRightClicked());
        if (bot == null) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("pvpbot.use")) return;
        if (p.isSneaking()) {
            e.setCancelled(true);
            bot.openInventory(p);
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) return;
        if (bot.acceptGift(hand)) {
            e.setCancelled(true);
            if (hand.getAmount() <= 1) p.getInventory().setItemInMainHand(null);
            else p.getInventory().setItemInMainHand(new ItemStack(hand.getType(), hand.getAmount() - 1));
            p.sendActionBar(Component.text("Item entregue ao bot!"));
        }
    }

    // ------------------------------------------------------------------ GUI do inventário

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof BotInventoryGui gui)) return;

        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
            return;
        }
        int raw = e.getRawSlot();
        if (raw >= 0 && raw < e.getView().getTopInventory().getSize() && !gui.isEditable(raw)) {
            e.setCancelled(true);
            return;
        }
        gui.touch();
        Bukkit.getScheduler().runTask(plugin, gui::apply);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof BotInventoryGui gui)) return;
        int size = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < size && !gui.isEditable(raw)) {
                e.setCancelled(true);
                return;
            }
        }
        gui.touch();
        Bukkit.getScheduler().runTask(plugin, gui::apply);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof BotInventoryGui gui)) return;
        gui.apply();
        gui.getBot().autoEquipArmor();
    }

    // ------------------------------------------------------------------ Citizens despawna/respawna NPCs com o chunk:
    // guardamos o inventário nesse meio-tempo

    @EventHandler
    public void onNpcDespawn(NPCDespawnEvent e) {
        PvPBot bot = manager().get(e.getNPC());
        if (bot != null) bot.snapshotInventory();
    }

    @EventHandler
    public void onNpcSpawn(NPCSpawnEvent e) {
        PvPBot bot = manager().get(e.getNPC());
        if (bot != null) Bukkit.getScheduler().runTask(plugin, bot::restoreInventory);
    }
}
