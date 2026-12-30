package vn.rongtutien;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ColorScreen extends Screen {
    private final Screen parent;

    ColorScreen(Screen parent) {
        super(Component.literal("Mau rong"));
        this.parent = parent;
    }

    @Override
    public void init() {
        int top = Math.max(8, this.height / 2 - 96);
        int left = this.width / 2 - 158, right = this.width / 2 + 4;
        for (int i = 0; i < ColorConfig.NAMES.length; i++) {
            if (i == ColorConfig.OWNER && !ColorConfig.unlocked()) continue;
            int index = i;
            String label = (i == ColorConfig.selected() ? "» " : "") + ColorConfig.NAMES[i];
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                ColorConfig.select(index);
                refresh();
            }).bounds(left, top + i * 22, 154, 20).build());
        }
        for (int i = 0; i < ColorConfig.TITLES.length; i++) {
            int index = i;
            String label = ColorConfig.TITLES[i] + ": " + ColorConfig.CHOICES[i][ColorConfig.option(i)];
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                ColorConfig.cycle(index);
                refresh();
            }).bounds(right, top + i * 22, 154, 20).build());
        }
        String training = "Tu luyen: " + (Cultivation.enabled() ? "Bat" : "Tat");
        addRenderableWidget(Button.builder(Component.literal(training), b -> {
            Cultivation.toggle();
            refresh();
        }).bounds(right, top + ColorConfig.TITLES.length * 22, 154, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Xong"), b -> onClose())
                .bounds(this.width / 2 - 77, top + ColorConfig.NAMES.length * 22 + 8, 154, 20).build());
    }

    private void refresh() {
        Minecraft.getInstance().gui.setScreen(new ColorScreen(parent));
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
