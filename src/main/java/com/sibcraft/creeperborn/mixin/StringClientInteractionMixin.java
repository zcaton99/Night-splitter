package com.sibcraft.creeperborn.mixin;
import com.sibcraft.creeperborn.client.StringVisuals;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(Minecraft.class)
public abstract class StringClientInteractionMixin {
    @Inject(method="startAttack",at=@At("HEAD"),cancellable=true)
    private void creeperborn$stringAttack(CallbackInfoReturnable<Boolean> cir){if(com.sibcraft.creeperborn.client.CreeperbornClient.tryFruitClick(Minecraft.getInstance())||com.sibcraft.creeperborn.client.LuffyControls.attack(Minecraft.getInstance())){cir.setReturnValue(false);return;}if(StringVisuals.controlling()){StringVisuals.attack();cir.setReturnValue(false);}}
    @Inject(method="continueAttack",at=@At("HEAD"),cancellable=true)
    private void creeperborn$stringBreak(boolean held,CallbackInfo ci){if(com.sibcraft.creeperborn.client.CreeperbornClient.continueBrushAttack(Minecraft.getInstance(),held)||com.sibcraft.creeperborn.client.LuffyControls.attack(Minecraft.getInstance())){ci.cancel();return;}if(StringVisuals.controlling()){if(held)StringVisuals.attack();ci.cancel();}}
    @Inject(method="startUseItem",at=@At("HEAD"),cancellable=true)
    private void creeperborn$stringUse(CallbackInfo ci){if(com.sibcraft.creeperborn.client.CreeperbornClient.brushScope(Minecraft.getInstance())>0||StringVisuals.controlling()||com.sibcraft.creeperborn.client.LuffyControls.use(Minecraft.getInstance()))ci.cancel();}
}
