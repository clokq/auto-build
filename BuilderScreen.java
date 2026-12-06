package dev.autobuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class BuilderScreen extends Screen {
    private static final int PER_PAGE = 6;
    private final List<Path> files = new ArrayList<>();
    private int page;

    public BuilderScreen() { super(Component.literal("Schematic AutoBuilder")); }

    @Override
    protected void init() {
        files.clear();
        Path dir = FabricLoader.getInstance().getGameDir().resolve("schematics");
        try {
            Files.createDirectories(dir);
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(f -> {
                    String n = f.getFileName().toString().toLowerCase();
                    return n.endsWith(".litematic") || n.endsWith(".schem");
                }).sorted().forEach(files::add);
            }
        } catch (IOException ignored) {}

        int cx = width / 2, y = 44;
        int start = page * PER_PAGE;
        for (int i = start; i < Math.min(files.size(), start + PER_PAGE); i++) {
            Path f = files.get(i);
            boolean sel = Builder.schematic != null && Builder.schematic.name.equals(f.getFileName().toString());
            addRenderableWidget(Button.builder(Component.literal((sel ? "> " : "") + f.getFileName()), b -> choose(f))
                    .bounds(cx - 120, y, 240, 20).build());
            y += 22;
        }
        y = 44 + PER_PAGE * 22 + 4;
        addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> { if (page > 0) { page--; rebuildWidgets(); } })
                .bounds(cx - 120, y, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
            if ((page + 1) * PER_PAGE < files.size()) { page++; rebuildWidgets(); }
        }).bounds(cx + 60, y, 60, 20).build());
        y += 26;
        addRenderableWidget(Button.builder(Component.literal("Set origin to my position"), b -> {
            if (minecraft != null && minecraft.player != null) {
                Builder.origin = minecraft.player.blockPosition();
                Builder.pending.clear();
                Builder.status = "Origin set to " + Builder.origin.toShortString();
            }
        }).bounds(cx - 120, y, 240, 20).build());
        y += 22;
        addRenderableWidget(new SpeedSlider(cx - 120, y, 240, 20));
        y += 24;
        addRenderableWidget(Button.builder(Component.literal(Builder.running ? "Pause" : "Start"), b -> {
            Builder.toggle();
            b.setMessage(Component.literal(Builder.running ? "Pause" : "Start"));
        }).bounds(cx - 120, y, 118, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> Builder.cancel())
                .bounds(cx + 2, y, 118, 20).build());
        y += 22;
        addRenderableWidget(Button.builder(Component.literal("Clear chest"), b -> Builder.chest = null)
                .bounds(cx - 120, y, 240, 20).build());
    }

    private void choose(Path f) {
        try {
            Builder.schematic = Schematic.load(f);
            Builder.pending.clear();
            Builder.running = false;
            Builder.status = "Loaded " + Builder.schematic.name + " (" + Builder.schematic.blocks.size() + " blocks)";
        } catch (Exception e) {
            Builder.status = "Failed to load: " + e.getMessage();
        }
        rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        center(graphics, "Schematic AutoBuilder", 14, 0xFFFFD27F);
        center(graphics, "Put .litematic / .schem files in .minecraft/schematics", 28, 0xFFAAAAAA);
        String chest = Builder.chest == null ? "none (right-click a chest with an axe)" : Builder.chest.toShortString();
        center(graphics, "Chest: " + chest, height - 36, 0xFFFFFFFF);
        center(graphics, Builder.status, height - 22, 0xFF7FFFAA);
        if (Builder.total > 0) {
            int w = 200, x = width / 2 - w / 2, y = height - 10;
            graphics.fill(x - 1, y - 1, x + w + 1, y + 5, 0xFF000000);
            graphics.fill(x, y, x + (int) (w * ((float) Builder.done / Builder.total)), y + 4, 0xFFD2A24C);
        }
    }

    private void center(GuiGraphicsExtractor g, String text, int y, int color) {
        g.text(font, text, width / 2 - font.width(text) / 2, y, color, true);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static final class SpeedSlider extends AbstractSliderButton {
        SpeedSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), (Builder.speed - 1) / 19.0);
            updateMessage();
        }
        @Override protected void updateMessage() { setMessage(Component.literal("Speed: " + Builder.speed + " blocks/s")); }
        @Override protected void applyValue() { Builder.speed = 1 + (int) Math.round(value * 19); }
    }
}
