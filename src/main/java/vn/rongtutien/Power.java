package vn.rongtutien;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// suc manh rieng cua tung skin, thu tu trung voi danh sach mau
final class Power {
    static final float[] DAMAGE = {1.0f, 0.8f, 1.5f, 2.0f, 1.0f, 1.2f, 1.3f, 2.5f};
    static final double[] RADIUS = {1.0, 1.1, 0.9, 1.0, 1.3, 1.0, 1.2, 2.5};
    static final double[] COOLDOWN = {1.0, 0.8, 1.2, 1.3, 1.0, 0.9, 0.8, 0.2};
    static final int[] TINT = {0, 0x30FFB0, 0x8020B0, 0xFFC820, 0x60C8FF, 0xFF1828, 0xD040FF, 0x40F0FF};
    static final String[] INFO = {"Hoa long: dot chay", "Sinh luc: hoi mau, hat tung", "Hu vo: hut quai vao tam",
            "Ba vuong: sat thuong gap doi, danh bay", "Han bang: dong cung quai", "Hut mau: danh cang trung cang khoe",
            "Thien loi: nhac bong roi giat dien", "Long Chu: dinh doat sinh tu, diet sach"};

    static void hit(ServerLevel level, ServerPlayer rider, LivingEntity e, Vec3 center, float amount, double push, int skin) {
        boolean owner = skin == 7;
        if (owner && !(e instanceof ServerPlayer)) {       // Long Chu: ket lieu ngay, ke ca Rong Ender va Wither
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, false, e.position().x, e.position().y + 1.0,
                    e.position().z, 30, 0.6, 1.0, 0.6, 0.25);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, false, e.position().x, e.position().y + 1.0,
                    e.position().z, 30, 0.6, 1.2, 0.6, 0.8);
            rider.heal(2.0f);
            e.kill(level);
            return;
        }
        boolean wasAlive = e.isAlive();
        float damage = owner ? 100000.0f : amount * DAMAGE[skin];
        e.hurtServer(level, level.damageSources().indirectMagic(rider, rider), damage);
        Vec3 out = e.position().subtract(center).normalize();
        if (skin == 0 || owner) e.igniteForSeconds(owner ? 10.0f : 5.0f);
        if (skin == 1 || owner) {                       // Thanh Long
            rider.heal(2.0f);
            e.push(0.0, 0.9, 0.0);
        }
        if (skin == 2) e.push(-out.x * 1.6, 0.3, -out.z * 1.6);       // Hac Long hut vao
        if (skin == 3) e.push(out.x * 2.5, 1.2, out.z * 2.5);         // Kim Long danh bay
        if (skin == 4 || owner) {                       // Bang Long
            e.setTicksFrozen(600);
            e.setDeltaMovement(Vec3.ZERO);
            level.sendParticles(ParticleTypes.END_ROD, true, false, e.position().x, e.position().y + 1.0, e.position().z,
                    12, 0.5, 0.8, 0.5, 0.01);
        }
        if (skin == 5 || owner) {                       // Huyet Long
            rider.heal(Math.min(8.0f, damage * 0.05f));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, false, e.position().x, e.position().y + 1.0,
                    e.position().z, 10, 0.4, 0.6, 0.4, 0.1);
        }
        if (skin == 6 || owner) {                       // Tu Long
            e.push(0.0, 1.1, 0.0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, false, e.position().x, e.position().y + 1.0,
                    e.position().z, 25, 0.5, 1.0, 0.5, 0.6);
        }
        if (skin != 1 && skin != 2 && skin != 3 && skin != 4 && push > 0.0) e.push(out.x * push, 0.8, out.z * push);
        if (wasAlive && !e.isAlive()) Cultivation.gain(5);      // diet quai duoc linh khi
    }
}
