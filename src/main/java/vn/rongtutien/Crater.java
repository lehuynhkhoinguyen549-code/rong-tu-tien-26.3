package vn.rongtutien;

import java.util.HashMap;
import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedDeque;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// ho pha dan tu tam ra ngoai qua nhieu tick. Chi goi tren luong may chu
final class Crater {
    private static final long TIME_SMALL = 6_000_000L, TIME_BIG = 12_000_000L;   // nano giay moi tick
    private static final ConcurrentLinkedDeque<Crater> QUEUE = new ConcurrentLinkedDeque<>();
    private static final HashMap<Integer, int[]> DISCS = new HashMap<>();        // cac cot theo ban kinh, gan tam truoc
    private static long lastRun;

    private final ServerLevel level;
    private final BlockPos center;
    private final int radius, depth, up;
    private final boolean sphere;
    private final int[] columns;
    private int column, y, low = 1;

    private Crater(ServerLevel level, BlockPos center, int radius, int depth, int up, boolean sphere) {
        this.level = level;
        this.center = center;
        this.radius = radius;
        this.depth = depth;
        this.up = up;
        this.sphere = sphere;
        this.columns = DISCS.computeIfAbsent(radius, Crater::disc);
    }

    // ho cau ban kinh 40 cua cac skin thuong
    static void start(ServerLevel level, BlockPos center) {
        QUEUE.add(new Crater(level, center, 40, 40, 40, true));
    }

    // ho long chao cuc rong cua Long Chu
    static void bowl(ServerLevel level, BlockPos center, int radius, int depth, int up) {
        QUEUE.add(new Crater(level, center, radius, depth, up, false));
    }

    static void clear() {
        QUEUE.clear();
    }

    static boolean busy() {
        return !QUEUE.isEmpty();
    }

    private static int[] disc(int r) {
        int max = r * r;
        int[] count = new int[max + 2];
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                if (x * x + z * z <= max) count[x * x + z * z + 1]++;
        for (int i = 1; i < count.length; i++) count[i] += count[i - 1];
        int[] out = new int[count[max + 1]];
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                if (x * x + z * z <= max) out[count[x * x + z * z]++] = ((x + r) << 16) | (z + r);
        return out;
    }

    static void tick() {
        long start = System.nanoTime();
        if (start - lastRun < 40_000_000L) return;
        lastRun = start;
        Iterator<Crater> it = QUEUE.iterator();
        if (!it.hasNext()) return;
        Crater c = it.next();
        long budget = c.sphere ? TIME_SMALL : TIME_BIG;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        int checked = 0;
        while (c.column < c.columns.length) {
            int packed = c.columns[c.column];
            int dx = (packed >> 16) - c.radius, dz = (packed & 0xFFFF) - c.radius;
            if (c.low > 0) {                       // bat dau mot cot moi
                // chunk chua load thi bo qua, khong bat game tao them (nguyen nhan dung hinh)
                if (!c.level.hasChunk((c.center.getX() + dx) >> 4, (c.center.getZ() + dz) >> 4)) {
                    c.column++;
                    if ((++checked & 63) == 0 && System.nanoTime() - start > budget) return;
                    continue;
                }
                double q = (double) (dx * dx + dz * dz) / ((double) c.radius * c.radius);
                int half = (int) Math.sqrt((double) c.radius * c.radius - dx * dx - dz * dz);
                c.low = c.sphere ? -half : -(int) (c.depth * (1.0 - q));
                c.y = c.sphere ? half : c.up;
            }
            while (c.y >= c.low) {
                if ((++checked & 63) == 0 && System.nanoTime() - start > budget) return;
                pos.set(c.center.getX() + dx, c.center.getY() + c.y--, c.center.getZ() + dz);
                if (c.level.isOutsideBuildHeight(pos)) continue;
                BlockState state = c.level.getBlockState(pos);
                // bedrock, obsidian, khung cong... duoc giu lai
                if (state.isAir() || state.getBlock().getExplosionResistance() >= 1200.0f) continue;
                c.level.setBlock(pos, air, 18);
            }
            c.column++;
            c.low = 1;
        }
        it.remove();
    }
}
