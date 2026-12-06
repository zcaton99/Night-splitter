package com.sibcraft.creeperborn.client;

import java.util.HashMap;
import java.util.Map;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.EarthLiftPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Quaternionf;

public final class EarthLiftVisuals {
    private record Cast(long start, boolean throwing) {}
    private record Pose(float lift, float reach, float weight) {}
    private static final Map<Integer, Cast> casts = new HashMap<>();

    private EarthLiftVisuals() {}

    public static void start(EarthLiftPayload message, Minecraft client) {
        if (client.level != null) casts.put(message.entityId(), new Cast(client.level.getGameTime(), message.throwing()));
    }

    public static void tick(Minecraft client) {
        if (client.level == null) casts.clear();
        else casts.values().removeIf(cast -> client.level.getGameTime() - cast.start() >= 17);
    }

    private static float ease(float fraction) {
        float t = Math.clamp(fraction, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Pose sample(int entity, float partial) {
        var level = Minecraft.getInstance().level;
        Cast cast = casts.get(entity);
        if (level == null || cast == null) return null;
        float age = level.getGameTime() - cast.start() + partial;
        if (age < 0 || age >= 17) return null;
        float throwReach = cast.throwing() ? ease((age - 8) / 2) : 0;
        return new Pose(ease(age / 8) * (1 - .52f * throwReach), throwReach, 1 - ease((age - 10) / 7));
    }

    public static void pose(PlayerModel model, AvatarRenderState state) {
        Pose pose = sample(state.id, state.ageInTicks % 1);
        if (pose == null) return;
        for (boolean left : new boolean[]{true, false}) {
            var arm = left ? model.leftArm : model.rightArm;
            float blend = pose.weight();
            arm.xRot += (-.35f - 2.25f * pose.lift() - .32f * pose.reach() - arm.xRot) * blend;
            arm.yRot += ((left ? -.15f : .15f) - arm.yRot) * blend;
            arm.zRot += ((left ? -.17f : .17f) - arm.zRot) * blend;
            (left ? model.leftSleeve : model.rightSleeve).loadPose(arm.storePose());
        }
    }

    public static boolean hands(int entity, float partial, PoseStack poses, SubmitNodeCollector nodes) {
        Pose pose = sample(entity, partial);
        var player = Minecraft.getInstance().player;
        if (pose == null || player == null || player.isInvisible()) return false;
        var skin = player.getSkin();
        boolean slim = skin.model().getSerializedName().equals("slim");
        for (boolean left : new boolean[]{true, false}) {
            int side = left ? -1 : 1;
            var sleeve = left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;
            poses.pushPose();
            poses.translate(side * (.48 - .12 * pose.reach()),
                -.83 + (.73 * pose.lift() + .21 * pose.reach()) * pose.weight(),
                -.68 - .17 * pose.reach() * pose.weight());
            poses.rotate(new Quaternionf().rotationXYZ(-(.7f + pose.lift()) * pose.weight(), 0, side * .16f));
            PunchRenderer.submit(new PunchRenderer.SkinData(skin.body().texturePath(), left, false, slim,
                player.isModelPartShown(sleeve)), poses, nodes, 0xF000F0);
            poses.popPose();
        }
        return true;
    }
}
