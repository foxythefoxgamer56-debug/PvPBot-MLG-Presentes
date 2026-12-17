package com.pvpbot;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Único dono da cabeça do bot. Antes o LookClose, o navegador do Citizens e o código de combate
 * giravam a cabeça ao mesmo tempo, e ela "quebrava" para o lado.
 */
final class BotLook {

    private final NPC npc;
    private float yaw, pitch;
    private Location point;

    BotLook(NPC npc, Location start) {
        this.npc = npc;
        this.yaw = start.getYaw();
        this.point = start.clone().add(start.getDirection().multiply(4)).add(0, 1.62, 0);
        // o navegador passa a olhar para onde NÓS mandamos, não para o próximo ponto do caminho
        npc.getNavigator().getDefaultParameters().lookAtFunction(nav -> point.clone());
    }

    /** Vira suavemente na direção de um ponto. */
    void towards(Player self, Location target, float maxStep, float yawNoise) {
        Vector d = target.toVector().subtract(self.getEyeLocation().toVector());
        if (d.lengthSquared() < 0.01) return;
        Location dir = new Location(self.getWorld(), 0, 0, 0).setDirection(d);
        float p = dir.getPitch() > 180 ? dir.getPitch() - 360 : dir.getPitch();
        turn(dir.getYaw() + yawNoise, p, maxStep);
    }

    void turn(float wantYaw, float wantPitch, float maxStep) {
        yaw = wrap(yaw + ease(wrap(wantYaw - yaw), maxStep));
        pitch += ease(wantPitch - pitch, maxStep);
    }

    /** Mantém o rumo atual e volta a olhar para o horizonte. */
    void level() {
        turn(yaw, 0f, 2.8f);
    }

    /** Diferença (em graus, horizontal) entre para onde olha e onde o alvo está. */
    float yawError(Player self, Location target) {
        Vector d = target.toVector().subtract(self.getLocation().toVector()).setY(0);
        if (d.lengthSquared() < 0.01) return 0f;
        float want = (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
        return Math.abs(wrap(want - yaw));
    }

    float yaw() {
        return yaw;
    }

    void apply(Player self) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        Vector dir = new Vector(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        point = self.getEyeLocation().add(dir.multiply(4));
        npc.faceLocation(point);
    }

    private static float ease(float delta, float max) {
        float step = Math.min(max, 2f + Math.abs(delta) * 0.45f);
        return Math.max(-step, Math.min(step, delta));
    }

    private static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }
}
