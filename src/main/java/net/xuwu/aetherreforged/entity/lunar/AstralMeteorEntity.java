package net.xuwu.aetherreforged.entity.lunar;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.network.ModNetworking;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Curving Arc Starfall Comet (星穹散射 · 弧光彗星雨) inspired by Rennala's Glintstone Cometshard Rain:
 * 1. Blossoms outward in a wide flower burst from overhead for ~11 ticks, decelerating cleanly.
 * 2. Pauses briefly gleaming with stardust, then accelerates in a sweeping curving arc toward the player's zone!
 * 3. Detonates on impact with the Mirror Sea into a Cataclysm rune shockwave & star-shard burst.
 */
public class AstralMeteorEntity extends Entity {
    private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
            SynchedEntityData.defineId(AstralMeteorEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID targetUuid;
    private Vec3 aimSpot = Vec3.ZERO;
    private double targetY = 64.0;
    private float damage = 11.5F;
    private float blastRadius = 3.4F;
    private int blossomTicks = 12;
    private boolean diving = false;

    // Client-side smooth interpolation
    private int clientLerpSteps = 0;
    private double clientLerpX, clientLerpY, clientLerpZ;

    public AstralMeteorEntity(EntityType<? extends AstralMeteorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /**
     * Launches a curving arc comet that blooms outward along initialOutVel before curving onto the target!
     */
    public void launchArcComet(LivingEntity owner, @Nullable LivingEntity target, Vec3 spawnPos,
                               Vec3 initialOutVel, Vec3 fallbackSpot, double floorY,
                               int blossomTicks, float damage, float radius, boolean phaseTwo) {
        this.ownerUuid = owner.getUUID();
        this.targetUuid = target != null ? target.getUUID() : null;
        this.aimSpot = fallbackSpot;
        this.targetY = floorY;
        this.damage = damage;
        this.blastRadius = radius;
        this.blossomTicks = Math.max(8, blossomTicks);
        this.diving = false;
        this.entityData.set(DATA_PHASE2, phaseTwo);
        setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        setDeltaMovement(initialOutVel);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PHASE2, false);
    }

    public boolean isPhaseTwo() {
        return entityData.get(DATA_PHASE2);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.clientLerpX = x;
        this.clientLerpY = y;
        this.clientLerpZ = z;
        this.clientLerpSteps = Math.max(2, steps);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (clientLerpSteps > 0) {
                double inv = 1.0 / clientLerpSteps--;
                setPos(Mth.lerp(inv, getX(), clientLerpX), Mth.lerp(inv, getY(), clientLerpY), Mth.lerp(inv, getZ(), clientLerpZ));
            } else {
                Vec3 v = getDeltaMovement();
                setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
            }
            return;
        }

        ServerLevel sl = (ServerLevel) level();
        Vec3 vel = getDeltaMovement();

        if (!diving) {
            // Stage 1: Blossom outward gracefully & decelerate
            vel = vel.scale(0.86);
            setDeltaMovement(vel);
            setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
            if (tickCount >= blossomTicks) {
                diving = true;
                if (targetUuid != null && sl.getEntity(targetUuid) instanceof LivingEntity t && t.isAlive()) {
                    // Slight randomized scatter around player's predicted spot so the comet rain feels sweeping & readable
                    double scatter = isPhaseTwo() ? 2.4 : 3.2;
                    aimSpot = new Vec3(
                            t.getX() + (random.nextDouble() - 0.5) * scatter * 2.0 + t.getDeltaMovement().x * 6.0,
                            targetY + 0.1,
                            t.getZ() + (random.nextDouble() - 0.5) * scatter * 2.0 + t.getDeltaMovement().z * 6.0);
                }
                double diveDist = aimSpot.distanceTo(position());
                double diveSpeed = isPhaseTwo() ? 1.18 : 0.98;
                int estMarkTicks = Mth.clamp((int) Math.round(diveDist / diveSpeed) + 4, 8, 36);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                        new Vec3(aimSpot.x, targetY + 0.08, aimSpot.z),
                        new Vec3(aimSpot.x, targetY + 0.08, aimSpot.z),
                        blastRadius, estMarkTicks, isPhaseTwo() ? 0xB8D87EFF : 0xB874E6FF);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.8F, 1.55F);
            }
            return;
        }

        // Stage 2: Smooth curving comet dive toward aimSpot!
        Vec3 toAim = aimSpot.subtract(position());
        double dist = toAim.length();
        double speed = isPhaseTwo() ? 1.18 : 0.98;
        if (dist > 0.1) {
            Vec3 desired = toAim.scale(speed / dist);
            vel = vel.lerp(desired, 0.24);
            setDeltaMovement(vel);
        }
        setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);

        if (tickCount % 2 == 0) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 2, 0.16, 0.16, 0.16, 0.01);
        }

        if (getY() <= targetY + 0.35 || dist <= 0.85 || tickCount > blossomTicks + 46) {
            impact(sl);
            discard();
        }
    }

    private void impact(ServerLevel sl) {
        Vec3 center = new Vec3(getX(), targetY + 0.08, getZ());
        boolean p2 = isPhaseTwo();
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.15F, 0.85F);
        sl.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.72F, 1.45F);
        sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 0.5, center.z, 18, blastRadius * 0.4, 0.6, blastRadius * 0.4, 0.10);
        sl.sendParticles(ParticleTypes.SPLASH, center.x, center.y + 0.15, center.z, 22, blastRadius * 0.5, 0.25, blastRadius * 0.5, 0.12);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                center, center, blastRadius * 1.25F, 14, p2 ? 0xEEDB84FF : 0xEE84ECFF);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                center.add(0, 0.5, 0), center.add(0, 0.5, 0), blastRadius * 0.75F, 14, p2 ? 0xFFE69CFF : 0xFF94F4FF);

        Entity owner = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
        AABB box = new AABB(center.x - blastRadius, targetY - 1.5, center.z - blastRadius,
                center.x + blastRadius, targetY + 3.2, center.z + blastRadius);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box,
                ent -> ent.isAlive() && !ent.isSpectator()
                        && !(ent instanceof AstralLunarisEntity)
                        && !(ent instanceof Player p && p.isCreative()))) {
            double d = Math.hypot(e.getX() - center.x, e.getZ() - center.z);
            if (d <= blastRadius + 0.35) {
                var src = owner instanceof LivingEntity lo
                        ? sl.damageSources().indirectMagic(this, lo)
                        : sl.damageSources().magic();
                e.hurt(src, damage);
                Vec3 push = e.position().subtract(center);
                if (push.lengthSqr() > 0.01) {
                    push = push.normalize().scale(0.52);
                    e.push(push.x, 0.30, push.z);
                    e.hurtMarked = true;
                }
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        if (tag.hasUUID("Target")) targetUuid = tag.getUUID("Target");
        targetY = tag.getDouble("TargetY");
        damage = tag.getFloat("Damage");
        blastRadius = tag.getFloat("Radius");
        blossomTicks = tag.getInt("Blossom");
        diving = tag.getBoolean("Diving");
        entityData.set(DATA_PHASE2, tag.getBoolean("Phase2"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        if (targetUuid != null) tag.putUUID("Target", targetUuid);
        tag.putDouble("TargetY", targetY);
        tag.putFloat("Damage", damage);
        tag.putFloat("Radius", blastRadius);
        tag.putInt("Blossom", blossomTicks);
        tag.putBoolean("Diving", diving);
        tag.putBoolean("Phase2", isPhaseTwo());
    }
}
