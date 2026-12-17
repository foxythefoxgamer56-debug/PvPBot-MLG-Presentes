package com.pvpbot;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Random;

/** Water bucket MLG: coloca água embaixo antes de bater no chão e recolhe depois. */
final class Mlg {

    private final HandSwap hand = new HandSwap();
    private final Random random = new Random();

    private double peakY = Double.NaN, lastY;
    private boolean decided, willTry;
    private Block water;
    private BlockData previous;
    private long removeAt;

    /** @return true enquanto o MLG está no controle do bot (não lutar nem andar). */
    boolean tick(Player self, Difficulty diff, BotLook look, Runnable freeHands, long now) {
        Location me = self.getLocation();
        double y = me.getY();
        double vy = Double.isNaN(peakY) ? 0 : Math.min(self.getVelocity().getY(), y - lastY);
        lastY = y;
        boolean landed = self.isOnGround() || self.isInWater();

        if (water != null) {
            look.turn(look.yaw(), 90f, 6f);
            if (landed && removeAt == 0) removeAt = now + 6;
            if ((removeAt > 0 && now >= removeAt) || y < water.getY() - 2) {
                finish(self);
                peakY = y;
            }
            return true;
        }
        if (landed || Double.isNaN(peakY) || y > peakY) {
            peakY = y;
            if (landed) decided = false;
            return false;
        }
        // Começa a preparar mais cedo: a velocidade vertical pode variar muito entre versões.
        if (peakY - y < 2.2 || vy > -0.18) return false;

        if (!decided) {
            decided = true;
            willTry = random.nextDouble() < diff.mlgChance;
        }
        int bucket = self.getInventory().first(Material.WATER_BUCKET);
        if (!willTry || bucket < 0 || self.getWorld().getEnvironment() == World.Environment.NETHER) return false;

        look.turn(look.yaw(), 90f, 6f);
        // Procura o chão pela altura real da queda, não apenas pela velocidade do tick atual.
        double fallDistance = Math.max(6.0, peakY - y + Math.abs(vy) * 5.0 + 3.0);
        Block ground = groundBelow(self, fallDistance);
        if (ground == null || ground.getType() == Material.WATER || ground.getType() == Material.LAVA) return false;
        Block spot = ground.getRelative(0, 1, 0);
        if (!spot.getType().isAir() && !spot.isReplaceable()) return true;

        freeHands.run(); // larga maçã/poção antes de pegar o balde
        hand.take(self, self.getInventory().first(Material.WATER_BUCKET));
        previous = spot.getBlockData();
        water = spot;
        removeAt = 0;
        spot.setType(Material.WATER);
        self.getInventory().setItemInMainHand(new ItemStack(Material.BUCKET));
        self.swingMainHand();
        self.getWorld().playSound(spot.getLocation(), "item.bucket.empty", SoundCategory.PLAYERS, 1f, 1f);
        return true;
    }

    boolean active() {
        return water != null;
    }

    /** Recolhe a água (também usado se o bot for removido no meio do MLG). */
    void finish(Player self) {
        if (water != null) {
            if (water.getType() == Material.WATER) water.setBlockData(previous);
            if (self != null) {
                if (self.getInventory().getItemInMainHand().getType() == Material.BUCKET) {
                    self.getInventory().setItemInMainHand(new ItemStack(Material.WATER_BUCKET));
                    self.getWorld().playSound(water.getLocation(), "item.bucket.fill", SoundCategory.PLAYERS, 1f, 1f);
                }
                hand.restore(self);
            }
            water = null;
        }
    }

    /** Bloco mais alto sob os pés (centro e cantos) dentro da distância dada. */
    private static Block groundBelow(Player self, double distance) {
        Block best = null;
        for (double[] o : new double[][]{{0, 0}, {.29, .29}, {.29, -.29}, {-.29, .29}, {-.29, -.29}}) {
            Location from = self.getLocation().add(o[0], 0.1, o[1]);
            RayTraceResult r = self.getWorld().rayTraceBlocks(from, new Vector(0, -1, 0), distance,
                    FluidCollisionMode.ALWAYS, true);
            if (r == null || r.getHitBlock() == null) continue;
            if (best == null || r.getHitBlock().getY() > best.getY()) best = r.getHitBlock();
        }
        return best;
    }
}
