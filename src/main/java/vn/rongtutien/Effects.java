package vn.rongtutien;

import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

// hinh khoi phat sang cua cac chieu: ong sang, vong tran phap, tia set
final class Effects {
    private final VertexConsumer vc;
    private final PoseStack.Pose pose;
    private final Vec3 cam;
    private Vec3 origin = Vec3.ZERO;
    private double scale = 1.0;                   // phong to ca chieu quanh origin

    Effects(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam) {
        this.vc = vc;
        this.pose = pose;
        this.cam = cam;
    }

    static int tint;                              // mau rieng cua skin, 0 = mau goc
    static int theme;                             // B doi mau: 0 goc, 1 va 2 hoan vi kenh mau

    private void point(Vec3 q, float u, float v, int argb) {
        Vec3 p = scale == 1.0 ? q : origin.add(q.subtract(origin).scale(scale));
        int low = Math.min(Math.min((argb >> 16) & 255, (argb >> 8) & 255), argb & 255);
        if (tint != 0 && low < 210) {                 // giu loi trang, doi mau hao quang
            int high = Math.max(Math.max((argb >> 16) & 255, (argb >> 8) & 255), argb & 255);
            argb = (argb & 0xFF000000) | ((((tint >> 16) & 255) * high / 255) << 16)
                    | ((((tint >> 8) & 255) * high / 255) << 8) | ((tint & 255) * high / 255);
        }
        if (theme == 1) argb = (argb & 0xFF000000) | ((argb & 0xFF) << 16) | ((argb >> 8) & 0xFFFF);
        else if (theme == 2) argb = (argb & 0xFF000000) | ((argb & 0xFFFF) << 8) | ((argb >> 16) & 0xFF);
        vc.addVertex(pose, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
          .setColor((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255)
          .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, int argb) {
        point(a, u0, 0.0f, argb);
        point(b, u1, 0.0f, argb);
        point(c, u1, 1.0f, argb);
        point(d, u0, 1.0f, argb);
    }

    private static int fade(int argb, double f) {
        int a = (int) (((argb >>> 24) & 255) * Math.max(0.0, Math.min(1.0, f)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    // ong tron; round = hinh cau / bau duc. spin lam van sang xoay
    void tube(Vec3 a, Vec3 b, double radius, double spin, int argb, boolean round) {
        Vec3 axis = b.subtract(a);
        double length = axis.length();
        if (length < 0.01 || radius < 0.01) return;
        Vec3 d = axis.scale(1.0 / length);
        Vec3 s = d.cross(Math.abs(d.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
        Vec3 u = s.cross(d);
        int parts = round ? 10 : Math.max(1, (int) Math.ceil(length / 4.0)), sides = radius > 1.0 ? 16 : 8;
        for (int j = 0; j < parts; j++) {
            double t0 = (double) j / parts, t1 = (double) (j + 1) / parts;
            double r0 = round ? radius * Math.sin(Math.PI * t0) : radius;
            double r1 = round ? radius * Math.sin(Math.PI * t1) : radius;
            Vec3 c0 = a.add(axis.scale(t0)), c1 = a.add(axis.scale(t1));
            for (int i = 0; i < sides; i++) {
                double a0 = i * 2.0 * Math.PI / sides + spin, a1 = (i + 1) * 2.0 * Math.PI / sides + spin;
                Vec3 d0 = s.scale(Math.cos(a0)).add(u.scale(Math.sin(a0)));
                Vec3 d1 = s.scale(Math.cos(a1)).add(u.scale(Math.sin(a1)));
                quad(c0.add(d0.scale(r0)), c0.add(d1.scale(r0)), c1.add(d1.scale(r1)), c1.add(d0.scale(r1)),
                        (float) i / sides, (float) (i + 1) / sides, argb);
            }
        }
    }

    // vong phang nam ngang, ve ca hai mat
    void ring(Vec3 c, double radius, double width, double spin, int argb) {
        if (radius < 0.1) return;
        for (int i = 0; i < 40; i++) {
            double a0 = i * Math.PI / 20.0 + spin, a1 = (i + 1) * Math.PI / 20.0 + spin;
            Vec3 i0 = c.add(Math.cos(a0) * radius, 0.0, Math.sin(a0) * radius);
            Vec3 i1 = c.add(Math.cos(a1) * radius, 0.0, Math.sin(a1) * radius);
            Vec3 o0 = c.add(Math.cos(a0) * (radius + width), 0.0, Math.sin(a0) * (radius + width));
            Vec3 o1 = c.add(Math.cos(a1) * (radius + width), 0.0, Math.sin(a1) * (radius + width));
            float u0 = (i % 8) / 8.0f, u1 = u0 + 0.125f;
            quad(i0, i1, o1, o0, u0, u1, argb);
            quad(o0, o1, i1, i0, u0, u1, argb);
        }
    }

    // tran phap: hai vong va ngoi sao sau canh
    private void rune(Vec3 c, double r, double spin, int argb) {
        ring(c, r, 0.5, spin, argb);
        ring(c, r * 0.72, 0.25, -spin, argb);
        for (int i = 0; i < 6; i++) {
            double a0 = spin + i * Math.PI / 3.0, a1 = a0 + 2.0 * Math.PI / 3.0;
            tube(c.add(Math.cos(a0) * r, 0.0, Math.sin(a0) * r), c.add(Math.cos(a1) * r, 0.0, Math.sin(a1) * r),
                    0.14, 0.0, argb, false);
        }
    }

    // Z: tia nguyen tu
    void beam(Vec3 mouth, Vec3 face, Vec3 end, float age, double t) {
        if (age < Skills.CHARGE) {
            double size = 2.4 * age / Skills.CHARGE;
            Vec3 half = face.scale(size);
            tube(mouth.subtract(half), mouth.add(half), size, t * 4.0, 0x662A7BFF, true);
            tube(mouth.subtract(half.scale(0.55)), mouth.add(half.scale(0.55)), size * 0.55, -t * 6.0, 0xFFE8FCFF, true);
            for (int k = 1; k <= 2; k++) ring(mouth, (1.0 - (age / 6.0 + k * 0.5) % 1.0) * 6.0, 0.2, t, 0xAA55D8FF);
            return;
        }
        double grow = Math.min(1.0, (age - Skills.CHARGE) / 4.0);
        double out = Math.max(0.0, Math.min(1.0, (66.0 - age) / 8.0));
        double pulse = (1.0 + 0.15 * Math.sin(t * 40.0)) * out;
        Vec3 tip = mouth.lerp(end, grow), d = tip.subtract(mouth).normalize();
        tube(mouth, tip, 1.5 * pulse, t * 9.0, 0xFFF2FFFF, false);
        tube(mouth, tip, 3.2 * pulse, -t * 6.0, 0xA040D0FF, false);
        tube(mouth, tip, 6.5 * pulse, t * 3.0, 0x501850E0, false);
        Vec3 s = d.cross(new Vec3(0.0, 1.0, 0.0)).normalize(), u = s.cross(d);
        double length = tip.distanceTo(mouth);
        for (int k = 0; k < 3; k++) {                        // vong ap suat bung ra o mieng
            double q = (t * 2.5 + k / 3.0) % 1.0;
            Vec3 c = mouth.add(d.scale(1.0 + q * 8.0));
            tube(c, c.add(d.scale(0.5)), (3.0 + q * 10.0) * out, -t, fade(0x8080E0FF, 1.0 - q), false);
        }
        for (int k = 0; k < 3; k++) {                        // song xung kich o diem trung
            double q = (t * 1.6 + k / 3.0) % 1.0;
            ring(tip, 4.0 + q * 28.0, 2.0, t, fade(0xD060D8FF, (1.0 - q) * out * grow));
        }
        for (int k = 0; k < 3; k++) {                        // ba soi set xoan quanh tia
            Vec3 last = null;
            for (double x = 0.0; x <= length; x += 2.0) {
                double a = x * 0.45 - t * 22.0 + k * 2.1;
                Vec3 p = mouth.add(d.scale(x)).add(s.scale(Math.cos(a) * 6.0 * pulse)).add(u.scale(Math.sin(a) * 6.0 * pulse));
                if (last != null) tube(last, p, 0.12 * out, 0.0, 0xFF9AF0FF, false);
                last = p;
            }
        }
        for (double x = (t * 30.0) % 9.0; x < length; x += 9.0) {   // vong xung chay doc tia
            Vec3 c = mouth.add(d.scale(x));
            tube(c, c.add(d.scale(0.6)), 7.5 * pulse, t, 0x6070E0FF, false);
        }
        if (age > Skills.CHARGE + 6) {                       // cau nang luong no ra toi ban kinh 40
            double q = age - Skills.CHARGE - 6, big = Math.min(40.0, q * 1.6), g = Math.max(0.0, 1.0 - q / 36.0);
            tube(end.add(0.0, -big, 0.0), end.add(0.0, big, 0.0), big, t, fade(0x9030B0FF, g), true);
            tube(end.add(0.0, -big * 0.6, 0.0), end.add(0.0, big * 0.6, 0.0), big * 0.6, -t * 2.0, fade(0xE0E8FCFF, g), true);
            tube(end, end.add(0.0, 70.0, 0.0), 10.0 * g, t * 6.0, fade(0xB060D0FF, g), false);
            ring(end.add(0.0, 1.0, 0.0), big * 1.2, 4.0, t, fade(0xF0C0F0FF, g));
        }
        Vec3 half = d.scale(12.0 * pulse);
        tube(tip.subtract(half), tip.add(half), 12.0 * pulse, t * 5.0, 0x7040C0FF, true);
        tube(tip.subtract(half.scale(0.5)), tip.add(half.scale(0.5)), 6.0 * pulse, -t * 7.0, 0xFFF0FFFF, true);
    }

    private void bolt(Vec3 ground, long seed, double f) {
        Random random = new Random(seed);
        Vec3 last = ground.add(random.nextDouble() * 6.0 - 3.0, 40.0, random.nextDouble() * 6.0 - 3.0);
        for (int i = 7; i >= 0; i--) {
            double spread = i == 0 ? 0.0 : 2.2;
            Vec3 p = ground.add((random.nextDouble() - 0.5) * 2.0 * spread, i * 5.0, (random.nextDouble() - 0.5) * 2.0 * spread);
            tube(last, p, 0.8 * f, 0.0, 0xFFFFFFFF, false);
            tube(last, p, 2.6 * f, 0.0, fade(0x90A050FF, f), false);
            last = p;
        }
    }

    // X: loi kiep
    void thunder(Vec3 c, Vec3[] strikes, float age, double t) {
        double in = Math.min(1.0, age / 10.0) * Math.min(1.0, (60.0 - age) / 8.0);
        rune(c.add(0.0, 0.3, 0.0), 36.0 * in, t * 0.8, fade(0xD0B070FF, in));
        rune(c.add(0.0, 30.0, 0.0), 44.0 * in, -t * 0.6, fade(0x909050FF, in));
        if (age >= 44.0) {                                   // thien loi chu giang giua tran
            double f = Math.max(0.0, 1.0 - (age - 44.0) / 16.0);
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 0.4 + t * 2.0;
                bolt(c.add(Math.cos(a) * 3.0, 0.0, Math.sin(a) * 3.0), i * 31L + (long) age, f * 2.0);
            }
            tube(c, c.add(0.0, 90.0, 0.0), 9.0 * f, t * 7.0, fade(0xC0E0C8FF, f), false);
            tube(c.add(0.0, -24.0 * (1.2 - f), 0.0), c.add(0.0, 24.0 * (1.2 - f), 0.0), 24.0 * (1.2 - f), t, fade(0x708050FF, f), true);
            for (int i = 0; i < 3; i++) ring(c.add(0.0, 0.6 + i * 2.0, 0.0), (age - 44.0) * (2.4 + i * 0.6), 2.0, 0.0, fade(0xFFD8B0FF, f));
        }
        for (int i = 0; i < strikes.length; i++) {
            double local = age - 12.0 - i * 3.0;
            if (local < 0.0 || local > 9.0) continue;
            double f = 1.0 - local / 9.0;
            bolt(strikes[i], i * 97L + (long) (age / 2.0f), f * 1.6);
            tube(strikes[i], strikes[i].add(0.0, 40.0, 0.0), 6.0 * f, t * 6.0, fade(0x507030E0, f), false);
            ring(strikes[i].add(0.0, 0.4, 0.0), 2.0 + local * 2.0, 1.6, 0.0, fade(0xFFD8B0FF, f));
        }
    }

    // C: chan long giang the
    void ultimate(Vec3 c, float age, double t) {
        origin = c;
        scale = 3.4;
        double in = Math.min(1.0, age / 20.0), out = Math.min(1.0, (100.0 - age) / 14.0);
        double f = in * out;
        rune(c.add(0.0, 0.4, 0.0), 24.0 * f, t * 0.5, fade(0xE0FFC840, f));
        ring(c.add(0.0, 0.5, 0.0), 27.0 * f, 1.0, -t, fade(0xA0FF8020, f));
        for (int i = 0; i < 3; i++) rune(c.add(0.0, 26.0 + i * 8.0, 0.0), (26.0 - i * 7.0) * f, t * (i % 2 == 0 ? 0.7 : -0.7), fade(0xC0FFD860, f));
        for (int i = 0; i < 8; i++) {                        // tam cot tru quanh tran
            double a = i * Math.PI / 4.0 + t * 0.3;
            Vec3 p = c.add(Math.cos(a) * 24.0, 0.0, Math.sin(a) * 24.0);
            tube(p, p.add(0.0, 30.0 * f, 0.0), 0.7, t * 4.0, fade(0xC0FFB830, f), false);
        }
        if (age < Skills.IMPACT) {                           // thien cau roi xuong
            double drop = Math.max(0.0, (age - 26.0) / (Skills.IMPACT - 26.0));
            Vec3 orb = c.add(0.0, 46.0 * (1.0 - drop * drop) + 2.0, 0.0);
            double r = 9.0 * Math.min(1.0, age / 26.0);
            tube(orb.add(0.0, -r, 0.0), orb.add(0.0, r, 0.0), r, t * 3.0, 0x80FF9020, true);
            tube(orb.add(0.0, -r * 0.6, 0.0), orb.add(0.0, r * 0.6, 0.0), r * 0.6, -t * 5.0, 0xFFFFF0B0, true);
            return;
        }
        double k = age - Skills.IMPACT, g = Math.max(0.0, 1.0 - k / 56.0);
        tube(c, c.add(0.0, 90.0, 0.0), 4.0 * out * (1.0 + 0.1 * Math.sin(t * 30.0)), t * 5.0, 0xFFFFF4C0, false);
        tube(c, c.add(0.0, 90.0, 0.0), 8.0 * out, -t * 3.0, fade(0x80FFB020, out), false);
        for (int n = 0; n < 4; n++) {                        // bon long khi vang xoan quanh cot
            Vec3 last = null;
            for (int i = 0; i < 22; i++) {
                double y = i * 2.4, a = n * Math.PI / 2.0 + i * 0.42 - t * 7.0, r = 8.0 + i * 0.35;
                Vec3 q = c.add(Math.cos(a) * r, y + 1.0, Math.sin(a) * r);
                if (last != null && y < k * 3.0) tube(last, q, (0.25 + i * 0.05) * out, t * 3.0, fade(0xF0FFD040, out), false);
                last = q;
            }
        }
        for (int i = 0; i < 16; i++) {                       // thien kiem cam xuong quanh tran
            double a = i * 2.4, r = 10.0 + (i % 4) * 5.0;
            double fall = Math.max(0.0, 1.0 - (k - i) / 8.0);
            Vec3 q = c.add(Math.cos(a) * r, fall * 40.0, Math.sin(a) * r);
            tube(q, q.add(0.0, 7.0, 0.0), 0.7 * out, t, fade(0xFFFFF0A0, out), true);
            tube(q.add(-1.6, 5.4, 0.0), q.add(1.6, 5.4, 0.0), 0.25 * out, 0.0, fade(0xFFFFC840, out), true);
        }
        for (int i = 0; i < 12; i++) {                       // hao quang toa ra
            double a = i * Math.PI / 6.0 + t * 0.9;
            tube(c.add(0.0, 2.0, 0.0), c.add(Math.cos(a) * 34.0, 14.0, Math.sin(a) * 34.0), 0.45 * g, 0.0, fade(0xB0FFE070, g), false);
        }
        double dome = Math.min(30.0, 3.0 + k * 1.6);
        tube(c.add(0.0, -dome, 0.0), c.add(0.0, dome, 0.0), dome, t, fade(0x70FF7018, g), true);
        for (int i = 0; i < 4; i++) {
            double w = k - i * 8.0;
            if (w >= 0.0 && w < 26.0) ring(c.add(0.0, 0.8 + i, 0.0), 2.0 + w * 1.7, 2.5, 0.0, fade(0xFFFFD050, 1.0 - w / 26.0));
        }
    }
}
