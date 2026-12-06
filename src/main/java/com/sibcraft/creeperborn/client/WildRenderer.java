package com.sibcraft.creeperborn.client;

import java.util.EnumMap;
import java.util.Map;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.WildForm;
import com.sibcraft.creeperborn.WildPowers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.animal.parrot.ParrotModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;

/** Render the vanilla animal around the player's tracked pose, with no spawned mob or AI. */
public final class WildRenderer {
    private static final Map<WildForm, LivingEntity> models = new EnumMap<>(WildForm.class);
    private static ClientLevel modelLevel;

    private WildRenderer() {}

    public static boolean submit(AvatarRenderState avatar, PoseStack poses, SubmitNodeCollector nodes, CameraRenderState camera) {
        var client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(avatar.id) instanceof Player player)) return false;
        int flags = WildPowers.flags(player);
        var state = extract(avatar, player, flags);
        if (state == null) return false;
        poses.pushPose();
        if ((flags & WildPowers.CLIMBING) != 0) {
            float yaw = (float)Math.toRadians(-state.bodyRot);
            poses.translate(0, .48, 0);
            poses.rotate(new Quaternionf().rotationY(yaw).rotateX(-(float)Math.PI / 2).rotateY(-yaw));
        } else if (WildForm.fromFlags(flags) == WildForm.TURTLE && (flags & WildPowers.ACTING) != 0) {
            poses.scale(1, .75f, 1);
        }
        client.getEntityRenderDispatcher().submit(state, camera, 0, 0, 0, poses, nodes);
        poses.popPose();
        return true;
    }

    public static LivingEntityRenderState extract(AvatarRenderState avatar, Player player, int flags) {
        WildForm form = WildForm.fromFlags(flags);
        var client = Minecraft.getInstance();
        if (form == null || client.level == null) return null;
        if (modelLevel != client.level) {
            models.clear();
            modelLevel = client.level;
        }
        LivingEntity model = models.computeIfAbsent(form, key -> {
            var animal = key.type.create(client.level, EntitySpawnReason.EVENT);
            return animal instanceof LivingEntity living ? living : null;
        });
        if (model == null) return null;
        // Vanilla item model extraction needs an entity ID even for this render-only animal.
        model.setId(player.getId());
        model.snapTo(avatar.x, avatar.y, avatar.z);
        var dispatcher = client.getEntityRenderDispatcher();
        var state = (LivingEntityRenderState) dispatcher.extractEntity(model, 0);
        state.bodyRot = avatar.bodyRot;
        state.yRot = avatar.yRot;
        state.xRot = avatar.xRot;
        state.ageInTicks = avatar.ageInTicks;
        state.lightCoords = avatar.lightCoords;
        state.distanceToCameraSq = avatar.distanceToCameraSq;
        state.walkAnimationPos = avatar.walkAnimationPos;
        state.walkAnimationSpeed = avatar.walkAnimationSpeed;
        state.isInWater = avatar.isInWater || (flags & WildPowers.IN_WATER) != 0;
        state.isInvisible = avatar.isInvisible;
        state.isInvisibleToPlayer = avatar.isInvisibleToPlayer;
        state.outlineColor = avatar.outlineColor;
        state.hasRedOverlay = avatar.hasRedOverlay;
        state.deathTime = avatar.deathTime;
        state.nameTag = avatar.nameTag;
        state.nameTagAttachment = avatar.nameTagAttachment == null ? null
            : new net.minecraft.world.phys.Vec3(0, form.dimensions().height() + .2, 0);
        state.scoreText = null;
        boolean acting = (flags & WildPowers.ACTING) != 0;
        boolean swimming = (flags & WildPowers.SWIMMING) != 0;
        boolean airborne = (flags & WildPowers.AIRBORNE) != 0;
        boolean climbing = (flags & WildPowers.CLIMBING) != 0;
        if (state instanceof WolfRenderState wolf) {
            wolf.isAngry = acting;
            wolf.tailAngle = acting ? .95f : 1.35f;
        } else if (state instanceof PolarBearRenderState bear) {
            bear.standScale = acting ? .8f : 0;
        } else if (state instanceof ParrotRenderState bird) {
            bird.pose = airborne ? ParrotModel.Pose.FLYING : ParrotModel.Pose.STANDING;
            bird.flapAngle = airborne ? .95f + .88f * (float)Math.sin(state.ageInTicks * 1.4) : 0;
        } else if (state instanceof DolphinRenderState dolphin) {
            dolphin.isMoving = state.isInWater && (swimming || avatar.walkAnimationSpeed > .02f || acting || player.getKnownMovement().lengthSqr() > .002);
        } else if (state instanceof TurtleRenderState turtle) {
            turtle.isOnLand = !state.isInWater;
            if (acting) state.walkAnimationSpeed = 0;
        }
        if (climbing) {
            // Vertical strides are absent from the vanilla humanoid's horizontal walk cycle.
            state.walkAnimationPos = state.ageInTicks * .75f;
            state.walkAnimationSpeed = .75f;
        } else if (state instanceof TurtleRenderState && state.isInWater && (swimming || player.getKnownMovement().lengthSqr() > .002) && !acting) {
            state.walkAnimationPos = state.ageInTicks * .55f;
            state.walkAnimationSpeed = Math.max(.35f, state.walkAnimationSpeed);
        }
        return state;
    }

    public static void clear() {
        models.clear();
        modelLevel = null;
    }
}
