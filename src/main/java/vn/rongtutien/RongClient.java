package vn.rongtutien;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.UUID;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class RongClient implements ClientModInitializer {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("rongtutien", "textures/dragon.png");

    // Chinh o day neu muon
    private static double SIZE = 36.0;     // chieu dai rong (block)
    private static double RADIUS = 45.0;   // ban kinh vong bay tu do
    private static final double HEIGHT = 30.0;   // do cao so voi nguoi choi
    private static final double SPEED = 0.7;     // block moi tick
    private static double FAST = 0.95;      // giu W
    private static final double SLOW = 0.3;      // giu S
    private static final double SEAT_X = 0.17;   // vi tri yen doc than (-0.5 duoi, 0.5 dau)
    private static final double SEAT_Y = -0.006; // do cao yen
    private static final int MOUNT_TICKS = 30;   // thoi gian leo len lung

    // model: moi dinh khac nhau chi tinh mot lan moi khung hinh
    private float[] verts;                       // x y z nx ny nz u v
    private float[] posed;                       // px py pz nx ny nz
    private int[] corners;

    // vet bay cua dau rong
    private static final int N = 512;            // du dai cho ca than rong
    private final Vec3[] trail = new Vec3[N];
    private final double[] len = new double[N];
    private long count, oldest;
    private double back;                         // dang lui bao xa so voi diem xa nhat cua vet bay
    private static final int DASH = 20;           // so tick cua cu lao xoay
    private int dashAge = -1;
    private long dashReady;
    private double spin, spinPrev, drawSpin;
    private double phase, phasePrev;             // nhip uon, chay nhanh khi bay nhanh
    private double bank, bankPrev;               // nghieng minh khi re
    private double rush, rushPrev;               // 0 = lo lung, 1 = lao het toc do
    private double drawPhase, drawBank, drawRush, rear;
    private double headPrev, headNow;            // quang duong cua dau o 2 tick gan nhat
    private double yaw, pitch, speed = SPEED;
    private Vec3 center;
    private Level lastWorld;
    private long ticks;

    // cuoi rong
    private boolean riding, keyWasDown, safeFall, levelKey;
    private double height = HEIGHT;
    private int callAge, shownLevel;
    private boolean calling, passing, hinted;
    private int mountAge;
    private Vec3 mountFrom;

    private static final int SPINE = 192;
    private final double[][] spine = new double[SPINE + 1][12]; // vi tri, huong, ben, tren
    private final Vec3[] pts = new Vec3[SPINE + 9];

    private static RongClient instance;
    private final Skills skills = new Skills();
    private boolean wasBlocked;
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath("rongtutien", "textures/glow.png");
    private float[] jawWeight;                   // dinh nao thuoc ham duoi
    private double mouth;
    private boolean west;                        // dang nap model rong phuong Tay (skin Hac Long)
    private float[] extra;                       // moi dinh west: canh, ham, chan
    private float[] cache;                       // so lieu khong doi cua tung dinh

    public static Object riderState;              // hinh ve cua nguoi cuoi

    public static boolean isRiding() {
        return instance != null && instance.riding;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        // ma bi mat go tren chat: khong gui di, chi mo khoa skin tren may nay
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            String hash = sha256(message.trim());
            boolean owner = DIGEST.equals(hash);
            if (!owner && !TESTER.equals(hash)) return true;
            if (owner) ColorConfig.unlock();
            Cultivation.max();
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.sendSystemMessage(Component.literal(owner ? "Owner: mo khoa skin Long Chu va rong cap cuoi!" : "Tester: mo khoa rong cap cuoi!"));
            }
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    private static final String DIGEST = "a85887bdc2b548087517ae84bc5af43496d8b9f36c8254d5d41862b4eb958b55";

    private static final String TESTER = "cc13c1ead7d43fae13bd5a7b0e0b33af1114437e5de4211dc91ad84cffce4afe";

    private static String sha256(String text) {
        try {
            byte[] bytes = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : bytes) out.append(String.format("%02x", b & 255));
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static DataInputStream open(String name) {
        return new DataInputStream(new BufferedInputStream(
                RongClient.class.getResourceAsStream("/assets/rongtutien/" + name)));
    }

    private void load() {
        west = ColorConfig.selected() == 2;
        try (DataInputStream d = open(west ? "west.bin" : "dragon.bin")) {
            int n = d.readInt();
            corners = new int[n];
            float[] per = new float[n * 3];
            try (DataInputStream w = open(west ? "westw.bin" : "jaw.bin")) {
                for (int i = 0; i < n; i++)
                    for (int k = 0; k < (west ? 3 : 1); k++) per[i * 3 + k] = w.readFloat();
            }
            float[] all = new float[n * 8];
            float[] kinds = new float[n * 3];
            HashMap<String, Integer> seen = new HashMap<>();
            int used = 0;
            float[] v = new float[8];
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < 8; k++) v[k] = d.readFloat();
                String key = java.util.Arrays.toString(v) + per[i * 3] + per[i * 3 + 1] + per[i * 3 + 2];
                Integer at = seen.get(key);
                if (at == null) {
                    at = used++;
                    seen.put(key, at);
                    System.arraycopy(v, 0, all, at * 8, 8);
                    System.arraycopy(per, i * 3, kinds, at * 3, 3);
                }
                corners[i] = at;
            }
            verts = java.util.Arrays.copyOf(all, used * 8);
            posed = new float[used * 6];
            extra = java.util.Arrays.copyOf(kinds, used * 3);
            jawWeight = new float[used];
            cache = new float[used * C];
            if (!west) {
                for (int u = 0; u < used; u++) {
                    jawWeight[u] = extra[u * 3];
                    precompute(u);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Khong doc duoc model rong", e);
        }
    }

    private static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    private static double wrap(double a) {
        return a - Math.PI * 2.0 * Math.floor((a + Math.PI) / (Math.PI * 2.0));
    }

    private static double clamp(double v, double m) {
        return Math.max(-m, Math.min(m, v));
    }

    // ---------- vet bay ----------
    private Vec3 circle(double a) {
        return new Vec3(center.x + RADIUS * Math.cos(a), center.y + RADIUS * 0.13 * Math.sin(3.0 * a), center.z + RADIUS * Math.sin(a));
    }

    private void push(Vec3 p) {
        int i = (int) (count % N);
        len[i] = count == 0 ? 0.0 : len[(int) ((count - 1) % N)] + p.distanceTo(trail[(int) ((count - 1) % N)]);
        trail[i] = p;
        count++;
        oldest = Math.max(oldest, count - N);
    }

    private void reset(Vec3 c) {
        center = c;
        count = 0;
        oldest = 0;
        back = 0.0;
        for (int i = 150; i >= 0; i--) push(circle(-i * SPEED / RADIUS));
        yaw = Math.PI / 2.0;
        pitch = 0.0;
        headPrev = headNow = len[(int) ((count - 1) % N)];
    }

    // bay toi sau khi lui: bo doan vet phia truoc dau
    private void cut() {
        double h = len[(int) ((count - 1) % N)] - back;
        Vec3 p = at(h), dir = at(h + 0.8).subtract(at(h - 0.8)).normalize();
        while (count - oldest > 2 && len[(int) ((count - 1) % N)] >= h) count--;
        push(p);
        back = 0.0;
        yaw = Math.atan2(dir.z, dir.x);
        pitch = Math.asin(Math.max(-1.0, Math.min(1.0, dir.y)));
    }

    // cac diem cach nhau it nhat 0.3 block, de bo nho vet bay luon du cho ca than
    private void move(Vec3 p) {
        if (count > 1 && p.distanceTo(trail[(int) ((count - 2) % N)]) < 0.3) count--;
        push(p);
    }

    private Vec3 head() {
        return trail[(int) ((count - 1) % N)];
    }

    // diem tren vet bay o quang duong s (Catmull-Rom cho muot)
    private Vec3 at(double s) {
        long first = oldest, last = count - 1;
        if (s >= len[(int) (last % N)]) {
            Vec3 a = trail[(int) ((last - 1) % N)], b = head();
            return b.add(b.subtract(a).normalize().scale(s - len[(int) (last % N)]));
        }
        long lo = first, hi = last;
        while (hi - lo > 1) {
            long m = (lo + hi) / 2;
            if (len[(int) (m % N)] <= s) lo = m; else hi = m;
        }
        Vec3 p0 = trail[(int) (Math.max(first, lo - 1) % N)], p1 = trail[(int) (lo % N)];
        Vec3 p2 = trail[(int) (hi % N)], p3 = trail[(int) (Math.min(last, hi + 1) % N)];
        double l1 = len[(int) (lo % N)], l2 = len[(int) (hi % N)];
        double u = l2 > l1 ? Math.max(0.0, (s - l1) / (l2 - l1)) : 0.0, u2 = u * u, u3 = u2 * u;
        double a = -0.5 * u3 + u2 - 0.5 * u, b = 1.5 * u3 - 2.5 * u2 + 1.0;
        double c = -1.5 * u3 + 2.0 * u2 + 0.5 * u, d = 0.5 * u3 - 0.5 * u2;
        return new Vec3(a * p0.x + b * p1.x + c * p2.x + d * p3.x,
                        a * p0.y + b * p1.y + c * p2.y + d * p3.y,
                        a * p0.z + b * p1.z + c * p2.z + d * p3.z);
    }

    // khung xuong song cho vi tri dau h
    private void buildSpine(double h) {
        double step = SIZE / SPINE;
        for (int i = 0; i < pts.length; i++) pts[i] = at(h - SIZE + (i - 4) * step);
        for (int i = 0; i <= SPINE; i++) {
            Vec3 p = pts[i + 4], q = pts[i + 8], o = pts[i];
            double fx = q.x - o.x, fy = q.y - o.y, fz = q.z - o.z;
            double l = 1.0 / Math.sqrt(fx * fx + fy * fy + fz * fz);
            fx *= l; fy *= l; fz *= l;
            double sl = 1.0 / Math.sqrt(fx * fx + fz * fz);
            double sx = -fz * sl, sz = fx * sl;
            double[] r = spine[i];
            r[0] = p.x; r[1] = p.y; r[2] = p.z;
            r[3] = fx; r[4] = fy; r[5] = fz;
            r[6] = sx; r[7] = 0.0; r[8] = sz;
            r[9] = -sz * fy; r[10] = sz * fx - sx * fz; r[11] = sx * fy;
            double roll = drawBank * (0.35 + 0.65 * i / SPINE)
                    + 4.0 * Math.PI * smooth(0.0, 1.0, drawSpin * 1.3 - 0.3 * (1.0 - (double) i / SPINE));
            double c = Math.cos(roll), n = Math.sin(roll);
            for (int k = 0; k < 3; k++) {
                double side = r[6 + k], up = r[9 + k];
                r[6 + k] = side * c - up * n;
                r[9 + k] = up * c + side * n;
            }
        }
    }

    private static double waveY(double x, double ph) {
        return (0.055 - 0.047 * smooth(-0.5, 0.35, x)) * Math.sin(x * 11.0 + ph);
    }

    private static boolean solid(Level level, double x, double y, double z) {
        BlockPos b = BlockPos.containing(x, y, z);
        return !level.getBlockState(b).getCollisionShape(level, b).isEmpty();
    }

    // cho trong du cho than rong va nguoi cuoi
    private static boolean clear(Level level, Vec3 p) {
        return !solid(level, p.x, p.y, p.z) && !solid(level, p.x, p.y + 1.0, p.z) && !solid(level, p.x, p.y + 2.0, p.z)
                && !solid(level, p.x + 0.8, p.y, p.z) && !solid(level, p.x - 0.8, p.y, p.z)
                && !solid(level, p.x, p.y, p.z + 0.8) && !solid(level, p.x, p.y, p.z - 0.8);
    }

    // ---------- moi tick ----------
    private void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            riding = false;
            calling = false;
            hinted = false;
            Crater.clear();
            skills.reset();
            safeFall = false;
            lastWorld = null;
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        boolean pick = mc.gui.screen() == null && InputConstants.isKeyDown(InputConstants.KEY_J); // phim J
        if (mc.gui.screen() == null && InputConstants.isKeyDown(InputConstants.KEY_K)) {   // phim K: cai dat rong
            mc.gui.setScreen(new ColorScreen(null));
        }
        if (pick && !levelKey) player.sendOverlayMessage(Component.literal(Cultivation.next()));
        levelKey = pick;
        SIZE = ColorConfig.size() * Cultivation.scale();
        if (riding && mountAge >= MOUNT_TICKS && Math.abs(speed) > 0.2 && ticks % 100 == 0) Cultivation.gain(1);
        int now = Cultivation.level();
        if (shownLevel > 0 && now > shownLevel) {                 // dot pha
            player.sendSystemMessage(Component.literal("Rong dot pha: " + Cultivation.status()));
            for (int k = 0; k < 80; k++) {
                double a = k * 0.5;
                mc.level.addParticle(ParticleTypes.END_ROD, player.position().x + Math.cos(a) * 2.0,
                        player.position().y + k * 0.06, player.position().z + Math.sin(a) * 2.0, 0.0, 0.05, 0.0);
            }
        }
        shownLevel = now;
        FAST = ColorConfig.speed();

        // co tran (Nether, hang dong) thi bay thap va vong nho; troi thoang thi nhu cu
        if (ticks % 20 == 1 || lastWorld != mc.level) {
            int roof = 0;
            Vec3 at0 = player.position();
            for (int d = 3; d <= 40 && roof == 0; d++) if (solid(mc.level, at0.x, at0.y + d, at0.z)) roof = d;
            RADIUS = roof == 0 ? 45.0 : 14.0;
            height = roof == 0 ? HEIGHT : Math.max(3.0, Math.min(10.0, roof - 4.0));
        }
        Vec3 target = player.position().add(0.0, height, 0.0);
        if (lastWorld != mc.level || (!riding && head().distanceToSqr(target) > 250.0 * 250.0)) {
            riding = false;
            calling = false;
            lastWorld = mc.level;
            reset(target);
        }

        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null && Crater.busy()) server.execute(Crater::tick);   // van pha tiep khi da xuong rong
        if (!hinted && server != null) {
            hinted = true;
            player.sendSystemMessage(Component.literal("Bam G de goi rong xuong"));
        }
        boolean down = mc.gui.screen() == null && InputConstants.isKeyDown(InputConstants.KEY_G); // phim G
        if (down && !keyWasDown && riding) {
            riding = false;
            safeFall = true;
        } else if (down && !keyWasDown) {
            if (server == null) {
                player.sendOverlayMessage(Component.literal("Chi cuoi duoc trong the gioi cua ban (choi don hoac chu LAN)"));
            } else if (!player.isPassenger()) {
                calling = !calling;
                passing = false;
                player.sendOverlayMessage(Component.literal(calling ? "Rong dang xuong, dung yen cho nhe" : "Da huy goi rong"));
            }
        }
        keyWasDown = down;

        // yen den gan thi leo len; cho qua 10 giay (dia hinh chat hep) thi len thang
        callAge = calling ? callAge + 1 : 0;
        if (calling && (callAge > 200
                || at(len[(int) ((count - 1) % N)] - (0.5 - SEAT_X) * SIZE).distanceTo(player.position()) < 6.0)) {
            calling = false;
            riding = true;
            mountAge = 0;
            mountFrom = player.position();
            player.sendOverlayMessage(Component.literal("W bay, S lui, G xuong. Space lao xoay, Z X C chieu, B mau, V pha"));
        }
        if (riding && (!player.isAlive() || (mc.gui.screen() == null && mc.options.keyShift.isDown() && mountAge > 10))) {
            riding = false;
            safeFall = true;
        }

        // lai rong
        double wantYaw, wantPitch, wantSpeed = SPEED;
        boolean steer = riding && mountAge >= MOUNT_TICKS;
        if (steer) {
            wantYaw = Math.toRadians(player.getYRot()) + Math.PI / 2.0;
            wantPitch = clamp(-Math.toRadians(player.getXRot()), 0.75);
            wantSpeed = mc.options.keyDown.isDown() ? -0.35 : mc.options.keyUp.isDown() ? FAST : 0.0;
        } else if (riding) {
            // dang leo len: rong bay cham va thang
            wantYaw = yaw;
            wantPitch = 0.1;
            wantSpeed = 0.15;
        } else if (calling) {
            // sa xuong: bay toi cho nguoi choi roi luot ngang qua
            Vec3 goal = player.position().add(0.0, 1.5, 0.0).subtract(head());
            double far = goal.length();
            if (far < 7.0) passing = true;
            if (far > 30.0) passing = false;
            wantYaw = passing ? yaw : Math.atan2(goal.z, goal.x);
            wantPitch = passing ? 0.0 : clamp(Math.atan2(goal.y, Math.sqrt(goal.x * goal.x + goal.z * goal.z)), 0.7);
            wantSpeed = far < 25.0 || passing ? 0.3 : 0.9;
        } else {
            center = center.lerp(target, 0.0125);
            Vec3 h = head();
            Vec3 goal = circle(Math.atan2(h.z - center.z, h.x - center.x) + 0.35).subtract(h);
            wantYaw = Math.atan2(goal.z, goal.x);
            wantPitch = clamp(Math.atan2(goal.y, Math.sqrt(goal.x * goal.x + goal.z * goal.z)), 0.6);
        }
        // bay cham thi re cham lai de than khong bi gap
        double turn = steer ? Math.max(0.0, Math.min(1.0, speed / 0.5)) : 1.0;
        yaw = wrap(yaw + clamp(wrap(wantYaw - yaw) * 0.12, 0.055 * turn));
        pitch += clamp((wantPitch - pitch) * 0.10, 0.04 * turn);
        double ease = !steer || wantSpeed > speed ? 0.06 : mc.options.keyDown.isDown() ? 0.08 : 0.035;
        speed += (wantSpeed - speed) * ease;
        if (wantSpeed == 0.0 && Math.abs(speed) < 0.03) speed = 0.0;
        if (speed > 0.0 && back > 0.0) cut();
        // Space: vua xoay vua lao toi nhu dinh ba Thuy Kich
        if (!riding) dashAge = -1;
        if (steer && dashAge < 0 && ticks >= dashReady && mc.gui.screen() == null
                && InputConstants.isKeyDown(InputConstants.KEY_SPACE)) {
            dashAge = 0;
            dashReady = ticks + 60;
            if (server != null) {
                UUID id = player.getUUID();
                server.execute(() -> {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    if (sp != null) sp.level().playSound(null, sp.position().x, sp.position().y, sp.position().z,
                            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2.0f, 1.8f);
                });
            }
        }
        spinPrev = spin;
        spin = 0.0;
        if (dashAge >= 0) {
            dashAge++;
            spin = (double) dashAge / DASH;
            speed = 2.6 - 1.7 * smooth(0.65, 1.0, spin);
            if (dashAge >= DASH) dashAge = -1;
        } else if (spinPrev >= 1.0) {
            spinPrev = 0.0;
        }
        // ne vat the: nhin truoc duong bay, thay vuong thi ngoc dau len
        Vec3 dir = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
        boolean blocked = wasBlocked;
        if (ticks % 2 == 0) {                   // nhin truoc 2 tick mot lan cho nhe may
            blocked = false;
            for (int d = 2; d <= 10 && !blocked; d += 2) blocked = !clear(mc.level, head().add(dir.scale(d)));
            wasBlocked = blocked;
        }
        if (blocked && speed > 0.0) {          // vuong: thu len, roi xuong, khong duoc thi quay dau
            if (clear(mc.level, head().add(Math.cos(yaw) * 3.0, 3.0, Math.sin(yaw) * 3.0))) pitch = Math.min(1.2, pitch + 0.12);
            else if (clear(mc.level, head().add(Math.cos(yaw) * 3.0, -3.0, Math.sin(yaw) * 3.0))) pitch = Math.max(-1.0, pitch - 0.12);
            else yaw = wrap(yaw + 0.2);
        }
        double cp = Math.cos(pitch);
        Vec3 next = head().add(Math.cos(yaw) * cp * speed, Math.sin(pitch) * speed, Math.sin(yaw) * cp * speed);
        if (!clear(mc.level, next)) next = head().add(0.0, 0.4, 0.0);   // sat tuong: bay thang len
        phasePrev = phase;
        bankPrev = bank;
        rushPrev = rush;
        double go = Math.min(1.0, Math.abs(speed) / FAST);
        phase += 0.11 + 0.15 * go;
        rush += (go - rush) * 0.08;
        double lean = clamp(wrap(wantYaw - yaw) * 0.6, 0.5) * go;
        bank += (lean - bank) * 0.10;
        headPrev = headNow;
        if (speed > 0.0) {
            int steps = (int) Math.ceil(speed / 0.8);
            Vec3 from = head();
            for (int k = 1; k <= steps; k++) {
                Vec3 q = from.lerp(next, (double) k / steps);
                if (!clear(mc.level, q)) break;
                move(q);
            }
        }
        if (speed < 0.0) {                      // lui lai theo dung duong vua bay
            double room = len[(int) ((count - 1) % N)] - len[(int) (oldest % N)] - SIZE - 4.0;
            back = Math.min(Math.max(0.0, room), back - speed);
        }
        headNow = len[(int) ((count - 1) % N)] - back;

        // dat nguoi choi len yen
        if (riding) {
            mountAge++;
            drawBank = bank;
            drawSpin = spin;
            buildSpine(headNow);
            boolean wings = ColorConfig.selected() == 2;
            double seatX = wings ? 0.16 : SEAT_X;
            int i = (int) Math.round((seatX + 0.5) * SPINE);
            double[] r = spine[i];
            double up = wings ? (0.072 - 0.010 * Math.sin(phase * 1.6)) * SIZE - 0.6
                    : 0.011 * SIZE - 0.6 + waveY(SEAT_X, phase) * SIZE;
            Vec3 seat = new Vec3(r[0] + r[9] * up, r[1] + r[10] * up, r[2] + r[11] * up);
            double k = smooth(0.0, MOUNT_TICKS, mountAge);
            Vec3 pos = mountFrom.lerp(seat, k).add(0.0, 4.0 * Math.sin(Math.PI * k), 0.0);
            player.setPos(pos);
            player.setDeltaMovement(Vec3.ZERO);
            player.setYBodyRot((float) Math.toDegrees(yaw) - 90.0f);
            if (dashAge >= 0) {                  // vet nuoc xoay quanh than rong
                for (int w = 0; w < 24; w++) {
                    Vec3 q = pts[pts.length - 6 - w * 6];
                    double a = ticks * 1.3 + w * 0.8;
                    double ox = -Math.sin(yaw) * Math.cos(a) * 2.2, oz = Math.cos(yaw) * Math.cos(a) * 2.2;
                    double oy = Math.sin(a) * 2.2;
                    mc.level.addParticle(ParticleTypes.END_ROD, q.x + ox, q.y + oy, q.z + oz, 0.0, 0.0, 0.0);
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, q.x - ox, q.y - oy, q.z - oz, 0.0, 0.0, 0.0);
                }
            }
        }

        if (riding && mountAge >= MOUNT_TICKS) skills.tick(mc, ticks, at(headNow), pts);
        else skills.stop();

        // khong bi sat thuong roi khi dang cuoi va sau khi nhay xuong
        if (server != null && (riding || safeFall)) {
            UUID id = player.getUUID();
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(id);
                if (sp != null) sp.resetFallDistance();
            });
            if (!riding && (player.onGround() || player.isInWater() || player.getAbilities().flying)) safeFall = false;
        }
    }

    // ---------- ve ----------
    private void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != lastWorld || count < 2) return;
        if (verts == null || west != (ColorConfig.selected() == 2)) load();      // doi skin thi nap lai model

        float part = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double t = (ticks - 1 + part) / 20.0;
        drawPhase = phasePrev + (phase - phasePrev) * part;
        drawBank = bankPrev + (bank - bankPrev) * part;
        drawRush = rushPrev + (rush - rushPrev) * part;
        drawSpin = spin > 0.0 ? spinPrev + (spin - spinPrev) * part : 0.0;
        // ha mieng: gam moi vai giay, va khi phun tia (Z) hoac tung chieu C
        double roar = Math.max(0.0, Math.sin(drawPhase * 0.35));
        roar *= roar; roar *= roar; roar *= roar;
        mouth = roar;
        if (riding && (skills.active == 0 || skills.active == 2)) {
            float age = skills.age(part);
            double end = skills.active == 0 ? 62.0 : 40.0;
            mouth = Math.max(mouth, smooth(0.0, 8.0, age) * (1.0 - smooth(end - 8.0, end, age)));
        }
        rear = 0.0;
        if (riding && skills.active == 0) {                  // ngang dau tu luc roi phong ra
            float age = skills.age(part);
            rear = age < Skills.CHARGE ? smooth(0.0, Skills.CHARGE, age) : 1.0 - 0.7 * smooth(Skills.CHARGE, Skills.CHARGE + 3, age)
                    - 0.3 * smooth(56.0, 66.0, age);
        }
        buildSpine(headPrev + (headNow - headPrev) * part);
        Vec3 cam = ctx.levelState().cameraRenderState.pos;

        double c4 = Math.cos(drawPhase), s4 = Math.sin(drawPhase);
        double c3 = Math.cos(drawPhase * 0.75 + 1.7), s3 = Math.sin(drawPhase * 0.75 + 1.7);
        for (int u = 0; u < posed.length / 6; u++) pose(u, c4, s4, c3, s3, cam);

        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityCutout(ColorConfig.texture()), (pose, vc) -> {
            for (int tri = 0; tri < corners.length; tri += 3) {
                // hinh 4 dinh; ve ca hai mat de rau, canh khong bi mat
                for (int k = 0; k < 4; k++) corner(vc, pose, corners[tri + Math.min(k, 2)]);
                for (int k = 3; k >= 0; k--) corner(vc, pose, corners[tri + Math.min(k, 2)]);
            }
        });
        renderSkill(ctx, part, t, cam);
    }

    private void corner(VertexConsumer vc, PoseStack.Pose pose, int id) {
        int o = id * 6, v = id * 8;
        vc.addVertex(pose, posed[o], posed[o + 1], posed[o + 2]).setColor(255, 255, 255, 255)
          .setUv(verts[v + 6], verts[v + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
          .setNormal(pose, posed[o + 3], posed[o + 4], posed[o + 5]);
    }

    // C so: songDoc(sin,cos), songNgang(sin,cos), bienDo, trongSoChan, hong, lechNhip
    private static final int C = 8;

    private void precompute(int u) {
        int v = u * 8, o = u * C;
        double x = verts[v], y = verts[v + 1], z = verts[v + 2];
        double amp = 0.055 - 0.047 * smooth(-0.5, 0.35, x);
        boolean front = x > 0.19;
        double w = x < 0.37 ? smooth(0.014, 0.040, -y)
                * (1.0 - (front ? smooth(0.038, 0.049, Math.abs(x - 0.309)) : smooth(0.055, 0.075, Math.abs(x - 0.056)))) : 0.0;
        cache[o] = (float) Math.sin(x * 11.0);
        cache[o + 1] = (float) Math.cos(x * 11.0);
        cache[o + 2] = (float) Math.sin(x * 8.0);
        cache[o + 3] = (float) Math.cos(x * 8.0);
        cache[o + 4] = (float) amp;
        cache[o + 5] = (float) w;
        cache[o + 6] = front ? 0.285f : 0.035f;
        cache[o + 7] = (float) (Math.PI * smooth(-0.015, 0.015, z) + (front ? 0.0 : 1.6));
    }

    // bon rong con xoay tu tren troi lao xuong tam tran, dung chung model voi rong lon
    private static Vec3 miniPath(Vec3 c, int k, double age) {
        double p = Math.max(0.0, Math.min(1.15, age / Skills.IMPACT));
        double a = k * Math.PI / 2.0 + p * 7.0, r = 4.0 + 30.0 * Math.max(0.0, 1.0 - p);
        return c.add(Math.cos(a) * r, 3.0 + 52.0 * Math.max(0.0, 1.0 - p * p), Math.sin(a) * r);
    }

    private void renderMinis(VertexConsumer vc, PoseStack.Pose pose, float age, Vec3 cam) {
        if (age > Skills.IMPACT + 4) return;
        for (int k = 0; k < 4; k++) {
            Vec3 p = miniPath(skills.aim, k, age);
            Vec3 f = miniPath(skills.aim, k, age + 0.5).subtract(miniPath(skills.aim, k, age - 0.5)).normalize();
            Vec3 s = f.cross(new Vec3(0.0, 1.0, 0.0)).normalize(), u = s.cross(f);
            for (int tri = 0; tri < corners.length; tri += 3) {
                for (int j = 0; j < 4; j++) {
                    int v = corners[tri + Math.min(j, 2)] * 8;
                    double x = verts[v], z = verts[v + 2];
                    double y = verts[v + 1] + 0.05 * (0.5 - x) * Math.sin(x * 11.0 + age * 0.6 + k);
                    double nx = verts[v + 3], ny = verts[v + 4], nz = verts[v + 5];
                    vc.addVertex(pose, (float) (p.x + (f.x * x + u.x * y + s.x * z) * 14.0 - cam.x),
                                    (float) (p.y + (f.y * x + u.y * y + s.y * z) * 14.0 - cam.y),
                                    (float) (p.z + (f.z * x + u.z * y + s.z * z) * 14.0 - cam.z))
                      .setColor(255, 225, 140, 255).setUv(verts[v + 6], verts[v + 7])
                      .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
                      .setNormal(pose, (float) (f.x * nx + u.x * ny + s.x * nz), (float) (f.y * nx + u.y * ny + s.y * nz),
                                 (float) (f.z * nx + u.z * ny + s.z * nz));
                }
            }
        }
    }

    private void renderSkill(LevelRenderContext ctx, float part, double t, Vec3 cam) {
        int skill = skills.active;
        if (!riding || skill < 0) return;
        if (skill == 2) {
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityCutout(ColorConfig.texture()),
                    (pose, vc) -> renderMinis(vc, pose, skills.age(part), cam));
        }
        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityTranslucentEmissive(GLOW), (pose, vc) -> {
        Effects fx = new Effects(vc, pose, cam);
        float age = skills.age(part);
        if (skill == 0) {
            double[] r = spine[SPINE];
            double lift = west ? (0.094 + 0.05 * rear - 0.010 * Math.sin(drawPhase * 1.6)) * SIZE
                    : (waveY(0.5, drawPhase) + 0.07 * rear) * SIZE - 0.2;
            Vec3 mouth = new Vec3(r[0] + r[9] * lift + r[3] * 0.3, r[1] + r[10] * lift + r[4] * 0.3, r[2] + r[11] * lift + r[5] * 0.3);
            fx.beam(mouth, new Vec3(r[3], r[4], r[5]), skills.aim(part), age, t);
        } else if (skill == 1) {
            fx.thunder(skills.aim, skills.strikes, age, t);
        } else {
            fx.ultimate(skills.aim, age, t);
        }
        });
    }

    private void pose(int u, double c4, double s4, double c3, double s3, Vec3 cam) {
        int v = u * 8, o = u * 6, m = u * C;
        double x = verts[v], y = verts[v + 1], z = verts[v + 2];
        double nx = verts[v + 3], ny = verts[v + 4], nz = verts[v + 5];
        if (west) {
            poseWest(u, o, x, y, z, nx, ny, nz, cam);
            return;
        }
        double amp = cache[m + 4], w = cache[m + 5];
        double sin11 = cache[m], cos11 = cache[m + 1], sin8 = cache[m + 2], cos8 = cache[m + 3];

        // chan dap: chi dinh thuoc chan moi phai tinh lai
        if (w > 0.0) {
            double hx = cache[m + 6];
            double ang = w * (0.45 * (1.0 - 0.6 * drawRush) * Math.sin(drawPhase * 1.25 + cache[m + 7]) - 0.75 * drawRush);
            double c = Math.cos(ang), s = Math.sin(ang), dx = x - hx, dy = y + 0.017;
            x = hx + c * dx - s * dy;
            y = -0.017 + s * dx + c * dy;
            double n0 = nx;
            nx = c * n0 - s * ny;
            ny = s * n0 + c * ny;
            amp = 0.055 - 0.047 * smooth(-0.5, 0.35, x);
            sin11 = Math.sin(x * 11.0); cos11 = Math.cos(x * 11.0);
            sin8 = Math.sin(x * 8.0); cos8 = Math.cos(x * 8.0);
        }

        // ham duoi quay quanh khop mieng
        double jaw = jawWeight[u];
        if (jaw > 0.0 && mouth > 0.0) {
            double ang = -0.55 * mouth * jaw, c = Math.cos(ang), s = Math.sin(ang), dx = x - 0.458, dy = y - 0.001;
            x = 0.458 + c * dx - s * dy;
            y = 0.001 + s * dx + c * dy;
            double n0 = nx;
            nx = c * n0 - s * ny;
            ny = s * n0 + c * ny;
        }
        // rau bay: phat pho, bay lao nhanh thi bi thoi nguoc ra sau
        if (x > 0.358 && y < -0.02) {
            double f = smooth(0.02, 0.07, -y);
            z += 0.016 * f * Math.sin(drawPhase * 1.7 + y * 60.0);
            x -= 0.045 * f * drawRush;
        }
        // chum duoi rung rinh nhu lua
        if (x < -0.35) {
            double f = smooth(0.35, 0.5, -x);
            z += 0.014 * f * Math.sin(drawPhase * 2.3 + x * 30.0 + y * 80.0);
            y += 0.009 * f * Math.cos(drawPhase * 2.0 + x * 24.0);
        }
        // dai lua hai ben luon song
        double wing = x < 0.2 && y > -0.012 ? smooth(0.022, 0.045, Math.abs(z)) : 0.0;
        y += 0.014 * wing * Math.sin(drawPhase * 1.4 + x * 25.0);
        // than phap phong nhu dang tho, dau ngoanh theo huong re
        double breath = 1.0 + 0.06 * Math.sin(drawPhase * 0.6) * smooth(0.0, 0.15, 0.3 - Math.abs(x + 0.03));
        y *= breath;
        z *= breath;
        double look = smooth(0.2, 0.5, x);
        z += 0.08 * drawBank * look * look;
        double h = (y + amp * (sin11 * c4 + cos11 * s4) + 0.07 * rear * smooth(0.15, 0.5, x)) * SIZE;
        double r = (z + amp * 0.6 * (sin8 * c3 + cos8 * s3)) * SIZE;
        place(o, x, h, r, nx, ny, nz, cam);
    }

    // rong phuong Tay: vo canh, chan thu duoi bung, duoi quay, ham ha ra
    private void poseWest(int u, int o, double x, double y, double z, double nx, double ny, double nz, Vec3 cam) {
        double wing = extra[u * 3], jaw = extra[u * 3 + 1];
        int leg = Math.round(extra[u * 3 + 2]);
        double beat = drawPhase * 1.6;
        if (wing != 0.0) {
            double side = wing, out = z * side;
            double ny0 = ny, nOut = nz * side;
            double tipBend = smooth(0.24, 0.40, out) * 0.45 * Math.sin(beat - 1.1);   // dau canh tre nhip
            if (tipBend != 0.0) {
                double c = Math.cos(tipBend), s = Math.sin(tipBend), dz = out - 0.28, dy = y - 0.09;
                out = 0.28 + c * dz - s * dy;
                y = 0.09 + s * dz + c * dy;
                double a = nOut;
                nOut = c * a - s * ny0;
                ny0 = s * a + c * ny0;
            }
            double flap = (0.60 * Math.sin(beat) * (1.0 - 0.45 * drawRush) + 0.12) * smooth(0.0, 0.07, z * side - 0.042);
            double c = Math.cos(flap), s = Math.sin(flap), dz = out - 0.045, dy = y - 0.05;
            out = 0.045 + c * dz - s * dy;
            y = 0.05 + s * dz + c * dy;
            ny = s * nOut + c * ny0;
            nz = (c * nOut - s * ny0) * side;
            z = out * side;
        }
        if (leg > 0) {
            double hx = leg <= 2 ? 0.085 : -0.095;
            double f = smooth(0.0, 0.045, -0.015 - y);
            double ang = f * (0.20 * Math.sin(drawPhase * 1.25 + leg * 1.6) * (1.0 - drawRush) - 0.85 * drawRush);
            double c = Math.cos(ang), s = Math.sin(ang), dx = x - hx, dy = y + 0.015;
            x = hx + c * dx - s * dy;
            y = -0.015 + s * dx + c * dy;
            double a = nx;
            nx = c * a - s * ny;
            ny = s * a + c * ny;
        }
        if (jaw > 0.0 && mouth > 0.0) {
            double ang = -0.55 * mouth, c = Math.cos(ang), s = Math.sin(ang), dx = x - 0.39, dy = y - 0.096;
            x = 0.39 + c * dx - s * dy;
            y = 0.096 + s * dx + c * dy;
            double a = nx;
            nx = c * a - s * ny;
            ny = s * a + c * ny;
        }
        double sway = smooth(0.1, 0.5, -x);
        y += (0.004 + 0.045 * sway) * Math.sin(x * 9.0 + drawPhase) - 0.010 * Math.sin(beat);
        z += 0.05 * sway * Math.sin(x * 8.0 + drawPhase * 0.75 + 1.7);
        double neck = smooth(0.2, 0.5, x);
        z += 0.08 * drawBank * neck * neck;
        y += 0.05 * rear * smooth(0.2, 0.45, x);
        place(o, x, y * SIZE, z * SIZE, nx, ny, nz, cam);
    }

    // dat mot dinh len duong bay
    private void place(int o, double x, double h, double r, double nx, double ny, double nz, Vec3 cam) {
        double q = Math.max(0.0, Math.min(SPINE - 0.001, (x + 0.5) * SPINE));
        int i = (int) q;
        double k = q - i;
        double[] a = spine[i], b = spine[i + 1];
        double extra = ((x + 0.5) - q / SPINE) * SIZE; // phan nho ra ngoai hai dau
        double px = a[0] + (b[0] - a[0]) * k, py = a[1] + (b[1] - a[1]) * k, pz = a[2] + (b[2] - a[2]) * k;
        double fx = a[3] + (b[3] - a[3]) * k, fy = a[4] + (b[4] - a[4]) * k, fz = a[5] + (b[5] - a[5]) * k;
        double sx = a[6] + (b[6] - a[6]) * k, sy = a[7] + (b[7] - a[7]) * k, sz = a[8] + (b[8] - a[8]) * k;
        double ux = a[9] + (b[9] - a[9]) * k, uy = a[10] + (b[10] - a[10]) * k, uz = a[11] + (b[11] - a[11]) * k;

        posed[o] = (float) (px + fx * extra + ux * h + sx * r - cam.x);
        posed[o + 1] = (float) (py + fy * extra + uy * h + sy * r - cam.y);
        posed[o + 2] = (float) (pz + fz * extra + uz * h + sz * r - cam.z);
        posed[o + 3] = (float) (fx * nx + ux * ny + sx * nz);
        posed[o + 4] = (float) (fy * nx + uy * ny + sy * nz);
        posed[o + 5] = (float) (fz * nx + uz * ny + sz * nz);
    }
}
