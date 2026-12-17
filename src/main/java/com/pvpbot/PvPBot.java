package com.pvpbot;

import net.citizensnpcs.api.ai.EntityTarget;
import net.citizensnpcs.api.ai.Navigator;
import net.citizensnpcs.api.ai.NavigatorParameters;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SplashPotion;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Random;
import java.util.UUID;

/**
 * Um bot de PvP: um NPC do Citizens com entidade de jogador + a "cabeça" que o faz
 * andar, olhar, bater (com cooldown, crítico, strafe) e comer maçã dourada.
 */
public final class PvPBot {

    private final PvPBotPlugin plugin;
    private final NPC npc;
    private final String name;
    private final Random random = new Random();

    private Difficulty difficulty;
    private BotMode mode;
    private Location home;

    private final BotLook look;
    private final Mlg mlg = new Mlg();

    // alvo / combate
    private UUID targetId;
    private long lastAttackTick = -100;
    private long engageReadyTick;
    private long attackReadyTick = -1;   // quando pode bater depois que o alvo entra no alcance
    private long nextSwingTick;
    private long hurtUntil;              // atordoado por um golpe
    private long nextStrafeTick;
    private int strafeDir = 1;
    private long pauseMoveUntil;
    private boolean plannedCrit;
    private long jumpTick = -100;
    private long nextWeaponCheck;
    private double lastY;
    private float yawNoise;
    private long nextLookDriftTick;
    private float lookDrift;
    private final ArrayDeque<Location> seen = new ArrayDeque<>(); // atraso de percepção

    // comer
    private final HandSwap eatHand = new HandSwap();
    private long eatingUntil;
    private long nextEatTick;
    private int eatAmount;

    // poções
    private final HandSwap potionHand = new HandSwap();
    private PotionType throwing;
    private long throwAt;
    private long nextPotionTick;

    // passivo
    private long nextWanderTick;
    private Location lastPos;

    // inventário
    private ItemStack[] snapStorage;
    private ItemStack[] snapArmor;
    private ItemStack snapOffhand;
    private BotInventoryGui gui;

    public PvPBot(PvPBotPlugin plugin, NPC npc, String name, Difficulty difficulty, BotMode mode, Location home) {
        this.plugin = plugin;
        this.npc = npc;
        this.name = name;
        this.difficulty = difficulty;
        this.mode = mode;
        this.home = home.clone();
        this.plannedCrit = random.nextDouble() < difficulty.critChance;
        this.look = new BotLook(npc, home);
    }

    // ------------------------------------------------------------------ acesso

    public NPC getNpc() { return npc; }
    public String getName() { return name; }
    public Difficulty getDifficulty() { return difficulty; }
    public BotMode getMode() { return mode; }
    public void setDifficulty(Difficulty d) { this.difficulty = d; ensureSupplies(); }
    public void setMode(BotMode m) { this.mode = m; }

    public void ensureSupplies() {
        Player p = getPlayer();
        if (p != null && plugin.getConfig().getBoolean("auto-supplies", true)) {
            Supplies.ensure(p, difficulty);
            refreshGuiNow();
        }
    }

    /** Solta o que estiver fazendo e devolve os itens aos lugares (antes de trocar o inventário). */
    public void abortActions() {
        Player p = getPlayer();
        mlg.finish(p);
        abortHands();
    }

    /** Cancela comida/poção em andamento. */
    private void abortHands() {
        Player p = getPlayer();
        if (p == null) return;
        if (eatingUntil > 0) {
            p.clearActiveItem();
            eatingUntil = 0;
            eatHand.restore(p);
        }
        throwing = null;
        potionHand.restore(p);
    }

    public Player getPlayer() {
        Entity e = npc.isSpawned() ? npc.getEntity() : null;
        return e instanceof Player p ? p : null;
    }

    public BotInventoryGui getGui() {
        if (gui == null) gui = new BotInventoryGui(this);
        return gui;
    }

    public void openInventory(Player viewer) {
        viewer.openInventory(getGui().getInventory());
    }

    public void refreshGuiNow() {
        if (gui != null) gui.refresh();
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void cleanup() {
        abortActions();
        if (gui != null) {
            for (org.bukkit.entity.HumanEntity v : new java.util.ArrayList<>(gui.getInventory().getViewers())) {
                v.closeInventory();
            }
        }
    }

    public void snapshotInventory() {
        abortActions();
        Player p = getPlayer();
        if (p == null) return;
        PlayerInventory inv = p.getInventory();
        snapStorage = cloneAll(inv.getStorageContents());
        snapArmor = cloneAll(inv.getArmorContents());
        snapOffhand = inv.getItemInOffHand() == null ? null : inv.getItemInOffHand().clone();
    }

    public void restoreInventory() {
        Player p = getPlayer();
        if (p == null || snapStorage == null) return;
        PlayerInventory inv = p.getInventory();
        inv.setStorageContents(cloneAll(snapStorage));
        inv.setArmorContents(cloneAll(snapArmor));
        inv.setItemInOffHand(snapOffhand == null ? null : snapOffhand.clone());
        refreshGuiNow();
    }

    private static ItemStack[] cloneAll(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
        return out;
    }

    // ------------------------------------------------------------------ tick principal

    public void tick(long now) {
        Player self = getPlayer();
        if (self == null || self.isDead()) return;

        if (gui != null && now % 10 == 0) gui.refreshIfIdle();

        Player target = resolveTarget(self);
        if (target == null && mode == BotMode.AGGRESSIVE && now % 10 == 0) {
            Player near = nearestPlayer(self, plugin.getConfig().getDouble("aggressive-detect-range", 16.0));
            if (near != null) {
                setTarget(near, now);
                target = near;
            }
        }

        boolean falling = mlg.tick(self, difficulty, look, this::abortHands, now);
        if (falling) {
            stopNav();
        } else if (target == null) {
            passiveTick(self, now);
        } else {
            combatTick(self, target, now);
        }
        look.apply(self);
        lastY = self.getLocation().getY();
        lastPos = self.getLocation();
    }

    /** Levou um golpe: deixa o knockback agir e demora um pouco para revidar. */
    public void onHurt(long now) {
        hurtUntil = now + difficulty.hurtDelay;
        pauseMoveUntil = Math.max(pauseMoveUntil, now + 5);
        stopNav();
    }

    // ------------------------------------------------------------------ alvo

    /** Chamado quando um jogador bate no bot. */
    public void aggro(Player attacker, long now) {
        if (attacker.getGameMode() == GameMode.SPECTATOR) return;
        Player self = getPlayer();
        if (self == null) return;
        Player current = targetId == null ? null : Bukkit.getPlayer(targetId);
        if (current == null || current.equals(attacker)) {
            setTarget(attacker, now);
        } else if (attacker.getWorld().equals(self.getWorld())
                && attacker.getLocation().distanceSquared(self.getLocation())
                < current.getLocation().distanceSquared(self.getLocation())) {
            setTarget(attacker, now);
        }
    }

    private void setTarget(Player p, long now) {
        boolean fresh = targetId == null || !targetId.equals(p.getUniqueId());
        targetId = p.getUniqueId();
        if (fresh) {
            engageReadyTick = now + delay(difficulty.reactionMin, difficulty.reactionMax);
            attackReadyTick = -1;
            seen.clear();
            plannedCrit = random.nextDouble() < difficulty.critChance;
            nextWeaponCheck = 0;
            Player self = getPlayer();
            if (self != null && eatingUntil == 0 && throwing == null && !mlg.active()) equipBestWeapon(self);
        }
    }

    private Player resolveTarget(Player self) {
        if (targetId == null) return null;
        Player t = Bukkit.getPlayer(targetId);
        double max = plugin.getConfig().getDouble("max-chase-distance", 48.0);
        if (t == null || !t.isOnline() || t.isDead()
                || t.getGameMode() == GameMode.SPECTATOR
                || !t.getWorld().equals(self.getWorld())
                || t.getLocation().distanceSquared(self.getLocation()) > max * max) {
            clearTarget(self);
            return null;
        }
        return t;
    }

    private void clearTarget(Player self) {
        targetId = null;
        stopNav();
        self.setSprinting(false);
        abortHands();
        seen.clear();
    }

    private Player nearestPlayer(Player self, double range) {
        Player best = null;
        double bestD = range * range;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(self.getWorld())) continue;
            GameMode gm = p.getGameMode();
            if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) continue;
            if (p.isDead()) continue;
            double d = p.getLocation().distanceSquared(self.getLocation());
            if (d < bestD) { bestD = d; best = p; }
        }
        return best;
    }

    /** Sorteia um atraso em ticks, ajustado pelo "reflex-multiplier" da config. */
    private int delay(int min, int max) {
        double m = Math.max(0.25, plugin.getConfig().getDouble("reflex-multiplier", 1.0));
        return (int) Math.round((min + random.nextInt(max - min + 1)) * m);
    }

    // ------------------------------------------------------------------ comportamento passivo

    private void passiveTick(Player self, long now) {
        Navigator nav = npc.getNavigator();
        if (BotMotion.needsSwim(self)) {
            stopNav();
            Location goal = home.clone();
            goal.setY(self.getLocation().getY()); // nada na superfície de volta para casa
            BotMotion.swim(self, goal);
            look.towards(self, goal.clone().add(0, 1.6, 0), 8f, 0f);
            return;
        }
        self.setSwimming(false);
        lookAround(self);
        if (now >= nextWanderTick && !nav.isNavigating()) {
            Location dest = randomWanderPoint(self);
            if (dest != null) {
                params(nav, 0.9f);
                nav.setTarget(dest);
            }
            nextWanderTick = now + 80 + random.nextInt(200);
        }
    }

    /** Olha para onde anda; parado, só encara quem está na frente (nunca vira o pescoço de lado). */
    private void lookAround(Player self) {
        Player near = nearestPlayer(self, 8);
        if (near != null && self.hasLineOfSight(near)) {
            // Prioriza o jogador próximo mesmo enquanto o bot está andando.
            long now = plugin.getBotManager().currentTick();
            if (now >= nextLookDriftTick) {
                lookDrift = (random.nextFloat() * 2f - 1f) * 2.2f;
                nextLookDriftTick = now + 45 + random.nextInt(75);
            }
            look.towards(self, near.getEyeLocation(), 3.5f, lookDrift);
            return;
        }
        lookDrift *= 0.85f;
        if (lastPos != null && lastPos.getWorld().equals(self.getWorld())) {
            Vector moved = self.getLocation().toVector().subtract(lastPos.toVector()).setY(0);
            if (moved.lengthSquared() > 0.002) {
                look.towards(self, self.getEyeLocation().add(moved.normalize().multiply(4)), 3.5f, 0f);
                return;
            }
        }
        look.level();
    }

    private Location randomWanderPoint(Player self) {
        double radius = plugin.getConfig().getDouble("wander-radius", 6.0);
        if (radius <= 0) return null;
        World w = self.getWorld();
        if (!home.getWorld().equals(w)) home = self.getLocation().clone();
        int baseY = self.getLocation().getBlockY();
        for (int i = 0; i < 8; i++) {
            int x = home.getBlockX() + (int) Math.round((random.nextDouble() * 2 - 1) * radius);
            int z = home.getBlockZ() + (int) Math.round((random.nextDouble() * 2 - 1) * radius);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = baseY + 2; y >= baseY - 4; y--) {
                Block ground = w.getBlockAt(x, y, z);
                if (ground.getType().isSolid()
                        && w.getBlockAt(x, y + 1, z).getType() != Material.WATER
                        && w.getBlockAt(x, y + 1, z).isPassable()
                        && w.getBlockAt(x, y + 2, z).isPassable()) {
                    return new Location(w, x + 0.5, y + 1, z + 0.5);
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ combate

    private void combatTick(Player self, Player target, long now) {
        Location me = self.getLocation();

        // o bot enxerga o alvo com um pequeno atraso, como uma pessoa
        seen.addLast(target.getLocation());
        while (seen.size() > difficulty.perceptionTicks + 1) seen.removeFirst();
        Location tl = seen.getFirst();
        double dist = me.distance(tl);
        boolean sight = self.hasLineOfSight(target);

        // ainda não "percebeu": não vira nem anda
        if (now < engageReadyTick) return;

        if (now % 60 == 0) yawNoise = (random.nextFloat() * 2 - 1) * Math.min(1.8f, difficulty.aimError * 0.12f);
        boolean swim = BotMotion.needsSwim(self);
        if (!swim) self.setSwimming(false);

        if (sight) {
            look.towards(self, tl.clone().add(0, 1.4, 0), Math.min(4.5f, difficulty.turnSpeed), yawNoise);
        } else {
            lookAround(self);
        }

        boolean busy = throwTick(self, now);
        if (!busy) eatTick(self, now);
        boolean eating = eatingUntil > 0;

        if (now >= nextWeaponCheck && !eating && !busy) {
            equipBestWeapon(self);
            nextWeaponCheck = now + 40;
        }

        move(self, target, tl, dist, sight, swim, eating, now);
        if (!eating && !busy) attack(self, target, sight, now);
    }

    private void move(Player self, Player target, Location tl, double dist, boolean sight,
                      boolean swim, boolean eating, long now) {
        Navigator nav = npc.getNavigator();
        if (now < pauseMoveUntil) return;
        Location me = self.getLocation();
        Vector to = tl.toVector().subtract(me.toVector()).setY(0);

        if (swim) {
            stopNav();
            // comendo: se afasta um pouco em vez de ficar parado
            BotMotion.swim(self, eating ? me.clone().subtract(to).add(0, 0.2, 0) : tl);
            return;
        }
        boolean close = dist < 5.0 && sight && Math.abs(tl.getY() - me.getY()) < 1.6;
        if (!close && !eating) {
            EntityTarget et = nav.getEntityTarget();
            if (et == null || et.getTarget() != target) {
                params(nav, difficulty.speed);
                nav.setTarget(target, false);
            }
            self.setSprinting(true);
            return;
        }

        stopNav();
        if (to.lengthSquared() < 0.0001) return;
        to.normalize();
        if (now >= nextStrafeTick) {
            boolean strafe = random.nextDouble() < difficulty.strafeChance;
            strafeDir = !strafe ? 0 : (random.nextBoolean() ? 1 : -1);
            nextStrafeTick = now + 8 + random.nextInt(10);
        }
        Vector side = new Vector(-to.getZ(), 0, to.getX()).multiply(strafeDir);

        if (eating) {
            // anda devagar enquanto come, recuando de lado
            self.setSprinting(false);
            Vector away = dist < 10 ? to.clone().multiply(-1).add(side.multiply(0.5)) : to;
            BotMotion.walk(self, away, BotMotion.USING_ITEM);
            return;
        }
        double forward = dist > 2.6 ? 1.0 : (dist < 1.6 ? -0.7 : 0.0);
        Vector dir = to.clone().multiply(forward).add(side.multiply(0.8));
        self.setSprinting(forward > 0);
        if (dir.lengthSquared() > 0.01) {
            BotMotion.walk(self, dir, forward > 0 ? BotMotion.SPRINT : BotMotion.WALK);
        }
    }

    private void attack(Player self, Player target, boolean sight, long now) {
        double reach = reachDistance(self, target);
        if (!sight || reach > difficulty.reach + 0.5) {
            attackReadyTick = -1;
            return;
        }
        if (reach > difficulty.reach) return;
        if (attackReadyTick < 0) attackReadyTick = now + delay(difficulty.swingDelayMin, difficulty.swingDelayMax);

        ItemStack hand = self.getInventory().getItemInMainHand();
        double need = Weapons.cooldownTicks(hand.getType());
        double charge = Math.min(1.0, (now - lastAttackTick + 0.5) / need);
        Location me = self.getLocation();
        boolean onGround = self.isOnGround();
        boolean falling = !onGround && me.getY() < lastY - 0.01;

        if (now < attackReadyTick || now < hurtUntil || now < nextSwingTick) return;

        // planejou um crítico: pula quando está perto e a barra está enchendo
        if (plannedCrit && onGround && !self.isInWater() && charge >= 0.4 && now - jumpTick > 12) {
            Vector v = self.getVelocity();
            v.setY(0.42);
            self.setVelocity(v);
            jumpTick = now;
            return;
        }

        if (charge < difficulty.minCharge || look.yawError(self, target.getLocation()) > 30) return;
        if (plannedCrit && !falling && now - jumpTick <= 14) return;

        double base = Weapons.baseDamage(hand);
        PotionEffect strength = self.getPotionEffect(PotionEffectType.STRENGTH);
        if (strength != null) base += 3.0 * (strength.getAmplifier() + 1);
        double dmg = base * (0.2 + charge * charge * 0.8);
        if (plannedCrit && falling && charge > 0.9) dmg *= 1.5;

        lastAttackTick = now;
        nextSwingTick = now + delay(0, difficulty.attackJitter);
        self.swingMainHand();
        if (random.nextDouble() <= difficulty.hitChance) {
            target.damage(dmg, self);
        }
        plannedCrit = random.nextDouble() < difficulty.critChance;
        if (difficulty.wTap) pauseMoveUntil = now + 3;
    }

    // ------------------------------------------------------------------ poções

    /** @return true enquanto está preparando um arremesso. */
    private boolean throwTick(Player self, long now) {
        if (throwing != null) {
            look.turn(look.yaw(), 85f, 45f);
            if (now < throwAt) return true;
            ItemStack item = self.getInventory().getItemInMainHand();
            if (item.getType() == Material.SPLASH_POTION) {
                ItemStack potion = item.clone();
                potion.setAmount(1);
                Vector v = self.getVelocity().setY(-0.5);
                self.getWorld().spawn(self.getLocation().add(0, 1.2, 0), SplashPotion.class, sp -> {
                    sp.setItem(potion);
                    sp.setShooter(self);
                    sp.setVelocity(v);
                    sp.addScoreboardTag(BotListener.SELF_BUFF);
                });
                self.swingMainHand();
                self.getWorld().playSound(self.getLocation(), "entity.splash_potion.throw",
                        SoundCategory.PLAYERS, 0.8f, 0.9f);
                item.setAmount(item.getAmount() - 1);
                self.getInventory().setItemInMainHand(item.getAmount() > 0 ? item : null);
            }
            potionHand.restore(self);
            throwing = null;
            nextPotionTick = now + 15;
            refreshGuiNow();
            return false;
        }
        if (!difficulty.usesPotions() || eatingUntil > 0 || now < nextPotionTick) return false;
        for (PotionType type : new PotionType[]{PotionType.STRONG_STRENGTH, PotionType.STRONG_SWIFTNESS}) {
            PotionEffectType effect = type == PotionType.STRONG_STRENGTH
                    ? PotionEffectType.STRENGTH : PotionEffectType.SPEED;
            PotionEffect active = self.getPotionEffect(effect);
            if (active != null && active.getDuration() > 100) continue;
            int slot = Supplies.find(self.getInventory(), type);
            if (slot < 0) continue;
            potionHand.take(self, slot);
            throwing = type;
            throwAt = now + 5;
            return true;
        }
        return false;
    }

    /** Distância do olho do bot até a caixa de colisão do alvo (como o alcance de um jogador real). */
    private double reachDistance(Player self, Player target) {
        BoundingBox bb = target.getBoundingBox();
        Location eye = self.getEyeLocation();
        double dx = Math.max(Math.max(bb.getMinX() - eye.getX(), 0), eye.getX() - bb.getMaxX());
        double dy = Math.max(Math.max(bb.getMinY() - eye.getY(), 0), eye.getY() - bb.getMaxY());
        double dz = Math.max(Math.max(bb.getMinZ() - eye.getZ(), 0), eye.getZ() - bb.getMaxZ());
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Só cancela se estiver mesmo navegando, para não mexer no knockback à toa. */
    private void stopNav() {
        Navigator nav = npc.getNavigator();
        if (nav.isNavigating()) nav.cancelNavigation();
    }

    private void params(Navigator nav, float speed) {
        NavigatorParameters p = nav.getLocalParameters();
        p.speedModifier(speed);
        p.range(64f);
        p.distanceMargin(1.8);
        p.updatePathRate(10);
    }

    // ------------------------------------------------------------------ equipamento

    private void equipBestWeapon(Player self) {
        PlayerInventory inv = self.getInventory();
        int best = inv.getHeldItemSlot();
        double bestDmg = Weapons.baseDamage(inv.getItem(best));
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (!Weapons.isMeleeWeapon(it)) continue;
            double d = Weapons.baseDamage(it);
            if (d > bestDmg) { bestDmg = d; best = i; }
        }
        if (best != inv.getHeldItemSlot()) inv.setHeldItemSlot(best);
    }

    /** Recebe um item oferecido com botão direito. Só aceita equipamento melhor ou suprimentos úteis. */
    public boolean acceptGift(ItemStack offered) {
        Player self = getPlayer();
        if (self == null || offered == null || offered.getType().isAir()) return false;
        PlayerInventory inv = self.getInventory();
        Material type = offered.getType();
        ItemStack one = offered.clone();
        one.setAmount(1);

        int armorSlot = Weapons.armorSlot(type);
        if (armorSlot >= 0) {
            ItemStack current = switch (armorSlot) {
                case 0 -> inv.getHelmet();
                case 1 -> inv.getChestplate();
                case 2 -> inv.getLeggings();
                default -> inv.getBoots();
            };
            int currentRank = current == null || current.getType().isAir() ? 0 : Weapons.armorRank(current.getType());
            if (Weapons.armorRank(type) <= currentRank) return false;
            if (current != null && !current.getType().isAir() && inv.firstEmpty() < 0) return false;
            switch (armorSlot) {
                case 0 -> inv.setHelmet(one);
                case 1 -> inv.setChestplate(one);
                case 2 -> inv.setLeggings(one);
                default -> inv.setBoots(one);
            }
            if (current != null && !current.getType().isAir()) inv.addItem(current);
            refreshGuiNow();
            return true;
        }

        if (Weapons.isMeleeWeapon(one)) {
            double offeredDamage = Weapons.baseDamage(one);
            double bestDamage = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack it = inv.getItem(i);
                if (Weapons.isMeleeWeapon(it)) bestDamage = Math.max(bestDamage, Weapons.baseDamage(it));
            }
            if (offeredDamage <= bestDamage || inv.firstEmpty() < 0) return false;
            inv.addItem(one);
            equipBestWeapon(self);
            refreshGuiNow();
            return true;
        }

        if (type == Material.SHIELD && (inv.getItemInOffHand() == null || inv.getItemInOffHand().getType().isAir())) {
            inv.setItemInOffHand(one);
            refreshGuiNow();
            return true;
        }

        boolean useful = type == Material.WATER_BUCKET
                || type == Material.GOLDEN_APPLE || type == Material.ENCHANTED_GOLDEN_APPLE
                || type == Material.ENDER_PEARL || type == Material.COBWEB
                || type == Material.COOKED_BEEF || type == Material.COOKED_PORKCHOP
                || type == Material.BREAD || type == Material.ARROW
                || type == Material.OAK_PLANKS || type == Material.COBBLESTONE;
        if (!useful) return false;
        for (int i = 0; i < 36; i++) {
            ItemStack existing = inv.getItem(i);
            if (existing != null && existing.isSimilar(one) && existing.getAmount() < existing.getMaxStackSize()) {
                existing.setAmount(existing.getAmount() + 1);
                    refreshGuiNow();
                return true;
            }
        }
        int empty = inv.firstEmpty();
        if (empty < 0) return false;
        inv.setItem(empty, one);
        consumeOne(offered);
        refreshGuiNow();
        return true;
    }

    /** Veste a melhor armadura que estiver solta no inventário. */
    public void autoEquipArmor() {
        Player self = getPlayer();
        if (self == null) return;
        PlayerInventory inv = self.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            int slot = Weapons.armorSlot(it.getType());
            if (slot < 0) continue;
            ItemStack current = switch (slot) {
                case 0 -> inv.getHelmet();
                case 1 -> inv.getChestplate();
                case 2 -> inv.getLeggings();
                default -> inv.getBoots();
            };
            int curRank = (current == null || current.getType().isAir()) ? 0 : Weapons.armorRank(current.getType());
            if (Weapons.armorRank(it.getType()) <= curRank) continue;
            switch (slot) {
                case 0 -> inv.setHelmet(it);
                case 1 -> inv.setChestplate(it);
                case 2 -> inv.setLeggings(it);
                default -> inv.setBoots(it);
            }
            inv.setItem(i, current == null || current.getType().isAir() ? null : current);
        }
        refreshGuiNow();
    }

    // ------------------------------------------------------------------ comer maçã dourada

    private int findGoldenApple(PlayerInventory inv) {
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null) continue;
            if (it.getType() == Material.GOLDEN_APPLE || it.getType() == Material.ENCHANTED_GOLDEN_APPLE) return i;
        }
        return -1;
    }

    private void eatTick(Player self, long now) {
        if (eatingUntil > 0) {
            if (now >= eatingUntil) finishEating(self);
            return;
        }
        if (now < nextEatTick || self.getHealth() > difficulty.eatHealth) return;
        PlayerInventory inv = self.getInventory();
        int slot = findGoldenApple(inv);
        if (slot < 0) return;
        eatHand.take(self, slot);
        eatAmount = inv.getItemInMainHand().getAmount();
        self.startUsingItem(EquipmentSlot.HAND); // animação e som de comer
        eatingUntil = now + 30; // um pouco antes dos 32 do jogo, para o efeito não vir em dobro
        self.setSprinting(false);
    }

    private void finishEating(Player self) {
        self.clearActiveItem();
        PlayerInventory inv = self.getInventory();
        ItemStack apple = inv.getItemInMainHand();
        boolean ench = apple.getType() == Material.ENCHANTED_GOLDEN_APPLE;
        if ((ench || apple.getType() == Material.GOLDEN_APPLE) && apple.getAmount() >= eatAmount) {
            self.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ench ? 400 : 100, 1));
            self.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, ench ? 3 : 0));
            if (ench) {
                self.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 6000, 0));
                self.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 6000, 0));
            }
            self.setFoodLevel(Math.min(20, self.getFoodLevel() + 4));
            self.getWorld().playSound(self.getLocation(), "entity.player.burp", SoundCategory.PLAYERS, 0.8f, 1.0f);
            apple.setAmount(apple.getAmount() - 1);
            inv.setItemInMainHand(apple.getAmount() > 0 ? apple : null);
        }
        eatHand.restore(self);
        eatingUntil = 0;
        nextEatTick = plugin.getBotManager().currentTick() + 50;
        refreshGuiNow();
    }
}
