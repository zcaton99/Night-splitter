package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushDisguiseData;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class BrushDisguiseSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void creeperborn$paintedSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        String copy = ((BrushDisguiseData)this).creeperborn$brushSkin();
        var connection = Minecraft.getInstance().getConnection();
        if (copy.isEmpty() || connection == null) return;
        var info = connection.getPlayerInfo(UUID.fromString(copy));
        if (info == null) return;
        var skin = info.getSkin();
        var original = cir.getReturnValue();
        cir.setReturnValue(new PlayerSkin(skin.body(), original.cape(), original.elytra(), skin.model(), skin.secure()));
    }
}
