package com.sibcraft.creeperborn;

import io.netty.buffer.ByteBuf;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

public record BrushBook(int revision, List<BrushDrawing> drawings, List<Integer> slots) {
    public static final List<String> KEYS = List.of("X", "Hold X", "C", "Hold C");
    public static final BrushBook EMPTY = new BrushBook(0, List.of(), List.of(-1, -1, -1, -1));
    public static final StreamCodec<ByteBuf, BrushBook> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, BrushBook::revision,
        BrushDrawing.CODEC.apply(ByteBufCodecs.list(8)), BrushBook::drawings,
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(4)), BrushBook::slots, BrushBook::new);
    private record Ledger(Map<String, BrushBook> books) {}
    private static Ledger ledger = new Ledger(Map.of());
    private static Path path;

    static void load(MinecraftServer server) {
        path = server.getWorldPath(LevelResource.ROOT).resolve("creeperborn-sketchbooks.json");
        ledger = WorldJson.read(path, Ledger.class, new Ledger(Map.of()));
    }

    static void clear() { ledger = new Ledger(Map.of()); path = null; }

    static BrushBook get(Player player) {
        return ledger.books.getOrDefault(player.getUUID().toString(), EMPTY);
    }

    private static void replace(Player player, BrushBook book) {
        var updated = new HashMap<>(ledger.books);
        if (book == EMPTY) updated.remove(player.getUUID().toString());
        else updated.put(player.getUUID().toString(), book);
        var next = new Ledger(updated);
        WorldJson.write(path, next);
        ledger = next;
    }

    static void reset(Player player) {
        if (get(player) != EMPTY) replace(player, EMPTY);
    }

    static String save(Player player, int revision, int index, BrushDrawing drawing) {
        BrushBook current = get(player);
        int tier = BrushPowers.tier(player), capacity = BrushDrawing.capacity(tier);
        if (revision != current.revision) return "The sketchbook changed. Open it again.";
        if (!drawing.valid(tier)) return "Give your painting a name and use the colors in your palette.";
        if (index < -1 || index >= Math.min(capacity, current.drawings.size())) return "Choose a saved drawing to overwrite.";
        if (index == -1 && current.drawings.size() >= capacity) return "Sketchbook full. Hold Z and edit a saved drawing.";
        var drawings = new ArrayList<>(current.drawings);
        var slots = new ArrayList<>(current.slots);
        if (index == -1) {
            index = drawings.size();
            drawings.add(drawing);
            int empty = slots.indexOf(-1);
            if (empty >= 0) slots.set(empty, index);
        } else {
            drawings.set(index, drawing);
        }
        replace(player, new BrushBook(current.revision + 1, List.copyOf(drawings), List.copyOf(slots)));
        return "";
    }

    static String delete(Player player, int revision, int index) {
        BrushBook current = get(player);
        if (revision != current.revision) return "The sketchbook changed. Select the drawing again.";
        if (index < 0 || index >= current.drawings.size()) return "Choose a saved drawing to delete.";
        var drawings = new ArrayList<>(current.drawings);
        BrushDrawing removed = drawings.remove(index);
        var slots = current.slots.stream()
            .map(slot -> slot == index ? -1 : slot > index ? slot - 1 : slot).toList();
        replace(player, new BrushBook(current.revision + 1, List.copyOf(drawings), slots));
        BrushPowers.dismissDrawing(player, removed);
        return "";
    }

    static String equip(Player player, int revision, int slot, int drawing) {
        BrushBook current = get(player);
        if (revision != current.revision) return "The sketchbook changed. Open it again.";
        if (slot < 0 || slot >= KEYS.size() || drawing < -1 || drawing >= current.drawings.size()
                || drawing >= BrushDrawing.capacity(BrushPowers.tier(player))) return "Choose a drawing and a summon key.";
        var slots = new ArrayList<>(current.slots);
        slots.set(slot, drawing);
        replace(player, new BrushBook(current.revision + 1, current.drawings, List.copyOf(slots)));
        return "";
    }
}
