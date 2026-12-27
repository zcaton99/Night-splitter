package com.sibcraft.creeperborn.client;

import com.sibcraft.creeperborn.MirrorPortalNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class MirrorPortalScreen extends Screen {
    private final MirrorPortalNetwork.Menu menu;
    private boolean teammates;
    private boolean confirmDelete;
    private EditBox name;
    private Button access, delete;
    private int left, top, panelWidth, panelHeight;

    private MirrorPortalScreen(MirrorPortalNetwork.Menu menu) {
        super(Component.literal(menu.edit() ? "Mirror Portal" : "Choose a mirror"));
        this.menu = menu;
        teammates = menu.teammates();
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MirrorPortalNetwork.Menu.TYPE, (menu, context) -> {
            var client = context.client();
            if (client.gui.screen() == null) client.gui.setScreen(new MirrorPortalScreen(menu));
        });
    }

    @Override public boolean isPauseScreen() { return false; }

    private Button button(String text, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), button -> action.run())
            .bounds(x, y, w, 18).build());
    }

    @Override protected void init() {
        panelWidth = Math.min(width - 16, 250);
        panelHeight = menu.edit() ? 116 : 42 + menu.choices().size() * 19;
        left = (width - panelWidth) / 2;
        top = Math.max(2, (height - panelHeight) / 2);
        int x = left + 8, w = panelWidth - 16;
        if (menu.edit()) {
            String old = name == null ? menu.name() : name.getValue();
            name = new EditBox(font, x, top + 32, w, 18, Component.literal("Mirror name"));
            name.setMaxLength(40);
            name.setValue(old);
            addRenderableWidget(name);
            access = button(accessLabel(), x, top + 53, w, () -> {
                teammates = !teammates;
                access.setMessage(Component.literal(accessLabel()));
            });
            access.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Allow players on your scoreboard team to use this mirror.")));
            button("Save", x, top + 75, w / 2 - 2, () -> send(0, name.getValue()));
            delete = button(confirmDelete ? "Confirm delete" : "Delete mirror", x + w / 2 + 2, top + 75, w / 2 - 2, () -> {
                if (confirmDelete) send(1, "");
                else {
                    confirmDelete = true;
                    delete.setMessage(Component.literal("Confirm delete"));
                }
            });
            button("Close", x, top + 95, w, this::onClose);
        } else {
            int y = top + 18;
            for (var choice : menu.choices()) {
                String coords = "  •  " + choice.coordinates();
                String name = font.plainSubstrByWidth(choice.name(), Math.max(20, w - font.width(coords) - 10));
                button(name + coords, x, y, w, () -> send(2, choice.id()));
                y += 19;
            }
            button("Cancel", x, y, w, this::onClose);
        }
    }

    private String accessLabel() { return teammates ? "Access: teammates" : "Access: private"; }

    private void send(int operation, String value) {
        ClientPlayNetworking.send(new MirrorPortalNetwork.Action(menu.source(), operation, value, teammates));
        super.onClose();
    }

    @Override public void onClose() {
        if (ClientPlayNetworking.canSend(MirrorPortalNetwork.Action.TYPE))
            ClientPlayNetworking.send(new MirrorPortalNetwork.Action(menu.source(), 3, "", false));
        super.onClose();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor gui) {
        gui.fill(0, 0, width, height, 0x50302045);
        gui.fill(left, top, left + panelWidth, top + panelHeight, 0xF0232031);
        gui.text(font, getTitle(), left + 8, top + 5, 0xFFEED3FF);
        if (menu.edit()) {
            gui.text(font, menu.count() + "/" + menu.limit() + " mirrors placed", left + 8, top + 20, 0xFFE4CCB0);

        }
        super.extractRenderState(gui);
    }
}
