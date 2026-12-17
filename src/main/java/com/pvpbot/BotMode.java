package com.pvpbot;

import java.util.Locale;

public enum BotMode {
    /** Anda por aí como um jogador parado e revida quando apanha. */
    PASSIVE,
    /** Procura e ataca jogadores próximos sozinho. */
    AGGRESSIVE;

    public static BotMode parse(String input) {
        if (input == null) return null;
        return switch (input.toLowerCase(Locale.ROOT)) {
            case "passive", "passivo", "neutro" -> PASSIVE;
            case "aggressive", "agressivo", "hostil", "hostile" -> AGGRESSIVE;
            default -> null;
        };
    }
}
