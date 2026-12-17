package com.pvpbot;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class PvPBotCommand implements CommandExecutor, TabCompleter {

    private static final String PREFIX = "§8[§bPvPBot§8] §7";

    private final PvPBotPlugin plugin;

    public PvPBotCommand(PvPBotPlugin plugin) {
        this.plugin = plugin;
    }

    private BotManager manager() { return plugin.getBotManager(); }
    private KitManager kits() { return plugin.getKitManager(); }

    private void msg(CommandSender s, String text) {
        s.sendMessage(PREFIX + text);
    }

    // ================================================================== comandos

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            spawn(sender, new String[0]);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (sub) {
            case "spawn", "criar" -> spawn(sender, rest);
            case "remove", "remover" -> remove(sender, rest);
            case "list", "lista" -> list(sender);
            case "inv", "inventario", "inventário" -> inv(sender, rest);
            case "kit" -> kit(sender, rest);
            case "randomgear", "rg", "gear" -> randomGear(sender, rest);
            case "difficulty", "dificuldade" -> difficulty(sender, rest);
            case "mode", "modo" -> mode(sender, rest);
            case "reload" -> {
                plugin.reloadConfig();
                kits().reload();
                msg(sender, "§aConfig e kits recarregados.");
            }
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender s) {
        s.sendMessage("§b§lPvPBot §7- comandos:");
        s.sendMessage("§f/pvpbot §7- cria um bot (nick e skin aleatórios) na sua frente");
        s.sendMessage("§f/pvpbot spawn [qtd] [dificuldade] [kit] [passivo|agressivo] [nome:Nick]");
        s.sendMessage("§f/pvpbot remove [bot|all] §7- remove (sem argumento: o mais próximo)");
        s.sendMessage("§f/pvpbot list §7- lista os bots");
        s.sendMessage("§f/pvpbot inv [bot] §7- abre o inventário §8(ou Shift + botão direito no bot)");
        s.sendMessage("§f/pvpbot kit create <nome> §7- salva o SEU inventário como kit");
        s.sendMessage("§f/pvpbot kit give <kit> [bot|all] §7- dá um kit ao bot");
        s.sendMessage("§f/pvpbot kit list | delete <nome>");
        s.sendMessage("§f/pvpbot randomgear [aleatorio|netherite|diamante|ferro|malha|ouro|couro] [bot|all]");
        s.sendMessage("§8No spawn: random ou random:netherite");
        s.sendMessage("§f/pvpbot difficulty <bot|all> <easy|normal|hard|expert>");
        s.sendMessage("§f/pvpbot mode <bot|all> <passivo|agressivo>");
        s.sendMessage("§f/pvpbot reload");
    }

    // ------------------------------------------------------------------ spawn

    private void spawn(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            msg(sender, "§cSó jogadores podem criar bots (eles nascem na sua frente).");
            return;
        }
        int amount = 1;
        Difficulty diff = Difficulty.parse(plugin.getConfig().getString("default-difficulty", "NORMAL"));
        if (diff == null) diff = Difficulty.NORMAL;
        BotMode mode = BotMode.parse(plugin.getConfig().getString("default-mode", "PASSIVE"));
        if (mode == null) mode = BotMode.PASSIVE;
        String kit = plugin.getConfig().getString("default-kit", "");
        if (kit != null && kit.isBlank()) kit = null;
        String nick = null;

        for (String a : args) {
            String low = a.toLowerCase(Locale.ROOT);
            if (a.matches("\\d{1,3}")) {
                amount = Math.max(1, Integer.parseInt(a));
            } else if (Difficulty.parse(a) != null) {
                diff = Difficulty.parse(a);
            } else if (BotMode.parse(a) != null) {
                mode = BotMode.parse(a);
            } else if (low.startsWith("nome:") || low.startsWith("nick:") || low.startsWith("name:")) {
                nick = a.substring(a.indexOf(':') + 1);
            } else if (low.equals("nokit") || low.equals("semkit")) {
                kit = null;
            } else if (RandomGear.parseKit(a) != null || kits().exists(a)) {
                kit = low;
            } else {
                msg(sender, "§cArgumento desconhecido: §f" + a);
                return;
            }
        }

        int max = plugin.getConfig().getInt("max-bots", 40);
        if (manager().count() + amount > max) {
            msg(sender, "§cLimite de bots atingido (§f" + max + "§c). Remova alguns com /pvpbot remove all.");
            return;
        }
        if (nick != null) {
            if (!NameGenerator.valid(nick)) {
                msg(sender, "§cNick inválido (use 3-16 letras, números ou _).");
                return;
            }
            if (manager().isNameTaken(nick)) {
                msg(sender, "§cJá existe um jogador/bot com esse nick.");
                return;
            }
            amount = 1;
        }

        Location base = p.getLocation();
        Vector forward = base.getDirection().setY(0);
        if (forward.lengthSquared() < 0.0001) forward = new Vector(0, 0, 1);
        forward.normalize();

        int created = 0;
        PvPBot last = null;
        for (int i = 0; i < amount; i++) {
            Location loc;
            if (amount == 1) {
                loc = base.clone().add(forward.clone().multiply(2.0));
            } else {
                double angle = (2 * Math.PI / amount) * i;
                double radius = 2.5 + amount / 4.0;
                loc = base.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            }
            // olha para o jogador
            Vector look = base.toVector().subtract(loc.toVector());
            loc.setDirection(look);
            PvPBot bot = manager().spawn(loc, i == 0 ? nick : null, diff, mode, kit);
            if (bot != null) {
                created++;
                last = bot;
            }
        }

        if (created == 0) {
            msg(sender, "§cNão consegui criar o bot (o Citizens recusou o spawn).");
        } else if (created == 1) {
            msg(sender, "§aBot §f" + last.getName() + " §acriado §8(" + diff + ", " + mode
                    + (kit != null ? ", kit " + kit : "") + ")§a. Shift + botão direito nele abre o inventário.");
        } else {
            msg(sender, "§a" + created + " bots criados §8(" + diff + ", " + mode + ").");
        }
    }

    // ------------------------------------------------------------------ remove / list

    private void remove(CommandSender sender, String[] args) {
        String arg = args.length > 0 ? args[0] : null;
        if (arg != null && arg.equalsIgnoreCase("all")) {
            int n = manager().removeAll();
            msg(sender, "§a" + n + " bot(s) removido(s).");
            return;
        }
        List<PvPBot> targets = resolve(sender, arg);
        if (targets.isEmpty()) {
            msg(sender, "§cNenhum bot encontrado" + (arg == null ? " perto de você (15 blocos)." : "."));
            return;
        }
        for (PvPBot b : targets) manager().remove(b, true);
        msg(sender, "§aRemovido: §f" + targets.get(0).getName());
    }

    private void list(CommandSender sender) {
        List<PvPBot> all = manager().all();
        if (all.isEmpty()) {
            msg(sender, "§7Nenhum bot ativo.");
            return;
        }
        msg(sender, "§aBots ativos (" + all.size() + "):");
        for (PvPBot b : all) {
            Player p = b.getPlayer();
            String where = p == null ? "§8(descarregado)"
                    : String.format("§8%s %d, %d, %d §c♥%.0f", p.getWorld().getName(),
                    p.getLocation().getBlockX(), p.getLocation().getBlockY(), p.getLocation().getBlockZ(),
                    p.getHealth());
            sender.sendMessage("§7 - §f" + b.getName() + " §8[" + b.getDifficulty() + "/" + b.getMode() + "] " + where);
        }
    }

    // ------------------------------------------------------------------ inventário

    private void inv(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            msg(sender, "§cSó jogadores.");
            return;
        }
        List<PvPBot> targets = resolve(sender, args.length > 0 ? args[0] : null);
        if (targets.isEmpty() || targets.get(0).getPlayer() == null) {
            msg(sender, "§cNenhum bot encontrado (chegue perto de um ou diga o nome).");
            return;
        }
        targets.get(0).openInventory(p);
    }

    // ------------------------------------------------------------------ kits

    private void kit(CommandSender sender, String[] args) {
        if (args.length == 0) {
            msg(sender, "§cUse: /pvpbot kit <create|give|list|delete>");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create", "criar", "save" -> {
                if (!(sender instanceof Player p)) { msg(sender, "§cSó jogadores."); return; }
                if (args.length < 2 || !args[1].matches("[A-Za-z0-9_-]{1,24}")) {
                    msg(sender, "§cUse: /pvpbot kit create <nome>");
                    return;
                }
                kits().saveFromPlayer(args[1], p);
                msg(sender, "§aKit §f" + args[1].toLowerCase(Locale.ROOT) + " §asalvo com o seu inventário atual.");
            }
            case "give", "dar" -> {
                if (args.length < 2) { msg(sender, "§cUse: /pvpbot kit give <kit> [bot|all]"); return; }
                KitManager.Kit kit = kits().get(args[1]);
                if (kit == null) { msg(sender, "§cKit não existe: §f" + args[1]); return; }
                List<PvPBot> targets = resolve(sender, args.length > 2 ? args[2] : null);
                if (targets.isEmpty()) { msg(sender, "§cNenhum bot encontrado."); return; }
                int n = 0;
                for (PvPBot b : targets) {
                    Player bp = b.getPlayer();
                    if (bp == null) continue;
                    b.abortActions();
                    kits().apply(kit, bp);
                    b.ensureSupplies();
                    b.refreshGuiNow();
                    n++;
                }
                msg(sender, "§aKit §f" + args[1].toLowerCase(Locale.ROOT) + " §aentregue a " + n + " bot(s).");
            }
            case "list", "lista" -> msg(sender, "§aKits: §f" + String.join("§7, §f", kits().names()));
            case "delete", "apagar" -> {
                if (args.length < 2) { msg(sender, "§cUse: /pvpbot kit delete <nome>"); return; }
                msg(sender, kits().delete(args[1]) ? "§aKit apagado." : "§cKit não existe.");
            }
            default -> msg(sender, "§cUse: /pvpbot kit <create|give|list|delete>");
        }
    }

    private void randomGear(CommandSender sender, String[] args) {
        RandomGear gear = args.length > 0 ? RandomGear.parse(args[0]) : RandomGear.ALEATORIO;
        String who = args.length > 1 ? args[1] : null;
        if (gear == null) { // "/pvpbot randomgear Nick" ou "... all"
            gear = RandomGear.ALEATORIO;
            who = args[0];
        }
        List<PvPBot> targets = resolve(sender, who);
        if (targets.isEmpty()) { msg(sender, "§cNenhum bot encontrado."); return; }
        int n = 0;
        for (PvPBot b : targets) {
            Player p = b.getPlayer();
            if (p == null) continue;
            b.abortActions();
            gear.apply(p, ThreadLocalRandom.current());
            b.ensureSupplies();
            b.refreshGuiNow();
            n++;
        }
        msg(sender, "§aEquipamento §f" + gear.label() + " §aentregue a " + n + " bot(s).");
    }

    // ------------------------------------------------------------------ dificuldade / modo

    private void difficulty(CommandSender sender, String[] args) {
        if (args.length < 2) { msg(sender, "§cUse: /pvpbot difficulty <bot|all> <easy|normal|hard|expert>"); return; }
        Difficulty d = Difficulty.parse(args[1]);
        if (d == null) { msg(sender, "§cDificuldade inválida."); return; }
        List<PvPBot> targets = resolve(sender, args[0]);
        if (targets.isEmpty()) { msg(sender, "§cNenhum bot encontrado."); return; }
        for (PvPBot b : targets) b.setDifficulty(d);
        msg(sender, "§aDificuldade §f" + d + " §aaplicada a " + targets.size() + " bot(s).");
    }

    private void mode(CommandSender sender, String[] args) {
        if (args.length < 2) { msg(sender, "§cUse: /pvpbot mode <bot|all> <passivo|agressivo>"); return; }
        BotMode m = BotMode.parse(args[1]);
        if (m == null) { msg(sender, "§cModo inválido (passivo ou agressivo)."); return; }
        List<PvPBot> targets = resolve(sender, args[0]);
        if (targets.isEmpty()) { msg(sender, "§cNenhum bot encontrado."); return; }
        for (PvPBot b : targets) b.setMode(m);
        msg(sender, "§aModo §f" + m + " §aaplicado a " + targets.size() + " bot(s).");
    }

    // ------------------------------------------------------------------ util

    /** "all" = todos; null/"nearest" = o mais próximo (15 blocos); senão, pelo nome. */
    private List<PvPBot> resolve(CommandSender sender, String arg) {
        List<PvPBot> out = new ArrayList<>();
        if (arg != null && arg.equalsIgnoreCase("all")) {
            out.addAll(manager().all());
        } else if (arg == null || arg.equalsIgnoreCase("nearest")) {
            if (sender instanceof Player p) {
                PvPBot b = manager().nearest(p.getLocation(), 15);
                if (b != null) out.add(b);
            }
        } else {
            PvPBot b = manager().byName(arg);
            if (b != null) out.add(b);
        }
        return out;
    }

    // ================================================================== tab-complete

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("spawn", "remove", "list", "inv", "kit", "randomgear", "difficulty", "mode", "reload"));
        } else {
            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "spawn", "criar" -> {
                    for (Difficulty d : Difficulty.values()) out.add(d.name().toLowerCase(Locale.ROOT));
                    out.addAll(List.of("passivo", "agressivo", "nome:", "1", "5", "10"));
                    out.addAll(kits().names());
                    out.add("random");
                    for (RandomGear g : RandomGear.values()) out.add("random:" + g.label());
                }
                case "randomgear", "rg", "gear" -> {
                    if (args.length == 2) for (RandomGear g : RandomGear.values()) out.add(g.label());
                    else if (args.length == 3) addBotNames(out, true);
                }
                case "remove", "remover", "inv" -> {
                    if (args.length == 2) addBotNames(out, !sub.equals("inv"));
                }
                case "difficulty", "dificuldade" -> {
                    if (args.length == 2) addBotNames(out, true);
                    else if (args.length == 3) for (Difficulty d : Difficulty.values()) out.add(d.name().toLowerCase(Locale.ROOT));
                }
                case "mode", "modo" -> {
                    if (args.length == 2) addBotNames(out, true);
                    else if (args.length == 3) out.addAll(List.of("passivo", "agressivo"));
                }
                case "kit" -> {
                    if (args.length == 2) out.addAll(List.of("create", "give", "list", "delete"));
                    else if (args.length == 3 && List.of("give", "delete").contains(args[1].toLowerCase(Locale.ROOT))) out.addAll(kits().names());
                    else if (args.length == 4 && args[1].equalsIgnoreCase("give")) addBotNames(out, true);
                }
                default -> { }
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }

    private void addBotNames(List<String> out, boolean withAll) {
        for (PvPBot b : manager().all()) out.add(b.getName());
        if (withAll) out.add("all");
    }
}
