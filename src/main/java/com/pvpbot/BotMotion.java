package com.pvpbot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Movimento "na mão" (perto do alvo e na água), sem o navegador mexer no corpo. */
final class BotMotion {

    static final double SPRINT = 0.27, WALK = 0.21, USING_ITEM = 0.08, SWIM = 0.12;

    private BotMotion() {}

    /** Está fundo o bastante para precisar nadar? (água só no pé = anda normalmente) */
    static boolean needsSwim(Player self) {
        if (!self.isInWater()) return false;
        return !self.isOnGround() || self.getLocation().add(0, 1, 0).getBlock().getType() == Material.WATER;
    }

    static void walk(Player self, Vector dir, double speed) {
        if (!self.isOnGround()) return; // no ar mantém o embalo (e o knockback)
        Vector d = dir.clone().setY(0);
        if (d.lengthSquared() < 0.0001) return;
        d.normalize();

        Location ahead = self.getLocation().add(d.clone().multiply(0.6));
        Block feet = ahead.getBlock();
        double vy = self.getVelocity().getY();
        if (feet.getType().isSolid()) {
            // degrau de 1 bloco: pula. Parede: não anda
            if (!feet.getRelative(0, 1, 0).isPassable() || !feet.getRelative(0, 2, 0).isPassable()) return;
            vy = 0.42;
        } else if (!safeBelow(feet)) {
            return; // não se joga de beirada enquanto faz strafe
        }
        double s = speed * speedMultiplier(self);
        self.setVelocity(new Vector(d.getX() * s, vy, d.getZ() * s));
    }

    static void swim(Player self, Location goal) {
        Location me = self.getLocation();
        Vector d = goal.toVector().subtract(me.toVector());
        double dy = d.getY();
        Vector h = d.setY(0);
        if (h.lengthSquared() > 0.6) h.normalize().multiply(SWIM * speedMultiplier(self));
        else h.zero();

        boolean headUnder = self.getEyeLocation().getBlock().getType() == Material.WATER;
        boolean lowAir = self.getRemainingAir() < 80;
        double vy;
        if (dy < -1.5 && !lowAir) vy = -0.10;          // mergulha atrás do alvo
        else if (headUnder) vy = 0.11;                 // sobe para respirar
        else vy = dy > 0.3 ? 0.06 : 0.015;             // boia na superfície

        // sair da água: tem margem logo à frente
        if (h.lengthSquared() > 0) {
            Block front = me.clone().add(h.clone().normalize().multiply(0.7)).getBlock();
            for (int k = 0; k <= 1; k++) {
                Block edge = front.getRelative(0, k, 0);
                if (edge.getType().isSolid() && edge.getRelative(0, 1, 0).isPassable()
                        && edge.getRelative(0, 2, 0).isPassable()) {
                    vy = 0.36;
                }
            }
        }
        self.setSwimming(headUnder && dy < -0.5);
        self.setVelocity(h.setY(vy));
    }

    private static boolean safeBelow(Block feet) {
        for (int i = 1; i <= 3; i++) {
            Block b = feet.getRelative(0, -i, 0);
            if (b.getType() == Material.LAVA) return false;
            if (b.getType().isSolid() || b.getType() == Material.WATER) return true;
        }
        return false;
    }

    private static double speedMultiplier(Player self) {
        PotionEffect e = self.getPotionEffect(PotionEffectType.SPEED);
        return e == null ? 1.0 : 1.0 + 0.2 * (e.getAmplifier() + 1);
    }
}
