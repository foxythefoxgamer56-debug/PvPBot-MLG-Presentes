package com.pvpbot;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.LookClose;
import net.citizensnpcs.trait.SkinTrait;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Cria, guarda e "tica" todos os bots. */
public final class BotManager {

    private static final String MARK = "pvpbot";

    private final PvPBotPlugin plugin;
    private final Map<Integer, PvPBot> bots = new LinkedHashMap<>();
    private final Random random = new Random();
    private BukkitTask task;
    private long tick;
    private boolean errorLogged;

    public BotManager(PvPBotPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // limpa bots que sobraram de um crash (marcados e salvos pelo Citizens)
        Bukkit.getScheduler().runTask(plugin, () -> {
            List<NPC> leftovers = new ArrayList<>();
            for (NPC n : CitizensAPI.getNPCRegistry()) {
                if (n.data().has(MARK) && !bots.containsKey(n.getId())) leftovers.add(n);
            }
            for (NPC n : leftovers) n.destroy();
        });
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        for (PvPBot b : new ArrayList<>(bots.values())) remove(b, false);
        bots.clear();
    }

    private void tickAll() {
        tick++;
        for (PvPBot b : new ArrayList<>(bots.values())) {
            try {
                b.tick(tick);
            } catch (Throwable t) {
                if (!errorLogged) {
                    errorLogged = true;
                    plugin.getLogger().warning("Erro no tick do bot " + b.getName() + ": " + t);
                    t.printStackTrace();
                }
            }
        }
    }

    public long currentTick() {
        return tick;
    }

    // ------------------------------------------------------------------ consulta

    public List<PvPBot> all() {
        return new ArrayList<>(bots.values());
    }

    public int count() {
        return bots.size();
    }

    public PvPBot get(NPC npc) {
        return npc == null ? null : bots.get(npc.getId());
    }

    public PvPBot getByEntity(Entity entity) {
        if (!(entity instanceof Player)) return null;
        NPC npc = CitizensAPI.getNPCRegistry().getNPC(entity);
        return get(npc);
    }

    public PvPBot byName(String name) {
        for (PvPBot b : bots.values()) {
            if (b.getName().equalsIgnoreCase(name)) return b;
        }
        return null;
    }

    public PvPBot nearest(Location from, double radius) {
        if (from == null) return null;
        PvPBot best = null;
        double bestD = radius * radius;
        for (PvPBot b : bots.values()) {
            Player p = b.getPlayer();
            if (p == null || !p.getWorld().equals(from.getWorld())) continue;
            double d = p.getLocation().distanceSquared(from);
            if (d <= bestD) { bestD = d; best = b; }
        }
        return best;
    }

    public boolean isNameTaken(String name) {
        return byName(name) != null || Bukkit.getPlayerExact(name) != null;
    }

    // ------------------------------------------------------------------ criar / remover

    /**
     * @param nick nick fixo ou null para sortear
     * @param kit  nome do kit ou null
     */
    public PvPBot spawn(Location loc, String nick, Difficulty difficulty, BotMode mode, String kit) {
        String name = nick != null ? nick
                : NameGenerator.generate(random, plugin.getConfig().getStringList("names"), this::isNameTaken);

        NPC npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.PLAYER, name);
        npc.setProtected(false); // precisa poder tomar dano
        npc.data().setPersistent(MARK, true);
        npc.data().setPersistent("removefromtablist", !plugin.getConfig().getBoolean("show-in-tablist", true));

        if (plugin.getConfig().getBoolean("random-skins", true)) {
            List<String> skins = plugin.getConfig().getStringList("skins");
            if (!skins.isEmpty()) {
                npc.getOrAddTrait(SkinTrait.class).setSkinName(skins.get(random.nextInt(skins.size())));
            }
        }

        // a cabeça e o nado são controlados pelo próprio bot
        npc.getOrAddTrait(LookClose.class).lookClose(false);
        npc.data().set(NPC.Metadata.SWIM, false);

        PvPBot bot = new PvPBot(plugin, npc, name, difficulty, mode, loc);
        bots.put(npc.getId(), bot);

        if (!npc.spawn(loc)) {
            bots.remove(npc.getId());
            npc.destroy();
            return null;
        }

        Player p = bot.getPlayer();
        if (p != null && kit != null) {
            RandomGear gear = RandomGear.parseKit(kit);
            KitManager.Kit k = plugin.getKitManager().get(kit);
            if (gear != null) gear.apply(p, random);
            else if (k != null) plugin.getKitManager().apply(k, p);
        }
        bot.ensureSupplies();

        if (plugin.getConfig().getBoolean("fake-join-leave-messages", true)) {
            Bukkit.broadcast(Component.translatable("multiplayer.player.joined", NamedTextColor.YELLOW,
                    Component.text(name)));
        }
        return bot;
    }

    public void remove(PvPBot bot, boolean announce) {
        bots.remove(bot.getNpc().getId());
        bot.cleanup();
        bot.getNpc().destroy();
        if (announce && plugin.getConfig().getBoolean("fake-join-leave-messages", true)) {
            Bukkit.broadcast(Component.translatable("multiplayer.player.left", NamedTextColor.YELLOW,
                    Component.text(bot.getName())));
        }
    }

    public int removeAll() {
        int n = bots.size();
        for (PvPBot b : new ArrayList<>(bots.values())) remove(b, true);
        return n;
    }
}
