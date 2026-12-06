package com.sibcraft.creeperborn.mixin;

public interface WildFormData {
    boolean creeperborn$wildKey(net.minecraft.network.syncher.EntityDataAccessor<?> key);
    int creeperborn$wildFlags();
    void creeperborn$wildFlags(int flags);
}
