package com.rdt.connectedfreedom.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class CueWheel extends Screen {
    private record Cue(String label, String action) {}
    private static final Cue[] CUES = {
        new Cue("Name", "name"), new Cue("Good", "good"), new Cue("Yes", "yes"), new Cue("Here", "here"),
        new Cue("Let's go", "letsgo"), new Cue("Help", "help"), new Cue("Done", "done"), new Cue("Journal", "open")
    };
    private static final Cue[] PLAY = {
        new Cue("Ready", "ready"), new Cue("Tug", "toy"), new Cue("Out", "out"), new Cue("Yes", "yes"),
        new Cue("Done", "done"), new Cue("Celebrate", "celebrate"), new Cue("Set down\nline", "lead"), new Cue("Line\nlength", "line")
    };
    private static final int SIZE = 192;
    private static final double ANGLE = Math.PI / 4;
    private static final Identifier WHEEL = Identifier.fromNamespaceAndPath("rdt", "textures/gui/cue_wheel.png");
    private static final Identifier FOCUS = Identifier.fromNamespaceAndPath("rdt", "textures/gui/cue_focus.png");
    private boolean play;
    private int selected = -1;

    public CueWheel() { super(Component.literal("Pup cue wheel")); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int x, int y, float partial) {}

    private int cx() { return width / 2; }
    private int cy() { return height / 2 - 4; }

    private int sector(double x, double y) {
        double dx = x - cx(), dy = y - cy();
        double radius = Math.hypot(dx, dy);
        if (radius < 33 || radius > 94) return -1;
        double angle = Math.atan2(dx, -dy);
        int nearest = (int)Math.round(angle / ANGLE);
        return Math.abs(angle - nearest * ANGLE) < ANGLE / 2 - .026 ? Math.floorMod(nearest, 8) : -1;
    }

    private void page(boolean play) {
        this.play = play;
        selected = -1;
    }

    private void rotate(int step) {
        selected = selected < 0 ? (step > 0 ? 0 : 7) : Math.floorMod(selected + step, 8);
    }

    private void choose(int index) {
        RdtClient.send((play ? PLAY : CUES)[index].action(), "");
        onClose();
    }

    @Override public void mouseMoved(double x, double y) {
        selected = sector(x, y);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x = event.x(), y = event.y();
        if (y >= cy() + 97 && y <= cy() + 111 && Math.abs(x - cx()) <= 81) {
            page(x >= cx());
            return true;
        }
        int hit = sector(x, y);
        if (hit >= 0) {
            choose(hit);
            return true;
        }
        return false;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        double amount = vertical == 0 ? horizontal : vertical;
        if (amount != 0) rotate(amount < 0 ? 1 : -1);
        return amount != 0;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_TAB -> page(!play);
            case InputConstants.KEY_RIGHT, InputConstants.KEY_DOWN -> rotate(1);
            case InputConstants.KEY_LEFT, InputConstants.KEY_UP -> rotate(-1);
            case InputConstants.KEY_RETURN -> { if (selected >= 0) choose(selected); }
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    private void centered(GuiGraphicsExtractor g, String label, int x, int y, int color) {
        g.text(font, label, x - font.width(label) / 2, y, color);
    }

    private void tab(GuiGraphicsExtractor g, String label, int x, boolean active) {
        g.fill(x - 39, cy() + 97, x + 39, cy() + 111, active ? 0xDA38594C : 0xB5182825);
        centered(g, label, x, cy() + 100, active ? 0xFFFFE5AB : 0xFFE1F3E8);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        int x = cx(), y = cy(), left = x - SIZE / 2, top = y - SIZE / 2;
        g.blit(RenderPipelines.GUI_TEXTURED, WHEEL, left, top, 0, 0, SIZE, SIZE, SIZE, SIZE);
        if (selected >= 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, FOCUS, left, top, (selected % 4) * SIZE, (selected / 4) * SIZE,
                SIZE, SIZE, 4 * SIZE, 2 * SIZE);
        }
        var view = RdtClient.view;
        Cue[] cues = play ? PLAY : CUES;
        for (int index = 0; index < cues.length; index++) {
            String label = cues[index].label();
            if (play && index == 6 && view != null && !view.leashed()) label = "Pick up\nline";
            String[] lines = label.split("\n");
            int dx = (int)Math.round(Math.sin(index * ANGLE) * 66);
            int dy = (int)Math.round(-Math.cos(index * ANGLE) * 66);
            for (int row = 0; row < lines.length; row++) {
                centered(g, lines[row], x + dx, y + dy - lines.length * 5 + 1 + row * 10,
                    index == selected ? 0xFFFFE5AB : 0xFFF0F7ED);
            }
        }
        String name = view == null || view.name().isEmpty() ? "Pup" : font.plainSubstrByWidth(view.name(), 52);
        centered(g, name, x, y - 10, 0xFFFFE5AB);
        centered(g, play ? "Play" : "Cues", x, y + 2, 0xFFC0E1CF);
        tab(g, "Cues", x - 42, !play);
        tab(g, "Play & line", x + 42, play);
        centered(g, "Click or scroll + Enter   |   Tab switches", x, y - 108, 0xFFE3F2E7);
    }
}
