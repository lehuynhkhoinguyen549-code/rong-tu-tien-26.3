package vn.rongtutien;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Z tia nguyen tu, X loi kiep, C chan long giang the. V bat/tat pha block cua Z
public final class Skills {
    static final int CHARGE = 18, IMPACT = 42;
    private static final String[] NAMES = {"Tia Nguyen Tu", "Loi Kiep", "Chan Long Giang The"};
    private static final String[] LABELS = {"Z", "X", "C"};
    private static final int[] KEYS = {InputConstants.KEY_Z, InputConstants.KEY_X, InputConstants.KEY_C};
    private static final int[] COOLDOWN = {160, 300, 800};
    private static final int[] LENGTH = {66, 60, 100};

    private final long[] ready = new long[3];
    private final boolean[] held = new boolean[4];
    int active = -1;
    private boolean colorHeld;
    private float shake, offX, offY;
    private int age;
    Vec3 aim = Vec3.ZERO;
    private Vec3 aimPrev = Vec3.ZERO;
    Vec3[] strikes = new Vec3[0];

    void stop() {
        active = -1;
    }

    void reset() {
        active = -1;
        for (int i = 0; i < 3; i++) ready[i] = 0;
    }

    float age(float part) {
        return Math.max(0.0f, age - 1 + part);
    }

    Vec3 aim(float part) {
        return aimPrev.lerp(aim, part);
    }

    private static boolean pressed(Minecraft mc, int key) {
        return mc.gui.screen() == null && InputConstants.isKeyDown(key);
    }

    void tick(Minecraft mc, long now, Vec3 head, Vec3[] body) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        boolean color = pressed(mc, InputConstants.KEY_B); // B
        if (color && !colorHeld) {
            Effects.theme = (Effects.theme + 1) % 3;
            mc.player.sendOverlayMessage(Component.literal("Doi mau chieu " + (Effects.theme + 1) + "/3"));
        }
        colorHeld = color;
        boolean toggle = pressed(mc, InputConstants.KEY_V); // V
        if (toggle && !held[3]) {
            ColorConfig.cycle(3);
            mc.player.sendOverlayMessage(Component.literal("Chieu pha block: " + (ColorConfig.breakBlocks() ? "BAT" : "TAT")));
        }
        held[3] = toggle;
        for (int i = 0; i < 3; i++) {
            boolean down = pressed(mc, KEYS[i]);
            if (down && !held[i] && Cultivation.level() < Cultivation.unlockLevel(i)) {
                mc.player.sendOverlayMessage(Component.literal(NAMES[i] + " can rong cap " + Cultivation.unlockLevel(i)));
            } else if (down && !held[i] && active < 0 && now >= ready[i]) {
                active = i;
                age = 0;
                skin = ColorConfig.selected();
                Effects.tint = Power.TINT[skin];
                ready[i] = now + (long) (COOLDOWN[i] * Power.COOLDOWN[skin]);
                aim = aimPrev = look(mc);
                if (i == 1) strikes = pick(mc, aim);
                mc.player.sendOverlayMessage(Component.literal("» " + NAMES[i] + " - " + Power.INFO[skin] + " «"));
            }
            held[i] = down;
        }

        shake(mc, now);
        if (active == 1) chase(mc);
        if (active < 0) {
            if (now % 10 == 0) hud(mc, now);
            if (now % 4 == 0) {
                Vec3 m = look(mc);
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI / 5.0 + now * 0.05;
                    mc.level.addParticle(ParticleTypes.END_ROD, m.x + Math.cos(a) * 2.5, m.y + 0.3, m.z + Math.sin(a) * 2.5, 0.0, 0.0, 0.0);
                }
            }
            return;
        }

        int skill = active, step = age++;
        if (age > LENGTH[skill]) {
            active = -1;
            return;
        }
        if (skill == 0) {
            aimPrev = aim;
            aim = aim.lerp(look(mc), 0.3);
            if (step < CHARGE) charge(mc, body, step);
        }
        Vec3 target = aim, from = head;
        Vec3[] points = strikes.clone();
        boolean destroy = ColorConfig.breakBlocks();
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer rider = server.getPlayerList().getPlayer(id);
            if (rider == null) return;
            ServerLevel level = rider.level();
            if (skill == 0) breath(level, rider, from, target, step, destroy);
            else if (skill == 1) thunder(level, rider, points, step, destroy);
            else ultimate(level, rider, target, step, destroy);
        });
    }

    // rung man hinh: cong do lech roi tru lai nen khong lam xoay huong nhin
    private void shake(Minecraft mc, long now) {
        if (active == 0 && age > CHARGE && age < 60) shake = Math.max(shake, age < CHARGE + 26 ? 4.0f : 1.5f);
        if (active == 1 && age > 12 && (age - 12) % 3 == 0) shake = Math.max(shake, 1.8f);
        if (active == 2 && age >= IMPACT && age < IMPACT + 34 && (age - IMPACT) % 8 == 0) shake = 5.0f;
        float power = shake * ColorConfig.shake();
        float x = now % 2 == 0 ? power : -power, y = now % 4 < 2 ? power * 0.6f : -power * 0.6f;
        mc.player.setXRot(mc.player.getXRot() + x - offX);
        mc.player.setYRot(mc.player.getYRot() + y - offY);
        offX = x;
        offY = y;
        shake *= 0.8f;
        if (shake < 0.05f) shake = 0.0f;
    }

    // ngay truoc khi set giang, chuyen diem set toi sinh vat gan nhat
    private void chase(Minecraft mc) {
        int n = (age - 12) / 3;
        if (age < 12 || (age - 12) % 3 != 0 || n >= strikes.length) return;
        AABB box = new AABB(aim.x - 45, aim.y - 30, aim.z - 45, aim.x + 45, aim.y + 30, aim.z + 45);
        List<LivingEntity> list = mc.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mc.player && e.isAlive() && !(e instanceof ArmorStand));
        if (!list.isEmpty()) strikes[n] = list.get(n % list.size()).position();
    }

    private static void roar(ServerLevel level, Vec3 p) {
        sound(level, p, SoundEvents.ENDER_DRAGON_GROWL, 0.5f);
        sound(level, p, SoundEvents.ENDER_DRAGON_GROWL, 0.8f);
        sound(level, p, SoundEvents.ENDER_DRAGON_GROWL, 0.35f);
    }

    private static void boom(ServerLevel level, Vec3 p, float pitch) {
        sound(level, p, SoundEvents.LIGHTNING_BOLT_THUNDER, pitch);
        sound(level, p, SoundEvents.LIGHTNING_BOLT_THUNDER, pitch * 0.6f);
        sound(level, p, SoundEvents.LIGHTNING_BOLT_THUNDER, pitch * 0.35f);
    }

    private void hud(Minecraft mc, long now) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            long wait = (ready[i] - now + 19) / 20;
            line.append(i == 0 ? "" : "   ").append(LABELS[i]).append(' ').append(NAMES[i])
                    .append(Cultivation.level() < Cultivation.unlockLevel(i) ? " (khoa)" : wait > 0 ? " (" + wait + "s)" : " ✔");
        }
        if (Cultivation.enabled()) line.append("  |  ").append(Cultivation.status());
        mc.player.sendOverlayMessage(Component.literal(line.toString()));
    }

    private static boolean solid(Minecraft mc, Vec3 p) {
        BlockPos b = BlockPos.containing(p.x, p.y, p.z);
        return !mc.level.getBlockState(b).getCollisionShape(mc.level, b).isEmpty();
    }

    private static Vec3 look(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(), dir = mc.player.getLookAngle();
        for (int d = 24; d < 110; d++) {
            Vec3 p = eye.add(dir.scale(d));
            if (solid(mc, p)) return p;
        }
        return eye.add(dir.scale(110));
    }

    // 16 diem set: uu tien sinh vat quanh diem ngam, con lai rai xoan oc
    private static Vec3[] pick(Minecraft mc, Vec3 c) {
        List<Vec3> out = new ArrayList<>();
        AABB box = new AABB(c.x - 40, c.y - 24, c.z - 40, c.x + 40, c.y + 24, c.z + 40);
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mc.player && e.isAlive() && !(e instanceof ArmorStand))) {
            if (out.size() < 10) out.add(e.position());
        }
        for (int n = 0; out.size() < 16; n++) {
            double a = n * 2.4, r = 5.0 + n * 2.2;
            out.add(c.add(Math.cos(a) * r, 0.0, Math.sin(a) * r));
        }
        return out.toArray(new Vec3[0]);
    }

    // ---------- phan chay tren may chu trong may ----------
    private static void fx(ServerLevel level, SimpleParticleType type, Vec3 p, int n, double spread, double speed) {
        level.sendParticles(type, true, false, p.x, p.y, p.z, n, spread, spread, spread, speed);
    }

    private static void sound(ServerLevel level, Vec3 p, SoundEvent s, float pitch) {
        level.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, 4.0f, pitch);
    }

    private static volatile int skin;            // skin dang mac, may chu trong may doc

    private static void damage(ServerLevel level, ServerPlayer rider, Vec3 c, double radius, float amount, double push) {
        int k = skin;
        double reach = radius * Power.RADIUS[k];
        AABB box = new AABB(c.x - reach, c.y - reach, c.z - reach, c.x + reach, c.y + reach, c.z + reach);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != rider && e.isAlive() && !(e instanceof ArmorStand) && e.position().distanceTo(c) <= reach)) {
            Power.hit(level, rider, e, c, amount, push, k);
        }
    }

    // tia tu luc: tia dien chay doc song lung ve mieng
    private static void charge(Minecraft mc, Vec3[] body, int step) {
        for (int k = 0; k < 4; k++) {
            Vec3 p = body[Math.min(body.length - 5, step * (body.length - 5) / CHARGE + k * 6)];
            mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y + 1.0, p.z, 0.0, 0.08, 0.0);
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y + 0.8, p.z, 0.0, 0.2, 0.0);
        }
    }

    private static void breath(ServerLevel level, ServerPlayer rider, Vec3 from, Vec3 to, int step, boolean destroy) {
        if (step == 0) roar(level, from);
        if (step < CHARGE || step > 60) return;
        if (step == CHARGE) boom(level, from, 1.4f);
        Vec3 line = to.subtract(from);
        double length = line.length();
        Vec3 dir = line.normalize();
        fx(level, ParticleTypes.SOUL_FIRE_FLAME, to, 16, 1.2, 0.3);
        if (destroy && step == CHARGE + 6) {        // ho ban kinh 40, moi lan ban mot ho
            BlockPos hit = BlockPos.containing(to.x, to.y, to.z);
            if (skin == 7) Crater.bowl(level, hit, 100, 45, 45);       // Long Chu
            else Crater.start(level, hit);
            boom(level, to, 0.4f);
        }
        if (step % 6 == 0) {
            for (double d = 6.0; d < length; d += 5.0) damage(level, rider, from.add(dir.scale(d)), 10.0, 300.0f, 0.0);
            damage(level, rider, to, 40.0, 1000.0f, 2.0);
            for (int i = 0; i < 5; i++) {           // cau lua quanh diem trung, chi de nhin
                double a = i * 1.257 + step * 0.4, r = Math.min(36.0, (step - CHARGE) * 1.2);
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false,
                        to.x + Math.cos(a) * r, to.y, to.z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    private static void thunder(ServerLevel level, ServerPlayer rider, Vec3[] points, int step, boolean destroy) {
        if (step == 0) sound(level, points[points.length - 1], SoundEvents.ENDER_DRAGON_GROWL, 0.9f);
        int n = (step - 12) / 3;
        if (step < 12 || (step - 12) % 3 != 0 || n >= points.length) return;
        Vec3 p = points[n];
        boom(level, p, 1.0f + (n % 4) * 0.15f);
        fx(level, ParticleTypes.ELECTRIC_SPARK, p.add(0.0, 1.0, 0.0), 50, 1.0, 0.8);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, p.x, p.y + 0.5, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        damage(level, rider, p, skin == 7 ? 20.0 : 16.0, 300.0f, 1.0);       // Long Chu: 20 x 2.5 = 50 block
        if (destroy && skin == 7) Crater.bowl(level, BlockPos.containing(p.x, p.y, p.z), 50, 18, 24);
        else if (destroy) level.explode(rider, p.x, p.y, p.z, 6.0f, Level.ExplosionInteraction.MOB);
    }

    private static void ultimate(ServerLevel level, ServerPlayer rider, Vec3 c, int step, boolean destroy) {
        if (step == 0) roar(level, rider.position());
        if (step == 20) roar(level, c);
        if (step < IMPACT) {
            if (step % 2 == 0) fx(level, ParticleTypes.END_ROD, c.add(0.0, 4.0, 0.0), 20, 10.0, 0.05);
            return;
        }
        if (step < 70) fx(level, ParticleTypes.TOTEM_OF_UNDYING, c.add(0.0, 3.0, 0.0), 40, 2.0, 1.2);
        int k = step - IMPACT;
        if (k % 8 == 0 && k <= 32) {
            boom(level, c, k == 0 ? 0.5f : 0.9f);
            damage(level, rider, c, 90.0, k == 0 ? 2000.0f : 500.0f, 2.5);
            if (destroy && skin == 7) {
                if (k == 0) Crater.bowl(level, BlockPos.containing(c.x, c.y, c.z), 200, 40, 50);
            } else if (destroy) {                      // ho lon o tam, roi cac vong ho lan dan ra ngoai
                if (k == 0) level.explode(rider, c.x, c.y, c.z, 18.0f, Level.ExplosionInteraction.MOB);
                for (int i = 0; i < 6 && k > 0; i++) {
                    double a = i * Math.PI / 3.0 + k, r = 8.0 + k * 1.1;
                    level.explode(rider, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 8.0f, Level.ExplosionInteraction.MOB);
                }
            }
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3.0 + k, r = 8.0 + k * 2.2;
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false,
                        c.x + Math.cos(a) * r, c.y + 1.0, c.z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
            }
            fx(level, ParticleTypes.SONIC_BOOM, c.add(0.0, 3.0, 0.0), 5, 4.0, 0.0);
        }
    }
}
