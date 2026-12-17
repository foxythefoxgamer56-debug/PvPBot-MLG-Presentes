package com.pvpbot;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class PvPBotPlugin extends JavaPlugin {

    private BotManager botManager;
    private KitManager kitManager;

    @Override
    public void onEnable() {
        if (getServer().getPluginManager().getPlugin("Citizens") == null) {
            getLogger().severe("O plugin Citizens é obrigatório! Baixe em https://www.spigotmc.org/resources/citizens.13811/");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        saveDefaultConfig();
        writePossibilitiesFile();
        kitManager = new KitManager(this);
        botManager = new BotManager(this);

        getServer().getPluginManager().registerEvents(new BotListener(this), this);

        PvPBotCommand command = new PvPBotCommand(this);
        PluginCommand pc = getCommand("pvpbot");
        if (pc != null) {
            pc.setExecutor(command);
            pc.setTabCompleter(command);
        }

        botManager.start();
        getLogger().info("PvPBot ativado.");
    }


    /** Cria/atualiza um TXT com as fontes de nicks e skins usadas pelo plugin. */
    private void writePossibilitiesFile() {
        List<String> lines = new ArrayList<>();
        lines.add("PvPBot - NICKS E SKINS POSSIVEIS");
        lines.add("=================================");
        lines.add("");
        lines.add("NICKS AUTOMATICOS");
        lines.add("-----------------");
        lines.addAll(NameGenerator.getNamePossibilitiesDescription());
        lines.add("");
        lines.add("NICKS PERSONALIZADOS (config.yml -> names)");
        lines.add("-------------------------------------------");
        List<String> customNames = getConfig().getStringList("names");
        if (customNames.isEmpty()) lines.add("Nenhum configurado. O plugin usa os formatos automaticos acima.");
        else lines.addAll(customNames);
        lines.add("");
        lines.add("SKINS (config.yml -> skins)");
        lines.add("---------------------------");
        List<String> skins = getConfig().getStringList("skins");
        if (skins.isEmpty()) lines.add("Nenhuma skin configurada.");
        else lines.addAll(skins);
        lines.add("");
        lines.add("Observacao: skins sao nomes de contas Minecraft consultados pelo Citizens; "
                + "a disponibilidade depende de a conta/skin existir e o servidor ter internet.");

        try {
            Path file = getDataFolder().toPath().resolve("possibilidades.txt");
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().warning("Nao foi possivel criar possibilidades.txt: " + e.getMessage());
        }
    }

    @Override
    public void onDisable() {
        if (botManager != null) botManager.shutdown();
    }

    public BotManager getBotManager() {
        return botManager;
    }

    public KitManager getKitManager() {
        return kitManager;
    }
}
