package vn.rongtutien;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

// mau rong dang chon, luu trong config/rongtutien-color.txt
final class ColorConfig {
    static final String[] KEYS = {"", "_thanh", "_hac", "_kim", "_bang", "_huyet", "_tu", "_owner"};
    static final String[] NAMES = {"Mac dinh (trang do)", "Thanh Long (xanh ngoc)", "Hac Long (rong Tay)", "Kim Long (vang)",
            "Bang Long (xanh bang)", "Huyet Long (do mau)", "Tu Long (tim)", "Long Chu (owner)"};
    static final int OWNER = 7;
    // cac muc cai dat: kich thuoc, toc do, rung man hinh, pha block
    static final String[] TITLES = {"Kich thuoc", "Toc do", "Rung man hinh", "Pha block"};
    static final String[][] CHOICES = {{"Nho", "Vua", "To", "Khong lo"}, {"Cham", "Vua", "Nhanh"},
            {"Tat", "Vua", "Manh"}, {"Tat", "Bat"}};
    private static final double[] SIZES = {24.0, 36.0, 50.0, 70.0};
    private static final double[] SPEEDS = {0.6, 0.95, 1.4};
    private static final float[] SHAKES = {0.0f, 1.0f, 1.8f};
    private static final int[] values = {0, 1, 1, 1, 1, 0};      // mau, roi 4 muc tren
    private static boolean loaded;
    private static Identifier texture;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("rongtutien-color.txt");
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            String[] parts = Files.readString(file()).trim().split(" ");
            for (int i = 0; i < parts.length && i < values.length; i++) {
                int limit = i == 0 ? KEYS.length : i == 5 ? 2 : CHOICES[i - 1].length;
                int v = Integer.parseInt(parts[i]);
                if (v >= 0 && v < limit) values[i] = v;
            }
            if (values[0] == OWNER && values[5] == 0) values[0] = 0;
        } catch (IOException | NumberFormatException e) {
            System.err.println("[rongtutien] file cai dat hong, dung mac dinh: " + e);
        }
    }

    private static void save() {
        texture = null;
        try {
            Files.writeString(file(), values[0] + " " + values[1] + " " + values[2] + " " + values[3] + " " + values[4] + " " + values[5]);
        } catch (IOException e) {
            System.err.println("[rongtutien] khong luu duoc cai dat: " + e);
        }
    }

    static boolean unlocked() {
        load();
        return values[5] == 1;
    }

    // mo khoa skin chu nhan va mac luon
    static void unlock() {
        load();
        values[5] = 1;
        values[0] = OWNER;
        save();
    }

    static int selected() {
        load();
        return values[0];
    }

    static void select(int i) {
        load();
        values[0] = i;
        save();
    }

    static int option(int n) {
        load();
        return values[n + 1];
    }

    static void cycle(int n) {
        load();
        values[n + 1] = (values[n + 1] + 1) % CHOICES[n].length;
        save();
    }

    static double size() {
        return SIZES[option(0)];
    }

    static double speed() {
        return SPEEDS[option(1)];
    }

    static float shake() {
        return SHAKES[option(2)];
    }

    static boolean breakBlocks() {
        return option(3) == 1;
    }

    static Identifier texture() {
        if (texture == null) {
            texture = Identifier.fromNamespaceAndPath("rongtutien", "textures/dragon" + KEYS[selected()] + ".png");
        }
        return texture;
    }
}
