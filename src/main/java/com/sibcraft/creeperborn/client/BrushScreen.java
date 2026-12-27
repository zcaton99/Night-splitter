package com.sibcraft.creeperborn.client;

import com.sibcraft.creeperborn.BrushBook;
import com.sibcraft.creeperborn.BrushDrawing;
import com.sibcraft.creeperborn.BrushNetwork;
import java.util.ArrayDeque;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public abstract class BrushScreen extends Screen {
    private static final int PRIMARY_MOUSE_BUTTON = 1;
    private static final int SECONDARY_MOUSE_BUTTON = 3;
    private static final int PAPER = 0xFFFFECD1;
    private static final int CREAM = 0xFFFFEDD2;
    private static final int MUTED = 0xFFC9BCD7;
    private static final int GOLD = 0xFFFFCD78;
    protected BrushBook book;
    protected int tier;
    protected String notice;
    protected boolean waiting;

    private BrushScreen(String title, BrushNetwork.View view) {
        super(Component.literal(title));
        book = view.book();
        tier = view.tier();
        notice = view.notice();
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BrushNetwork.View.TYPE, (view, context) -> {
            var client = context.client();
            var active = client.gui.screen();
            if (view.screen() == 1 && active == null) client.gui.setScreen(new Canvas(view, -1));
            else if (view.screen() == 2 && active == null) client.gui.setScreen(new Wheel(view));
            else if (view.screen() == 0 && active instanceof BrushScreen brush && brush.waiting) brush.receive(view);
        });
    }

    private void receive(BrushNetwork.View view) {
        boolean saved = view.book().revision() != book.revision() && view.notice().startsWith("Painting saved.");
        book = view.book();
        tier = view.tier();
        notice = view.notice();
        waiting = false;
        if (saved) {
            if (minecraft.player != null) minecraft.player.sendOverlayMessage(Component.literal(view.notice()));
            onClose();
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    protected Button button(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), button -> action.run()).bounds(x, y, w, 18).build());
    }

    protected void center(GuiGraphicsExtractor gui, String text, int x, int y, int color) {
        gui.text(font, text, x - font.width(text) / 2, y, color);
    }

    protected static void pixels(GuiGraphicsExtractor gui, byte[] pixels, int left, int top, int cell) {
        for (int y = 0; y < BrushDrawing.SIZE; y++) for (int x = 0; x < BrushDrawing.SIZE; x++) {
            int value = pixels[y * BrushDrawing.SIZE + x];
            if (value > 0 && value < BrushDrawing.COLORS.length) gui.fill(left + x * cell, top + y * cell,
                left + (x + 1) * cell, top + (y + 1) * cell, 0xFF000000 | BrushDrawing.COLORS[value]);
        }
    }

    private static final class Canvas extends BrushScreen {
        private final int index;
        private final byte[] painting;
        private final ArrayDeque<byte[]> undo = new ArrayDeque<>();
        private EditBox name;
        private Button save;
        private final String initialName;
        private int color = 1, radius, cell, left, top, side, right, controlWidth, paletteY, swatch;
        private int lastX = -1, lastY = -1;
        private boolean drawing, erasing;

        Canvas(BrushNetwork.View view, int index) {
            super("Brush Brush Canvas", view);
            this.index = index;
            painting = index < 0 ? new byte[BrushDrawing.PIXELS] : book.drawings().get(index).pixels().clone();
            initialName = index < 0 ? "" : book.drawings().get(index).name();
        }

        @Override protected void init() {
            int w = Math.min(width - 12, 438);
            cell = Math.clamp(Math.min((height - 61) / BrushDrawing.SIZE, (w - 121) / BrushDrawing.SIZE), 2, 8);
            side = cell * BrushDrawing.SIZE;
            left = (width - w) / 2;
            top = Math.max(23, (height - side - 26) / 2);
            right = left + side + 12;
            controlWidth = w - side - 12;
            swatch = Math.min(height < 205 ? 12 : 16, (controlWidth - 4) / 7);
            paletteY = top + 46;
            String old = name == null ? initialName : name.getValue();
            name = new EditBox(font, right, top + 12, controlWidth, 18, Component.literal("Name or description"));
            name.setHint(Component.literal("e.g. flying surfboard"));
            name.setMaxLength(BrushDrawing.NAME_LENGTH);
            name.setValue(old);
            addRenderableWidget(name);
            int half = (controlWidth - 4) / 2;
            int tools = Math.min(Math.max(paletteY + 3 * swatch + 4, top + side - 56), height - 67);
            button("Fine", right, tools, half, () -> { radius = 0; if (color == 0) color = 1; });
            button("Wide", right + half + 4, tools, half, () -> { radius = 1; if (color == 0) color = 1; });
            button("Eraser", right, tools + 20, half, () -> color = 0);
            button("Undo", right + half + 4, tools + 20, half, () -> { if (!undo.isEmpty()) System.arraycopy(undo.pop(), 0, painting, 0, painting.length); });
            save = button(index < 0 ? "Save drawing" : "Overwrite drawing", right, tools + 40, controlWidth, this::save);
            button("Close", left, top + side + 4, Math.min(side, 64), this::onClose);
        }

        private BrushDrawing current() {
            return new BrushDrawing(name == null ? initialName : name.getValue().strip(), painting);
        }

        private void save() {
            BrushDrawing draft = current();
            if (waiting) return;
            if (!draft.valid(tier)) {
                notice = "Give your drawing a name and paint at least one pixel.";
                return;
            }
            if (!ClientPlayNetworking.canSend(BrushNetwork.Save.TYPE)) {
                notice = "This server cannot save Brush drawings.";
                return;
            }
            waiting = true;
            notice = "Saving…";
            ClientPlayNetworking.send(new BrushNetwork.Save(book.revision(), index, new BrushDrawing(draft.name(), painting.clone())));
        }

        @Override public void extractRenderState(GuiGraphicsExtractor gui) {
            gui.fill(0, 0, width, height, 0xA6191526);
            int rightEdge = right + controlWidth;
            int bottom = Math.min(height - 1, Math.max(top + side + 24, save.getY() + 35));
            gui.fill(left - 5, top - 21, rightEdge + 5, bottom, 0xEE241F35);
            gui.text(font, "Brush Brush", left, top - 16, GOLD);
            String count = book.drawings().size() + "/" + BrushDrawing.capacity(tier) + " saved";
            gui.text(font, count, rightEdge - font.width(count), top - 16, MUTED);
            gui.fill(left - 1, top - 1, left + side + 1, top + side + 1, 0xFFFFC277);
            gui.fill(left, top, left + side, top + side, PAPER);
            for (int i = 1; i < BrushDrawing.SIZE; i++) {
                int n = i * cell;
                gui.fill(left + n, top, left + n + 1, top + side, 0x16A97C68);
                gui.fill(left, top + n, left + side, top + n + 1, 0x16A97C68);
            }
            pixels(gui, painting, left, top, cell);
            gui.text(font, "Name or description", right, top + 1, CREAM);
            BrushDrawing draft = current();
            var kind = draft.kind();
            String label = kind.ranged() ? (draft.automatic() ? "Auto " : "Semi-auto ")
                + kind.label.substring("Held ".length())
                : kind == BrushDrawing.Kind.FIGHTER && draft.guarding() ? "Paint guard" : kind.label;
            var sigil = kind == BrushDrawing.Kind.SIGIL ? com.sibcraft.creeperborn.BrushSigilInk.read(draft, tier) : null;
            if (sigil != null) label = sigil.label();
            String modifier = sigil != null ? "" : draft.effect() == BrushDrawing.Effect.NONE ? "" : " + " + draft.effect().label;
            gui.text(font, font.plainSubstrByWidth(label + modifier + "  •  Detail " + draft.detail() + "/6",
                controlWidth), right, top + 34, GOLD);
            for (int i = 1; i < BrushDrawing.colors(tier); i++) {
                int x = right + ((i - 1) % 7) * swatch, y = paletteY + ((i - 1) / 7) * swatch;
                if (i == color) gui.fill(x, y, x + swatch, y + swatch, GOLD);
                gui.fill(x + 2, y + 2, x + swatch - 2, y + swatch - 2, 0xFF000000 | BrushDrawing.COLORS[i]);
            }
            String hint = notice.isEmpty() ? "Draw with left click • Erase with right click" : notice;
            int px = gui.mouseX() - right, py = gui.mouseY() - paletteY;
            if (notice.isEmpty() && kind.horizontal()) hint = "Top view • draw the nose at the top";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.FIGHTER && draft.snakeProfile())
                hint = "Side view • head left, leave gaps between snakes";
            if (notice.isEmpty() && kind.ranged()) hint = draft.scopeLength() > 0
                ? "Scope " + draft.scopeLength() + "/9 • hold right-click to zoom"
                : "Side view • draw the grip below the barrel";
            if (notice.isEmpty() && kind.melee()) hint = "Side view • draw the grip at the bottom";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.DISGUISE)
                hint = draft.playerSkinName().isEmpty() && !draft.requestsPlayerSkin()
                    ? "Paint what you want to look like" : "Match a skin with Hide as player <username>";
            if (notice.isEmpty() && sigil != null) hint = sigil.effects().isEmpty()
                ? "Sigil • paint a patch of spell color"
                : "Aim at ground • " + sigil.description();
            if (notice.isEmpty() && kind == BrushDrawing.Kind.MIRROR_PORTAL) hint = "Aim at dry ground • place an upright portal";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.BRIDGE) hint = "Face a gap with a level landing";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.STAIRS) hint = "Face the ledge from open ground";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.JETPACK) hint = "Back view • draw the top at the top";
            if (notice.isEmpty() && kind.headwear()) hint = "Front view • draw it as seen from ahead";
            if (notice.isEmpty() && kind.footwear()) hint = "Side view • ankle at top, exhaust below the sole";
            if (notice.isEmpty() && kind == BrushDrawing.Kind.FIGHTER && !draft.snakeProfile())
                hint = "Leave blank space between separate fighters";
            if (notice.isEmpty() && px >= 0 && py >= 0 && px < swatch * 7 && py < swatch * 3) {
                int hover = 1 + px / swatch + 7 * (py / swatch);
                if (hover < BrushDrawing.colors(tier)) {
                    var spell = sigil == null ? null : com.sibcraft.creeperborn.BrushSigilInk.Color.of(hover);
                    hint = BrushDrawing.PALETTE_NAMES[hover] + (spell == null ? "" : " • " + spell.label);
                }
            }
            gui.text(font, font.plainSubstrByWidth(hint, rightEdge - left - 68), left + 68, top + side + 9, MUTED);
            save.active = !waiting && draft.valid(tier);
            super.extractRenderState(gui);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (inside(event.x(), event.y()) && (event.button() == PRIMARY_MOUSE_BUTTON || event.button() == SECONDARY_MOUSE_BUTTON)) {
                if (undo.size() >= 32) undo.removeLast();
                undo.push(painting.clone());
                drawing = true;
                erasing = event.button() == SECONDARY_MOUSE_BUTTON;
                lastX = lastY = -1;
                mark(event.x(), event.y());
                return true;
            }
            if (super.mouseClicked(event, doubleClick)) return true;
            int dx = (int)event.x() - right, dy = (int)event.y() - paletteY;
            if (dx >= 0 && dx < swatch * 7 && dy >= 0 && dy < swatch * 3 && event.button() == PRIMARY_MOUSE_BUTTON) {
                int pick = 1 + dx / swatch + 7 * (dy / swatch);
                if (pick < BrushDrawing.colors(tier)) {
                    color = pick;
                    return true;
                }
            }
            return false;
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (!drawing) return super.mouseDragged(event, dx, dy);
            if (inside(event.x(), event.y())) mark(event.x(), event.y());
            else lastX = lastY = -1;
            return true;
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            if (!drawing) return super.mouseReleased(event);
            drawing = false;
            return true;
        }

        private boolean inside(double x, double y) { return x >= left && x < left + side && y >= top && y < top + side; }

        private void mark(double mouseX, double mouseY) {
            int x = ((int)mouseX - left) / cell, y = ((int)mouseY - top) / cell;
            if (lastX < 0) { lastX = x; lastY = y; }
            int steps = Math.max(1, Math.max(Math.abs(x - lastX), Math.abs(y - lastY)));
            for (int step = 0; step <= steps; step++) {
                int px = lastX + (int)Math.round((x - lastX) * step / (double)steps);
                int py = lastY + (int)Math.round((y - lastY) * step / (double)steps);
                for (int yy = Math.max(0, py - radius); yy <= Math.min(BrushDrawing.SIZE - 1, py + radius); yy++)
                    for (int xx = Math.max(0, px - radius); xx <= Math.min(BrushDrawing.SIZE - 1, px + radius); xx++)
                        painting[yy * BrushDrawing.SIZE + xx] = (byte)(erasing ? 0 : color);
            }
            lastX = x;
            lastY = y;
        }
    }

    private static final class Wheel extends BrushScreen {
        private int selected, confirmDelete = -1;
        private int cx, cy, orbitX, orbitY;
        private final Button[] slots = new Button[4];
        private Button edit, delete;
        private MoveThumbnail[] thumbnails;

        Wheel(BrushNetwork.View view) { super("Brush Brush Sketchbook", view); }

        private final class MoveThumbnail extends net.minecraft.client.gui.components.AbstractWidget {
            private final int index;
            MoveThumbnail(int index, int x, int y, int w, int h) {
                super(x, y, w, h, Component.literal("Drawing " + (index + 1)));
                this.index = index;
            }
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                int x = getX(), y = getY();
                boolean filled = index < book.drawings().size() && index < BrushDrawing.capacity(tier);
                gui.fill(x, y, x + width, y + height, index == selected && filled ? 0xED846551 : 0xC826213B);
                if (filled) {
                    BrushDrawing d = book.drawings().get(index);
                    gui.fill(x + 2, y + 2, x + 26, y + 26, PAPER);
                    pixels(gui, d.pixels(), x + 2, y + 2, 1);
                    gui.text(font, font.plainSubstrByWidth(d.name(), width - 30), x + 28, y + 10, CREAM);
                } else {
                    gui.text(font, index < BrushDrawing.capacity(tier) ? "Empty" : "Locked", x + 7, y + 10, MUTED);
                }
            }
            @Override public void onClick(MouseButtonEvent event, boolean doubleClick) {
                if (!waiting && index < book.drawings().size() && index < BrushDrawing.capacity(tier)) {
                    selected = index;
                    confirmDelete = -1;
                }
            }
            @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput out) {
                defaultButtonNarrationText(out);
            }
        }

        @Override protected void init() {
            cx = width / 2;
            cy = height / 2;
            orbitX = Math.min(142, cx - 44);
            orbitY = Math.max(47, Math.min(84, cy - 37));
            int cardWidth = Math.min(84, Math.max(62, width / 5));
            thumbnails = new MoveThumbnail[8];
            for (int i = 0; i < thumbnails.length; i++) {
                double angle = i * Math.PI / 4 - Math.PI / 2;
                int x = cx + (int)Math.round(Math.cos(angle) * orbitX) - cardWidth / 2;
                int y = cy + (int)Math.round(Math.sin(angle) * orbitY) - 14;
                thumbnails[i] = addRenderableWidget(new MoveThumbnail(i, x, y, cardWidth, 28));
            }
            for (int i = 0; i < slots.length; i++) {
                int slot = i;
                slots[i] = button(BrushBook.KEYS.get(i), cx - 66 + (i % 2) * 67, cy - 18 + (i / 2) * 20, 65, () -> equip(slot));
            }
            edit = button("Edit", cx - 66, cy + 24, 58, () ->
                minecraft.gui.setScreen(new Canvas(new BrushNetwork.View(1, tier, book, ""), selected)));
            delete = button("Delete", cx - 4, cy + 24, 70, this::deleteSelected);
            button("Close", width - 50, 5, 44, this::onClose);
        }

        private void deleteSelected() {
            if (waiting || selected >= book.drawings().size() || !ClientPlayNetworking.canSend(BrushNetwork.Delete.TYPE)) return;
            if (confirmDelete != selected) {
                confirmDelete = selected;
                return;
            }
            confirmDelete = -1;
            waiting = true;
            notice = "Deleting…";
            ClientPlayNetworking.send(new BrushNetwork.Delete(book.revision(), selected));
        }

        private void equip(int slot) {
            if (waiting || selected >= book.drawings().size() || !ClientPlayNetworking.canSend(BrushNetwork.Equip.TYPE)) return;
            waiting = true;
            notice = "Equipping…";
            ClientPlayNetworking.send(new BrushNetwork.Equip(book.revision(), slot, selected));
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            int count = Math.min(BrushDrawing.capacity(tier), book.drawings().size());
            if (count == 0 || vertical == 0) return false;
            selected = Math.floorMod(selected + (vertical > 0 ? -1 : 1), count);
            confirmDelete = -1;
            return true;
        }

        @Override public void extractRenderState(GuiGraphicsExtractor gui) {
            gui.fill(0, 0, width, height, 0x43150E25);
            center(gui, "Sketchbook  •  " + book.drawings().size() + "/" + BrushDrawing.capacity(tier), cx, 8, GOLD);
            for (int y = -orbitY; y <= orbitY; y++) {
                double edge = orbitX * Math.sqrt(Math.max(0, 1 - y * y / (double)(orbitY * orbitY)));
                int span = (int)edge;
                gui.fill(cx - span, cy + y, cx + span + 1, cy + y + 1, 0x8C312640);
            }
            selected = Math.clamp(selected, 0, Math.max(0, book.drawings().size() - 1));
            boolean hasDrawing = selected < book.drawings().size() && selected < BrushDrawing.capacity(tier);
            center(gui, hasDrawing ? font.plainSubstrByWidth(book.drawings().get(selected).name(), 130) : "Tap Z to paint", cx, cy - 31, CREAM);
            for (int i = 0; i < slots.length; i++) {
                int index = book.slots().get(i);
                String label = BrushBook.KEYS.get(i) + " · " + (index >= 0 ? book.drawings().get(index).name() : "Empty");
                slots[i].setMessage(Component.literal(font.plainSubstrByWidth(label, 59)));
                slots[i].active = hasDrawing && !waiting;
            }
            edit.active = hasDrawing && !waiting;
            delete.active = hasDrawing && !waiting;
            delete.setMessage(Component.literal(confirmDelete == selected ? "Confirm" : "Delete"));
            String message = confirmDelete == selected ? "Delete this saved drawing and clear its summon slots?"
                : notice.isEmpty() ? "Select a painting, then choose a summon key." : notice;
            center(gui, message, cx, height - 14, MUTED);
            super.extractRenderState(gui);
        }
    }
}
