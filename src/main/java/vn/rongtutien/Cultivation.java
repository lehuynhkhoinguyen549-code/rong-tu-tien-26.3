package vn.rongtutien;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;

// tu luyen: rong lon dan theo linh khi, mo khoa dan cac chieu. Luu trong config/rongtutien-tuluyen.txt
final class Cultivation {
    static final String[] NAMES = {"Au Long", "Giao Long", "Phi Long", "Thien Long", "Chan Long"};
    private static final int[] NEED = {0, 30, 80, 180, 350};
    private static final double[] SCALE = {0.4, 0.55, 0.7, 0.85, 1.0};
    private static final int[] UNLOCK = {1, 2, 4};            // cap mo chieu Z, X, C

    private static boolean loaded, enabled = true;
    private static int qi, chosen;               // chosen = 0: dung cap cao nhat

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("rongtutien-tuluyen.txt");
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            String[] parts = Files.readString(file()).trim().split(" ");
            qi = Math.max(0, Integer.parseInt(parts[0]));
            enabled = parts.length < 2 || !parts[1].equals("0");
            chosen = parts.length < 3 ? 0 : Integer.parseInt(parts[2]);
        } catch (IOException | NumberFormatException e) {
            System.err.println("[rongtutien] file tu luyen hong: " + e);
        }
    }

    private static synchronized void save() {
        try {
            Files.writeString(file(), qi + " " + (enabled ? 1 : 0) + " " + chosen);
        } catch (IOException e) {
            System.err.println("[rongtutien] khong luu duoc tu luyen: " + e);
        }
    }

    static synchronized boolean enabled() {
        load();
        return enabled;
    }

    static synchronized void toggle() {
        load();
        enabled = !enabled;
        save();
    }

    // ma owner / tester: len thang cap cuoi va giu luon
    static synchronized void max() {
        load();
        qi = NEED[NEED.length - 1];
        save();
    }

    static synchronized void gain(int amount) {
        load();
        if (!enabled || qi >= NEED[NEED.length - 1]) return;
        qi += amount;
        save();
    }

    // cap 1..5; tat tu luyen hoac mac skin Long Chu thi coi nhu cap toi da
    static synchronized int level() {
        load();
        if (!enabled || ColorConfig.selected() == ColorConfig.OWNER) return NAMES.length;
        int level = 1;
        while (level < NEED.length && qi >= NEED[level]) level++;
        return level;
    }

    // cap dang hien (bam J de doi), khong vuot qua cap da dat
    static synchronized int shown() {
        int level = level();
        return chosen > 0 && chosen < level ? chosen : level;
    }

    // doi vong: 1, 2, ... cap da dat, roi quay lai 1
    static synchronized String next() {
        int level = level();
        chosen = shown() >= level ? 1 : shown() + 1;
        if (chosen >= level) chosen = 0;
        save();
        return "Hinh dang: " + NAMES[shown() - 1] + " (cap " + shown() + "/" + level + ")";
    }

    static double scale() {
        return SCALE[shown() - 1];
    }

    static int unlockLevel(int skill) {
        return UNLOCK[skill];
    }

    static synchronized String status() {
        int level = level();
        String text = NAMES[level - 1] + " (cap " + level + ")";
        return level < NEED.length ? text + " " + qi + "/" + NEED[level] + " linh khi" : text;
    }
}
