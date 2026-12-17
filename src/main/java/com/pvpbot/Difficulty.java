package com.pvpbot;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Quão "bom" o bot é em PvP. Tempos em ticks (1 tick = 50 ms).
 * Referência: a reação visual humana fica em torno de 200-300 ms (4-6 ticks) e a IA de jogos
 * costuma usar 0,2 a 0,4 s. Por isso nem o EXPERT reage abaixo de 4 ticks.
 */
public enum Difficulty {
    //      reação  golpe  stun giro percep erro jitter reach acerto crit strafe wtap carga come  vel  mlg
    EASY   ( 9, 15, 5, 10, 8, 12f, 6, 8f,   8, 2.6, 0.55, 0.05, 0.20, false, 0.60,  8, 1.00f, 0.35),
    NORMAL ( 7, 11, 4,  7, 6, 18f, 4, 5f,   5, 2.8, 0.70, 0.20, 0.45, false, 0.85,  9, 1.10f, 0.65),
    HARD   ( 5,  8, 3,  6, 4, 26f, 3, 3f,   3, 2.9, 0.82, 0.45, 0.65, true,  0.92, 11, 1.20f, 0.90),
    EXPERT ( 4,  6, 2,  4, 3, 35f, 2, 1.5f, 2, 3.0, 0.90, 0.70, 0.80, true,  0.95, 13, 1.25f, 0.98);

    /** Tempo para começar a reagir a um novo alvo (mín/máx). */
    public final int reactionMin, reactionMax;
    /** Atraso entre o alvo entrar no alcance e o primeiro golpe (mín/máx). */
    public final int swingDelayMin, swingDelayMax;
    /** Ticks sem conseguir bater depois de levar um golpe. */
    public final int hurtDelay;
    /** Máximo de graus que a cabeça gira por tick. */
    public final float turnSpeed;
    /** O bot mira onde o alvo estava há N ticks. */
    public final int perceptionTicks;
    /** Erro de mira em graus. */
    public final float aimError;
    /** Atraso extra aleatório (0..N) entre um golpe e outro. */
    public final int attackJitter;
    public final double reach, hitChance, critChance, strafeChance;
    public final boolean wTap;
    public final double minCharge, eatHealth;
    public final float speed;
    /** Chance de tentar o MLG em uma queda perigosa. */
    public final double mlgChance;

    Difficulty(int reactionMin, int reactionMax, int swingDelayMin, int swingDelayMax, int hurtDelay,
               float turnSpeed, int perceptionTicks, float aimError, int attackJitter, double reach,
               double hitChance, double critChance, double strafeChance, boolean wTap, double minCharge,
               double eatHealth, float speed, double mlgChance) {
        this.reactionMin = reactionMin;
        this.reactionMax = reactionMax;
        this.swingDelayMin = swingDelayMin;
        this.swingDelayMax = swingDelayMax;
        this.hurtDelay = hurtDelay;
        this.turnSpeed = turnSpeed;
        this.perceptionTicks = perceptionTicks;
        this.aimError = aimError;
        this.attackJitter = attackJitter;
        this.reach = reach;
        this.hitChance = hitChance;
        this.critChance = critChance;
        this.strafeChance = strafeChance;
        this.wTap = wTap;
        this.minCharge = minCharge;
        this.eatHealth = eatHealth;
        this.speed = speed;
        this.mlgChance = mlgChance;
    }

    /** HARD e EXPERT usam poções de força e velocidade. */
    public boolean usesPotions() {
        return this == HARD || this == EXPERT;
    }

    /** Aceita nomes em inglês e português. Retorna null se não reconhecer. */
    public static Difficulty parse(String input) {
        if (input == null) return null;
        String s = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return switch (s) {
            case "easy", "facil" -> EASY;
            case "normal", "medio" -> NORMAL;
            case "hard", "dificil" -> HARD;
            case "expert", "extremo", "insano", "pro" -> EXPERT;
            default -> null;
        };
    }
}
