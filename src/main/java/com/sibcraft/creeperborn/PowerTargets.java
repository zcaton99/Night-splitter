package com.sibcraft.creeperborn;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

final class PowerTargets {
    private PowerTargets() {}

    static boolean allowed(Player owner, LivingEntity target) {
        if (target == owner || !target.isAlive() || target.isRemoved() || target.level() != owner.level()) return false;
        if (target instanceof Player player) {
            return !player.isCreative() && !player.isSpectator() && owner.canHarmPlayer(player);
        }
        return !target.isSpectator() && !owner.isAlliedTo(target);
    }

    static boolean hostile(Player owner, LivingEntity target) {
        return (target instanceof Enemy || target instanceof Player) && allowed(owner, target);
    }
}
