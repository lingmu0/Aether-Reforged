package net.xuwu.aetherreforged.entity.sunspirit;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;

import java.util.HashSet;
import java.util.Set;

/**
 * Supernova Meteor summoned during Sun Spirit Phase II.
 * Descends onto the target location and emits two sequential jumpable fiery shockwave rings.
 */
public class SunMeteorEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(SunMeteorEntity.class, EntityDataSerializers.INT);
    private static final int IMPACT_TICK = 24;

    private float damage = 12.0F;
    private LivingEntity owner;
    private java.util.UUID savedOwner;
    private final Set<Integer> hitWave1 = new HashSet<>();
    private final Set<Integer> hitWave2 = new HashSet<>();

    public SunMeteorEntity(EntityType<? extends SunMeteorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SunMeteorEntity(Level level, LivingEntity owner, Vec3 targetGroundPos, float damage) {
        this(ModRegistries.SUN_METEOR.get(), level);
        this.owner = owner;
        this.damage = damage;
        this.setPos(targetGroundPos.x, targetGroundPos.y, targetGroundPos.z);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_AGE, 0);
    }

    public int getAge() {
        return this.entityData.get(DATA_AGE);
    }

    @Override
    public void tick() {
        super.tick();
        int age = this.entityData.get(DATA_AGE);
        if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
            if (owner == null && savedOwner != null && sl.getEntity(savedOwner) instanceof LivingEntity living) owner = living;
            if (age == 0) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_MARK,
                        this.position(), this.position(), 6.5F, IMPACT_TICK, 0xEEFF7A1A);
                this.playSound(SoundEvents.BLAZE_AMBIENT, 1.8F, 0.55F);
            }
            if (age > 0 && age < IMPACT_TICK && age % 2 == 0) {
                float t = Math.min(1.0F, age / (float) IMPACT_TICK);
                double meteorY = this.getY() + Math.max(0.5, 14.0 * (1.0 - t * t));
                sl.sendParticles(ParticleTypes.FLAME, this.getX(), meteorY, this.getZ(), 8, 0.6, 0.6, 0.6, 0.06);
                sl.sendParticles(ParticleTypes.LAVA, this.getX(), meteorY, this.getZ(), 2, 0.4, 0.4, 0.4, 0.02);
            }
            if (age == IMPACT_TICK) {
                this.playSound(SoundEvents.GENERIC_EXPLODE, 2.4F, 0.65F);
                ModNetworking.broadcastCameraShake(sl, this.position(), 1.55F, 24);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_WAVE,
                        this.position(), new Vec3(5.5, 0, 0), 15.5F, 16, 0xEEFF6B1A);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position(), position(), 3.5F, 10, 0xEEFF8A1C);
                sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.8, this.getZ(), 48, 2.4, 1.2, 2.4, 0.14);
                sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.6, this.getZ(), 18, 2.0, 0.8, 2.0, 0.08);
                for (LivingEntity p : getNearbyVictims(sl, 6.0)) {
                    hitWave1.add(p.getId());
                    p.hurt(this.owner != null ? this.damageSources().mobAttack(this.owner) : this.damageSources().inFire(), this.damage);
                    p.setSecondsOnFire(5);
                }
            } else if (age > IMPACT_TICK && age <= IMPACT_TICK + 16) {
                double ringR = 5.5 + ((age - IMPACT_TICK) / 16.0) * 10.0;
                for (LivingEntity p : getNearbyVictims(sl, 17.0)) {
                    if (!hitWave1.contains(p.getId())
                            && CombatGeometry.isInsideShockwaveRing(this.position(), p.position(), ringR, 1.3, 1.2)) {
                        hitWave1.add(p.getId());
                        p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().inFire().typeHolder(), this, this.owner), this.damage * 0.8F);
                        p.setSecondsOnFire(4);
                    }
                }
            }
            if (age == IMPACT_TICK + 12) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_WAVE,
                        this.position(), new Vec3(3, 0, 0), 16.0F, 16, 0xEEFFCE33);
            } else if (age > IMPACT_TICK + 12 && age <= IMPACT_TICK + 28) {
                double ringR2 = 3.0 + ((age - (IMPACT_TICK + 12)) / 16.0) * 13.0;
                for (LivingEntity p : getNearbyVictims(sl, 18.0)) {
                    if (!hitWave2.contains(p.getId())
                            && CombatGeometry.isInsideShockwaveRing(this.position(), p.position(), ringR2, 1.3, 1.2)) {
                        hitWave2.add(p.getId());
                        p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().inFire().typeHolder(), this, this.owner), this.damage * 0.75F);
                        p.setSecondsOnFire(4);
                    }
                }
            }
            if (age >= IMPACT_TICK + 30) {
                this.discard();
                return;
            }
            this.entityData.set(DATA_AGE, age + 1);
        }
    }

    private java.util.List<LivingEntity> getNearbyVictims(ServerLevel sl, double r) {
        return sl.getEntitiesOfClass(LivingEntity.class, new AABB(this.position(), this.position()).inflate(r, 6.0, r),
                victim -> BossTargets.canHit(owner, victim));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) this.savedOwner = tag.getUUID("Owner");
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.entityData.set(DATA_AGE, tag.getInt("Age"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID("Owner", owner.getUUID());
        else if (savedOwner != null) tag.putUUID("Owner", savedOwner);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Age", this.entityData.get(DATA_AGE));
    }
}
