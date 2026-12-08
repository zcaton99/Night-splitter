package com.sibcraft.creeperborn;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The physical target for the painted display. BrushPowers manages its motion and lifetime. */
public final class PaintedCreation extends PathfinderMob {
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("creeperborn", "painted_creation"));
    public static final EntityType<PaintedCreation> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
            EntityType.Builder.of(PaintedCreation::new, MobCategory.MISC)
                .sized(1, 1).noSave().noSummon().clientTrackingRange(8).updateInterval(1).build(KEY));

    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(PaintedCreation.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(PaintedCreation.class, EntityDataSerializers.FLOAT);
    private Player painter;

    private PaintedCreation(EntityType<? extends PaintedCreation> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setSilent(true);
        noPhysics = true;
    }

    static void register() {
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes()
            .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.MOVEMENT_SPEED, .31));
    }

    void configure(Player owner, float width, float height, int health) {
        painter = owner;
        entityData.set(WIDTH, width);
        entityData.set(HEIGHT, height);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(health);
    }

    Player painter() { return painter; }

    void enableGroundPursuit() {
        setNoAi(false);
        setNoGravity(false);
        noPhysics = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WIDTH, 1f).define(HEIGHT, 1f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == WIDTH || key == HEIGHT) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.fixed(entityData.get(WIDTH), entityData.get(HEIGHT));
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canUsePortal(boolean ignorePassenger) { return false; }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (painter == null || source.getEntity() == painter) return false;
        if (source.getEntity() instanceof Player player) {
            if (!player.canHarmPlayer(painter)) return false;
        } else if (!(source.getEntity() instanceof Enemy) && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        if (source.getEntity() != null && painter.isAlliedTo(source.getEntity())) return false;
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        BrushPowers.shatter(this);
    }
}
