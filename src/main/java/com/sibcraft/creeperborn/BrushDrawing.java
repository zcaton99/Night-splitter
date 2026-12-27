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
        LADDER("Climbable ladder"), STAIRS("Walkable stairs"), BRIDGE("Walkable bridge"), BOARD("Water ride"),
        BOOST_BOARD("Fast water ride"), FLIGHT("Flying ride"), JETPACK("Worn jetpack"), FIGHTER("Paint fighter"),
        TANK("Rolling ink tank"), SHIELD("Protective shield"), MIRROR("Reflecting mirror"), DISGUISE("Painted disguise"),
        WALL("Solid wall"), FENCE("Solid fence"),
        HAT("Worn hat"), FLYING_HAT("Flying hat"), MASK("Worn mask"), SCUBA("Scuba mask"),
        SHOES("Worn shoes"), FLYING_SHOES("Flying shoes"),
        BLASTER("Held laser"), GUN("Held ink pistol"), SHOTGUN("Held ink shotgun"), ASSAULT("Held assault rifle"),
        SNIPER("Held sniper rifle"), LAUNCHER("Held rocket launcher"), SWORD("Held sword"), SPEAR("Held spear"), KNIFE("Held knife"), TRAMPOLINE("Bouncing trampoline"),
        SCULPTURE("Living sculpture"), SIGIL("Painted sigil"), MIRROR_PORTAL("Mirror portal");

        public boolean hat() { return this == HAT || this == FLYING_HAT; }
        public boolean headwear() { return hat() || this == MASK || this == SCUBA; }
        public boolean footwear() { return this == SHOES || this == FLYING_SHOES; }
        public boolean barrier() { return this == WALL || this == FENCE; }
        public boolean held() { return ranged() || melee(); }
        public boolean melee() { return this == SWORD || this == KNIFE || this == SPEAR; }
        public boolean shield() { return this == SHIELD || this == MIRROR; }
        public boolean ranged() { return this == BLASTER || this == GUN || this == SHOTGUN || this == ASSAULT || this == SNIPER || this == LAUNCHER; }
        public double shotRange(int tier) {
            return switch (this) {
                case SHOTGUN -> 12 + 2 * tier;
                case ASSAULT -> 34 + 6 * tier;
                case SNIPER -> 52 + 12 * tier;
                case LAUNCHER -> 24 + 6 * tier;
                default -> 24 + 4 * tier;
            };
        }
        public double shotSpeed() {
            return switch (this) {
                case ASSAULT -> 4;
                case SNIPER -> 8;
                case LAUNCHER -> 1.6;
                default -> 2.65;
            };
        }
        public boolean structure() { return this == BRIDGE || this == STAIRS; }
        public boolean waterRide() { return this == BOARD || this == BOOST_BOARD; }
        public boolean flight() { return this == FLIGHT || this == JETPACK || this == FLYING_HAT || this == FLYING_SHOES; }
        public boolean horizontal() { return waterRide() || this == FLIGHT || this == TRAMPOLINE || this == SIGIL || structure() || footwear(); }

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
        public double centerX() { return (minX + maxX) / 2.0; }
        public double centerY() { return (minY + maxY) / 2.0; }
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
        Kind kind = kind();
        if (kind == Kind.SNIPER || kind == Kind.LAUNCHER) return false;
        return kind == Kind.ASSAULT || any(words, "auto", "automatic", "fullauto", "fullyautomatic");
    }

    public boolean laserShot() {
        return kind() != Kind.LAUNCHER && kind() != Kind.SHOTGUN && words().contains("laser");
    }

    public int scopeLength() {
        Kind type = kind();
        if (type != Kind.SNIPER && type != Kind.ASSAULT) return 0;
        boolean namedScope = words().contains("scope") || words().contains("scoped");
        Bounds ink = bounds();
        int longest = 0;
        for (int y = ink.minY(); y <= ink.centerY(); y++) {
            for (int x = ink.minX(); x + 2 <= ink.maxX(); x++) {
                int row = y * SIZE;
                if (!scopeCap(pixels[row + x])) continue;
                int purple = pixels[row + x + 1];
                if (purple == 0 || scopeCap(purple) || !namedScope && purple != 9 && purple != 15) continue;
                int end = x + 2;
                while (end <= ink.maxX() && pixels[row + end] == purple) end++;
                if (end <= ink.maxX() && scopeCap(pixels[row + end])) longest = Math.max(longest, end - x + 1);
            }
        }
        return Math.min(9, longest);
    }

    private static boolean scopeCap(int color) { return color == 2 || color == 11; }

    public boolean snakeProfile() {
        return any(words(), "snake", "snakes", "serpent", "serpents", "viper", "vipers", "cobra", "cobras");
    }

    private static boolean guardWords(Set<String> words) {
        return any(words, "guard", "guards", "guarding", "guardian", "guardians", "protect", "protecting",
            "protective", "defend", "defender", "defending");
    }

    public boolean guarding() {
        return guardWords(words());
    }

    private static final java.util.regex.Pattern EXPLICIT_PLAYER = java.util.regex.Pattern.compile(
        "(?i)^(?:hide|disguise|costume)\\s+(?:as\\s+)?player(?:\\s+(.*))?$");
    private static final java.util.regex.Pattern SHORT_DISGUISE = java.util.regex.Pattern.compile(
        "(?i)^(?:hide|disguise|costume)\\s+(?:as\\s+)?([a-z0-9_]{1,16})$");
    private static final java.util.regex.Pattern USERNAME = java.util.regex.Pattern.compile("[a-zA-Z0-9_]{1,16}");
    private static final Set<String> NATURE_DISGUISES = Set.of(
        "tree", "stone", "water", "leaf", "leaves", "rock", "bush", "grass", "log", "flower", "sand", "dirt", "mud",
        "wood", "moss", "vine", "snow", "ice", "cloud", "lava", "cactus", "mushroom", "coral", "bamboo", "reed");

    public boolean requestsPlayerSkin() {
        return EXPLICIT_PLAYER.matcher(name.strip()).matches();
    }

    public String playerSkinName() {
        String cue = name.strip();
        var explicit = EXPLICIT_PLAYER.matcher(cue);
        if (explicit.matches()) {
            String username = explicit.group(1);
            return username != null && USERNAME.matcher(username).matches() ? username : "";
        }
        var shortForm = SHORT_DISGUISE.matcher(cue);
        if (!shortForm.matches()) return "";
        String username = shortForm.group(1);
        return NATURE_DISGUISES.contains(username.toLowerCase(Locale.ROOT)) ? "" : username;
    }

    public double meleeReach() {
        Bounds ink = bounds();
        double drawnLength = Math.max(ink.width(), ink.height()) / (double)SIZE;
        return switch (kind()) {
            case KNIFE -> 2.35 + .55 * drawnLength;
            case SWORD -> 3.35 + .85 * drawnLength;
            case SPEAR -> 4.65 + 1.35 * drawnLength;
            default -> 0;
        };
    }

    public Kind kind() {
        Set<String> words = words();
        if (words.contains("mirror") && words.contains("portal")) return Kind.MIRROR_PORTAL;
        if (any(words, "sigil", "rune") || words.contains("spell") && words.contains("sign")) return Kind.SIGIL;
        if (any(words, "hide", "disguise", "costume")) return Kind.DISGUISE;
        boolean mask = any(words, "mask", "facemask", "goggles", "visor");
        if (any(words, "scuba", "snorkel") || mask && (any(words, "diving", "dive", "underwater")
                || words.contains("water") && words.contains("breathing"))) return Kind.SCUBA;
        if (mask) return Kind.MASK;
        boolean fly = any(words, "flying", "fly", "hover", "flight", "airborne");
        if (any(words, "hat", "cap", "helmet", "crown", "beanie")) return fly ? Kind.FLYING_HAT : Kind.HAT;
        if (any(words, "shoe", "shoes", "boot", "boots", "sneaker", "sneakers"))
            return fly ? Kind.FLYING_SHOES : Kind.SHOES;
        if (words.contains("ladder")) return Kind.LADDER;
        if (any(words, "bridge", "footbridge", "walkway")) return Kind.BRIDGE;
        if (any(words, "stairs", "staircase", "steps")) return Kind.STAIRS;
        if (any(words, "trampoline", "bounce", "springboard")) return Kind.TRAMPOLINE;
        if (words.contains("mirror") || words.contains("shield") && any(words, "reflecting", "reflective", "reflect")) return Kind.MIRROR;
        if (words.contains("shield")) return Kind.SHIELD;
        if (words.contains("fence")) return Kind.FENCE;
        if (any(words, "wall", "barrier", "barricade")) return Kind.WALL;
        if (words.contains("tank")) return Kind.TANK;
        if (words.contains("jetpack") || words.contains("jet") && words.contains("pack")) return Kind.JETPACK;
        if (any(words, "airplane", "plane", "glider", "jet")) return Kind.FLIGHT;
        if (any(words, "surfboard", "board", "raft", "boat")) {
            if (fly) return Kind.FLIGHT;
            if (any(words, "fast", "fan", "rocket", "rockets", "boost", "boosted")) return Kind.BOOST_BOARD;
            return Kind.BOARD;
        }
        if (any(words, "spear", "lance", "pike", "trident", "javelin")) return Kind.SPEAR;
        if (any(words, "knife", "dagger", "shiv")) return Kind.KNIFE;
        if (any(words, "sword", "blade", "katana", "sabre", "saber")) return Kind.SWORD;
        if (any(words, "launcher", "bazooka", "rpg")) return Kind.LAUNCHER;
        if (words.contains("shotgun") || words.contains("shot") && words.contains("gun")) return Kind.SHOTGUN;
        if (any(words, "sniper", "marksman")) return Kind.SNIPER;
        if (any(words, "assault", "carbine", "rifle", "ar")) return Kind.ASSAULT;
        if (words.contains("laser")) return Kind.BLASTER;
        if (any(words, "gun", "blaster", "pistol", "rifle")) return Kind.GUN;
        if (guardWords(words) || any(words, "fighter", "fighters", "fight", "fights", "fighting", "attack", "attacker", "attacks", "attacking",
                "combat", "companion")) return Kind.FIGHTER;
        if (fly || words.contains("magic") && any(words, "rug", "carpet", "mat")) return Kind.FLIGHT;
        return Kind.SCULPTURE;
    }

    public static final int MAX_FIGHTERS = 12;

    public java.util.List<BrushDrawing> fighterPieces() {
        return kind() == Kind.FIGHTER ? separatedPieces(MAX_FIGHTERS, false) : java.util.List.of(this);
    }

    public java.util.List<BrushDrawing> shoePieces() {
        var pieces = separatedPieces(2, true).stream()
            .sorted(java.util.Comparator.comparingDouble(p -> p.bounds().centerX())).toList();
        if (pieces.size() == 2 && pieces.getFirst().bounds().maxX() < pieces.getLast().bounds().minX()) return pieces;
        // Two boot cuffs can be separate even when the toes or exhaust join lower in the sketch.
        Bounds ink = bounds();
        int cuffEnd = ink.minY + Math.max(1, ink.height() / 3) - 1;
        int left = ink.maxX, right = ink.minX;
        for (int y = ink.minY; y <= cuffEnd; y++) for (int x = ink.minX; x <= ink.maxX; x++) {
            if (pixels[y * SIZE + x] == 0) continue;
            left = Math.min(left, x);
            right = Math.max(right, x);
        }
        int seam = (int)Math.floor(ink.centerX());
        if (seam - left < 2 || right - seam < 3) return java.util.List.of(this, this);
        for (int y = ink.minY; y <= cuffEnd; y++) {
            if (pixels[y * SIZE + seam] != 0 || pixels[y * SIZE + seam + 1] != 0)
                return java.util.List.of(this, this);
        }
        byte[] leftShoe = new byte[PIXELS], rightShoe = new byte[PIXELS];
        for (int i = 0; i < PIXELS; i++) (i % SIZE <= seam ? leftShoe : rightShoe)[i] = pixels[i];
        return java.util.List.of(new BrushDrawing(name, leftShoe), new BrushDrawing(name, rightShoe));
    }

    private java.util.List<BrushDrawing> separatedPieces(int limit, boolean keepExtraInk) {
        var components = new java.util.ArrayList<java.util.List<Integer>>();
        boolean[] seen = new boolean[PIXELS];
        for (int start = 0; start < PIXELS; start++) {
            if (pixels[start] == 0 || seen[start]) continue;
            var group = new java.util.ArrayList<Integer>();
            group.add(start);
            seen[start] = true;
            for (int i = 0; i < group.size(); i++) {
                int at = group.get(i), x = at % SIZE, y = at / SIZE;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int col = x + dx, row = y + dy;
                    if (col < 0 || col >= SIZE || row < 0 || row >= SIZE) continue;
                    int next = row * SIZE + col;
                    if (pixels[next] != 0 && !seen[next]) {
                        seen[next] = true;
                        group.add(next);
                    }
                }
            }
            components.add(group);
        }
        var figures = components.stream().filter(group -> group.size() >= 4)
            .sorted(java.util.Comparator.<java.util.List<Integer>>comparingInt(java.util.List::size).reversed())
            .limit(limit).toList();
        if (figures.size() < 2) return java.util.List.of(this);
        var separated = new java.util.ArrayList<BrushDrawing>();
        for (var figure : figures) {
            byte[] ink = new byte[PIXELS];
            for (int at : figure) ink[at] = pixels[at];
            separated.add(new BrushDrawing(name, ink));
        }
        // Detached marks, like eyes, stay with the nearest full figure.
        for (var group : components) {
            if (figures.contains(group) || !keepExtraInk && group.size() >= 4) continue;
            int nearest = 0, distance = Integer.MAX_VALUE;
            for (int k = 0; k < figures.size(); k++) {
                for (int a : group) for (int b : figures.get(k)) {
                    int dx = a % SIZE - b % SIZE, dy = a / SIZE - b / SIZE;
                    int d = dx * dx + dy * dy;
                    if (d < distance) { distance = d; nearest = k; }
                }
            }
            for (int at : group) separated.get(nearest).pixels[at] = pixels[at];
        }
        return java.util.List.copyOf(separated);
    }

    public record Grip(float x, float y) {}

    public Grip grip() {
        Bounds ink = bounds();
        int count = 0;
        float left = 0, height = 0;
        for (int y = (ink.minY + ink.maxY) / 2 + 1; y <= ink.maxY; y++) {
            for (int x = ink.minX; x <= ink.maxX; x++) {
                if (pixels[y * SIZE + x] == 0) continue;
                left += x - ink.centerX();
                height += ink.maxY - y + .5f;
                count++;
            }
        }
        return count == 0 ? new Grip(0, .5f) : new Grip(left / count, height / count);
    }

    public boolean muzzleLeft() {
        return grip().x() > 0;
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
