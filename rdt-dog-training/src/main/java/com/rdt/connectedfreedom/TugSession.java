package com.rdt.connectedfreedom;

import com.rdt.connectedfreedom.mixin.TugDisplayAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class TugSession {
    private static final String TEASE = "tug_tease", FIGHT = "tug_fight", WIN = "tug_win", PAUSE = "tug_pause";
    private Vec3 lastToy;
    private int movement;
    private Display.ItemDisplay visual;

    static boolean holdingToy(ServerPlayer player) {
        return player.getMainHandItem().is(DogTraining.TOY) || player.getOffhandItem().is(DogTraining.TOY);
    }

    void tease(Learning learning) {
        movement = 0;
        lastToy = null;
        learning.mode = TEASE;
        learning.notice = "Tease: keep the toy low. Sweep it from side to side or take a small step back.";
    }

    boolean release(Learning learning) {
        if (!learning.mode.equals(PAUSE)) return false;
        tease(learning);
        return true;
    }

    void out(Learning learning) {
        if (learning.mode.equals(WIN)) {
            clear();
            learning.mode = PAUSE;
            learning.notice = "Out: your pup let go. Good keeps the pause. Say Yes to play again, or Done to settle.";
        } else {
            learning.notice = learning.mode.equals(PAUSE)
                ? "Your pup is waiting. Say Yes when you want to play again."
                : "Let your pup win and hold the toy first. Then ask for Out once.";
        }
    }

    void clear() {
        if (visual != null) visual.discard();
        visual = null;
    }

    void tick(ServerPlayer player, Wolf dog, PupState state) {
        Learning learning = state.learning;
        if (!holdingToy(player) || dog.distanceToSqr(player) > 36 || player.isInWater() || dog.isInWater()) {
            DogTraining.stopTug(state);
            learning.notice = "Play paused. Hold the toy again and find a dry, clear spot near your pup.";
            DogTraining.send(player, false);
            return;
        }

        boolean paused = learning.mode.equals(PAUSE);
        dog.setIsInterested(!paused);
        if (paused) {
            dog.getNavigation().stop();
            dog.getLookControl().setLookAt(player, 30, 30);
            return;
        }

        Vec3 forward = player.getLookAngle().horizontal().normalize();
        Vec3 toy = player.position().add(forward.scale(1.25)).add(0, .42, 0);
        boolean swept = lastToy != null && toy.distanceToSqr(lastToy) > .0036;
        lastToy = toy;
        if (!learning.mode.equals(WIN) || dog.distanceToSqr(player) > 4) {
            if (dog.position().distanceToSqr(toy) > .55) {
                dog.getNavigation().moveTo(toy.x, toy.y, toy.z, learning.mode.equals(FIGHT) ? 1.1 : .95);
            } else {
                dog.getNavigation().stop();
            }
            dog.getLookControl().setLookAt(toy.x, toy.y, toy.z);
        }

        if (learning.mode.equals(TEASE) && swept && dog.position().distanceToSqr(toy) < 2.1 && dog.hasLineOfSight(player)) {
            if (++movement >= 7) {
                movement = 0;
                learning.mode = FIGHT;
                learning.notice = "Your pup grabbed it! Tug gently from side to side and give them the win.";
                DogTraining.send(player, false);
            }
        } else if (learning.mode.equals(FIGHT) && swept && dog.distanceToSqr(player) < 9 && dog.hasLineOfSight(player)) {
            if (++movement >= 18) {
                learning.mode = WIN;
                learning.tugRounds++;
                learning.comfort = Math.min(100, learning.comfort + 1);
                learning.engagement = Math.min(100, learning.engagement + 3);
                learning.notice = "Your pup won! Take a few steps together to celebrate, then choose Out for a pause.";
                dog.getNavigation().stop();
                DogTraining.save();
                DogTraining.send(player, false);
            }
        }

        double yaw = Math.toRadians(dog.getYHeadRot());
        Vec3 mouth = dog.position().add(-Math.sin(yaw) * .51, .57, Math.cos(yaw) * .51);
        Vec3 position = switch (learning.mode) {
            case TEASE -> toy;
            case WIN -> mouth;
            default -> mouth.lerp(toy, .27);
        };
        showToy((ServerLevel)dog.level(), position, dog.getYHeadRot());
    }

    private void showToy(ServerLevel level, Vec3 position, float yaw) {
        if (visual == null || visual.isRemoved()) {
            visual = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.EVENT);
            if (visual == null) return;
            var display = (TugDisplayAccessor)visual;
            display.rdt$setItemStack(new ItemStack(DogTraining.TOY));
            display.rdt$setItemTransform(ItemDisplayContext.GROUND);
            visual.addTag("rdt_tug_visual");
            visual.snapTo(position, yaw, 30);
            if (!level.addFreshEntity(visual)) visual = null;
        } else {
            visual.snapTo(position, yaw, 30);
        }
    }
}
