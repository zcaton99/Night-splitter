package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushPowers;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class BrushArrowMirrorMixin {
    @Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
    private void creeperborn$bounceOffMirror(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
        if (!(hit instanceof EntityHitResult entityHit)) return;
        var projectile = (Projectile)(Object)this;
        if (projectile.entityTags().contains("cb_brush_reflected")) return;
        var wearer = BrushPowers.reflectArrow(projectile, entityHit.getEntity());
        if (wearer == null) return;

        projectile.addTag("cb_brush_reflected");
        projectile.deflect(ProjectileDeflection.REVERSE, wearer, EntityReference.of(wearer), true, 1);
        cir.setReturnValue(ProjectileDeflection.REVERSE);
    }
}
