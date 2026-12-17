package com.pvpbot;

import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/** Gera nicks que parecem de jogadores de verdade. */
public final class NameGenerator {

    private static final String[] A = {
            "Shadow", "Pixel", "Dark", "Ender", "Frost", "Blaze", "Night", "Toxic", "Silent", "Crimson",
            "Storm", "Rapid", "Lucky", "Mystic", "Cyber", "Iron", "Golden", "Swift", "Wild", "Neon",
            "Void", "Hyper", "Alpha", "Omega", "Ghost", "Rogue", "Thunder", "Cosmic", "Savage", "Lunar",
            "Solar", "Turbo", "Royal", "Brutal", "Chill", "Sneaky", "Epic", "Nova", "Ultra", "Zen"
    };
    private static final String[] B = {
            "Wolf", "Ninja", "Knight", "Slayer", "Hunter", "Fox", "Dragon", "Creeper", "Miner", "Sniper",
            "Warrior", "Panda", "Tiger", "Viper", "Raven", "Phantom", "Lord", "King", "Gamer", "Master",
            "Boss", "Pro", "Zombie", "Builder", "Archer", "Samurai", "Falcon", "Wizard", "Bandit", "Shark",
            "Cobra", "Rider", "Striker", "Jester", "Pirate", "Titan", "Spirit", "Raider", "Golem", "Bear"
    };

    private NameGenerator() {}

    public static String generate(Random r, List<String> custom, Predicate<String> taken) {
        if (custom != null && !custom.isEmpty()) {
            for (int i = 0; i < 20; i++) {
                String c = custom.get(r.nextInt(custom.size()));
                if (valid(c) && !taken.test(c)) return c;
            }
        }
        for (int i = 0; i < 60; i++) {
            String a = A[r.nextInt(A.length)];
            String b = B[r.nextInt(B.length)];
            String name;
            switch (r.nextInt(6)) {
                case 0 -> name = a + b;
                case 1 -> name = a + b + (r.nextInt(99) + 1);
                case 2 -> name = a + "_" + b;
                case 3 -> name = a.toLowerCase() + b.toLowerCase() + (r.nextInt(999) + 1);
                case 4 -> name = "xX" + a + "Xx";
                default -> name = b + "_" + (2005 + r.nextInt(20));
            }
            if (name.length() > 16) name = name.substring(0, 16);
            if (valid(name) && !taken.test(name)) return name;
        }
        return "Player" + (1000 + r.nextInt(9000));
    }


    /** Componentes e formatos usados para gerar qualquer nick automático. */
    public static List<String> getNamePossibilitiesDescription() {
        return List.of(
                "Prefixos: " + String.join(", ", A),
                "Sufixos: " + String.join(", ", B),
                "Formatos: Prefixo+Sufixo; Prefixo+Sufixo+numero (1-99); "
                        + "Prefixo_Sufixo; prefixosufixo+numero (1-999); "
                        + "xXPrefixoXx; Sufixo_ano (2005-2024).",
                "Os nicks são limitados a 16 caracteres e precisam conter de 3 a 16 letras, números ou _."
        );
    }

    public static boolean valid(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,16}");
    }
}
