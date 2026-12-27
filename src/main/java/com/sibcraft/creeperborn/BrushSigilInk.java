package com.sibcraft.creeperborn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The same palette rules drive the sketchbook preview and server spell. */
public record BrushSigilInk(List<Color> effects, boolean trap, boolean rainbow) {
    public enum Color {
        FIRE("Fire", 3), SLOW("Slow", 6), POISON("Poison", 8), SHOCK("Shock", 4), BIND("Bind", 9);

        public final String label;
        public final int swatch;

        Color(String label, int swatch) {
            this.label = label;
            this.swatch = swatch;
        }

        public static Color of(int ink) {
            return switch (ink) {
                case 3, 10, 12, 17 -> FIRE;
                case 5, 6, 16 -> SLOW;
                case 8, 14 -> POISON;
                case 4, 18 -> SHOCK;
                case 9, 15 -> BIND;
                default -> null;
            };
        }
    }

    public static BrushSigilInk read(BrushDrawing drawing, int tier) {
        int occupied = 0;
        int[] counts = new int[Color.values().length];
        for (byte ink : drawing.pixels()) {
            if (ink <= 0) continue;
            occupied++;
            Color color = Color.of(ink);
            if (color != null && ink < BrushDrawing.colors(tier)) counts[color.ordinal()]++;
        }
        int minimum = Math.max(3, (occupied + 15) / 16);
        var prominent = new ArrayList<Color>();
        for (Color color : Color.values()) if (counts[color.ordinal()] >= minimum) prominent.add(color);
        prominent.sort(Comparator.comparingInt((Color color) -> counts[color.ordinal()]).reversed());
        boolean trap = tier >= 2 && prominent.size() >= 3 && drawing.detail() >= 4;
        boolean rainbow = tier >= 3 && trap && prominent.size() == Color.values().length;
        if (!rainbow && prominent.size() > 2) prominent.subList(2, prominent.size()).clear();
        return new BrushSigilInk(List.copyOf(prominent), trap, rainbow);
    }

    public boolean binds() {
        return trap || effects.contains(Color.BIND);
    }

    public String label() {
        if (rainbow) return "Rainbow binding trap";
        if (trap) return "Binding trap";
        return "Painted sigil";
    }

    public String description() {
        String list = effects.stream().map(color -> color.label).collect(java.util.stream.Collectors.joining(" + "));
        return trap && !effects.contains(Color.BIND) ? list + " + Bind" : list;
    }
}
