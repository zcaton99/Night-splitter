package com.sibcraft.creeperborn;

import io.netty.buffer.ByteBuf;
import java.util.Locale;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** A palette-indexed painting and the small set of effects its description can request. */
public record BrushDrawing(String name, byte[] pixels) {
    public static final int SIZE = 24;
    public static final int PIXELS = SIZE * SIZE;
    public static final int NAME_LENGTH = 40;
    public static final int[] COLORS = {
        0, 0x252336, 0xFFF3DC, 0xEE5860, 0xF4B645, 0x52BBC2, 0x4579D0,
        0x88614B, 0x4B9C66, 0x9A6CD4, 0xEB91BA, 0xB3C1CF, 0xFA803D,
        0x596775, 0xA9D446, 0x5960A5, 0x72DCD3, 0x963D4A, 0xFFD77C
    };
    public static final String[] PALETTE_NAMES = {
        "Eraser", "Ink", "Cream", "Coral", "Gold", "Teal", "Blue", "Brown", "Green", "Violet",
        "Pink", "Silver", "Orange", "Slate", "Lime", "Indigo", "Mint", "Wine", "Honey"
    };
    public static final StreamCodec<ByteBuf, BrushDrawing> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(NAME_LENGTH), BrushDrawing::name,
        ByteBufCodecs.byteArray(PIXELS), BrushDrawing::pixels, BrushDrawing::new);

    public enum Kind {
        LADDER("Climbable ladder"), STAIRS("Climbable stairs"), BOARD("Water ride"),
        BOOST_BOARD("Fast water ride"), FLIGHT("Flying ride"), FIGHTER("Paint fighter"),
        TANK("Rolling ink tank"), SHIELD("Protective shield"), DISGUISE("Painted disguise"),
        WALL("Solid wall"), FENCE("Solid fence"),
        BLASTER("Held laser"), SWORD("Held sword"), TRAMPOLINE("Bouncing trampoline"),
        SCULPTURE("Living sculpture");

        public boolean barrier() { return this == WALL || this == FENCE; }
        public boolean held() { return this == BLASTER || this == SWORD; }
        public boolean waterRide() { return this == BOARD || this == BOOST_BOARD; }
        public boolean horizontal() { return waterRide() || this == FLIGHT || this == TRAMPOLINE; }

        public final String label;
        Kind(String label) { this.label = label; }
    }

    public static int capacity(int tier) { return tier >= 3 ? 8 : tier == 2 ? 4 : 2; }
    public static int colors(int tier) { return tier >= 3 ? COLORS.length : tier == 2 ? 13 : 7; }

    public boolean valid(int tier) {
        if (name == null || pixels == null || name.isBlank() || name.length() > NAME_LENGTH
                || pixels.length != PIXELS || name.codePoints().anyMatch(Character::isISOControl)) return false;
        boolean ink = false;
        for (byte pixel : pixels) {
            if (pixel < 0 || pixel >= colors(tier)) return false;
            ink |= pixel != 0;
        }
        return ink;
    }

    public Bounds bounds() {
        int minX = SIZE, minY = SIZE, maxX = -1, maxY = -1;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            if (pixels[y * SIZE + x] == 0) continue;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        return maxX < 0 ? new Bounds(0, 0, 0, 0) : new Bounds(minX, minY, maxX, maxY);
    }

    public record Bounds(int minX, int minY, int maxX, int maxY) {
        public int width() { return maxX - minX + 1; }
        public int height() { return maxY - minY + 1; }
    }

    public enum Effect {
        NONE("", 0xF26EF4), FIRE("Fire", 0xFF741D), LIGHTNING("Lightning", 0xA6DFFF),
        POISON("Poison", 0x9BCC46), FROST("Frost", 0xA9F6FF), KNOCKBACK("Knockback", 0xE4DDD0);

        public final String label;
        public final int beamColor;

        Effect(String label, int beamColor) {
            this.label = label;
            this.beamColor = beamColor;
        }
    }

    private Set<String> words() {
        return new java.util.HashSet<>(java.util.Arrays.asList(name.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")));
    }

    public Effect effect() {
        var words = words();
        if (any(words, "lightning", "electric", "shock", "thunder")) return Effect.LIGHTNING;
        if (any(words, "fire", "flame", "flaming", "burning", "fiery")) return Effect.FIRE;
        if (any(words, "poison", "poisoned", "poisonous", "venom", "venomous", "toxic")) return Effect.POISON;
        if (any(words, "frost", "ice", "icy", "freezing", "frozen")) return Effect.FROST;
        if (any(words, "knockback", "shockwave", "push", "repel")) return Effect.KNOCKBACK;
        return Effect.NONE;
    }

    private static boolean any(Set<String> words, String... options) {
        for (String option : options) if (words.contains(option)) return true;
        return false;
    }

    public boolean automatic() {
        var words = words();
        if (any(words, "semi", "semiauto", "semiautomatic", "single", "singlefire")) return false;
        return any(words, "auto", "automatic", "fullauto", "fullyautomatic");
    }

    public boolean snakeProfile() {
        return any(words(), "snake", "serpent", "viper", "cobra");
    }

    public Kind kind() {
        Set<String> words = words();
        if (any(words, "disguise", "costume", "mask")) return Kind.DISGUISE;
        if (words.contains("ladder")) return Kind.LADDER;
        if (any(words, "stairs", "staircase", "steps")) return Kind.STAIRS;
        if (any(words, "trampoline", "bounce", "springboard")) return Kind.TRAMPOLINE;
        if (words.contains("shield")) return Kind.SHIELD;
        if (words.contains("fence")) return Kind.FENCE;
        if (any(words, "wall", "barrier", "barricade")) return Kind.WALL;
        if (words.contains("tank")) return Kind.TANK;
        if (any(words, "airplane", "plane", "glider", "jet")) return Kind.FLIGHT;
        if (any(words, "surfboard", "board", "raft", "boat")) {
            if (any(words, "flying", "fly", "hover", "flight", "airborne")) return Kind.FLIGHT;
            if (any(words, "fast", "fan", "rocket", "rockets", "boost", "boosted")) return Kind.BOOST_BOARD;
            return Kind.BOARD;
        }
        if (any(words, "sword", "blade", "katana")) return Kind.SWORD;
        if (any(words, "laser", "blaster", "gun")) return Kind.BLASTER;
        if (any(words, "fighter", "fighters", "fight", "fights", "fighting", "attack", "attacker", "attacks", "attacking",
                "combat", "companion", "guard", "guardian")) return Kind.FIGHTER;
        if (any(words, "flying", "fly", "hover", "flight", "airborne")
                || words.contains("magic") && any(words, "rug", "carpet", "mat")) return Kind.FLIGHT;
        return Kind.SCULPTURE;
    }

    /** Board diagrams face the top of the canvas. A separate color at the tail represents propulsion. */
    boolean accentInLowerHalf() {
        Bounds bounds = bounds();
        int[] top = new int[COLORS.length], tail = new int[COLORS.length];
        int middle = (bounds.minY + bounds.maxY) / 2;
        for (int y = bounds.minY; y <= bounds.maxY; y++) for (int x = bounds.minX; x <= bounds.maxX; x++) {
            int ink = pixels[y * SIZE + x];
            if (ink != 0) (y <= middle ? top : tail)[ink]++;
        }
        for (int ink = 1; ink < COLORS.length; ink++) if (top[ink] == 0 && tail[ink] >= 2) return true;
        return false;
    }

    public int detail() {
        Bounds b = bounds();
        int occupied = 0, palette = 0;
        for (byte pixel : pixels) if (pixel > 0) { occupied++; palette |= 1 << pixel; }
        int coverage = b.width() * b.height();
        int detail = Math.min(3, occupied / 22) + Math.min(2, Integer.bitCount(palette) - 1);
        if (b.width() >= 5 && b.height() >= 5 && occupied * 5 < coverage * 4) detail++;
        return Math.clamp(detail, 0, 6);
    }

    public int climbHeight(int tier) {
        Bounds b = bounds();
        int rungs = 0;
        boolean lastRung = false;
        int middle = (b.minX + b.maxX) / 2;
        for (int y = b.minY; y <= b.maxY; y++) {
            boolean rung = pixels[y * SIZE + middle] != 0;
            if (rung && !lastRung) rungs++;
            lastRung = rung;
        }
        return Math.min(4 + 3 * tier, 3 + b.height() / 5 + rungs);
    }
}
