package com.rdt.connectedfreedom.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.ItemDisplay.class)
public interface TugDisplayAccessor {
    @Invoker("setItemStack") void rdt$setItemStack(ItemStack stack);
    @Invoker("setItemTransform") void rdt$setItemTransform(ItemDisplayContext transform);
}
