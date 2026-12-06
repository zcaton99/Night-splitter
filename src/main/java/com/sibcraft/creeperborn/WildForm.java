package com.sibcraft.creeperborn;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;

public enum WildForm {
    WOLF("Wolf", EntityType.WOLF, .67f, false),
    BEAR("Polar Bear", EntityType.POLAR_BEAR, 1.18f, false),
    SPIDER("Spider", EntityType.SPIDER, .64f, false),
    PARROT("Parrot", EntityType.PARROT, .66f, false),
    DOLPHIN("Dolphin", EntityType.DOLPHIN, .48f, true),
    TURTLE("Turtle", EntityType.TURTLE, .36f, true);

    public final String title;
    public final EntityType<?> type;
    public final boolean aquatic;
    private final float eye;

    WildForm(String title, EntityType<?> type, float eye, boolean aquatic) {
        this.title = title;
        this.type = type;
        this.eye = eye;
        this.aquatic = aquatic;
    }

    public int code() { return ordinal() + 1; }
    public EntityDimensions dimensions() { return type.getDimensions().withEyeHeight(eye); }

    public static WildForm fromFlags(int flags) {
        int code = flags & 7;
        return code >= 1 && code <= 6 ? values()[code - 1] : null;
    }
}
