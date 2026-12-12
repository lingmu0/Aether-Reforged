package net.xuwu.aetherreforged.entity.valkyrie;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.joml.Vector3f;

/**
 * Radiant golden-white feather blade projectile launched in multi-wave volleys
 * when the Remastered Valkyrie Queen ascends and spreads her wings (Skill 7).
 */
public class ValkyrieFeatherBladeEntity extends Projectile {
    private static final DustParticleOptions GOLD_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.42F), 0.75F);

    private float damage = 7.5F;
    private int lifeTicks = 0;
    private static final EntityDataAccessor<Boolean> DATA_GUARD_SHOT =
            SynchedEntityData.defineId(ValkyrieFeatherBladeEntity.class, EntityDataSerializers.BOOLEAN);

    public boolean isGuardShot() {
        return this.entityData.get(DATA_GUARD_SHOT);
    }

    public ValkyrieFeatherBladeEntity(EntityType<? extends ValkyrieFeatherBladeEntity> type, Level level) {
        super(type, level);
    }

    public ValkyrieFeatherBladeEntity(Level level, LivingEntity owner, Vec3 origin, Vec3 velocity, float damage) {
        this(ModRegistries.VALKYRIE_FEATHER_BLADE.get(), level);
        this.setOwner(owner);
        this.entityData.set(DATA_GUARD_SHOT, owner instanceof ValkyrieGuardEntity);
        this.damage = damage;
        this.setPos(origin.x, origin.y, origin.z);
        this.setDeltaMovement(velocity);
        updateAnglesFromVelocity(velocity);
    }

    private void updateAnglesFromVelocity(Vec3 vel) {
        double horiz = Math.hypot(vel.x, vel.z);
        this.setYRot((float) (Math.toDegrees(Math.atan2(vel.x, vel.z))));
        this.setXRot((float) (Math.toDegrees(Math.atan2(vel.y, horiz))));
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_GUARD_SHOT, false);
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.lifeTicks > 65) {
            this.discard();
            return;
        }
        Vec3 vel = this.getDeltaMovement();
        if (this.level() instanceof ServerLevel level) {
            Entity owner = this.getOwner();
            if ((owner instanceof RemasteredValkyrieQueenEntity queen && !queen.isAlive())
                    || (owner instanceof ValkyrieGuardEntity guard && !guard.hasLiveCombatProjectiles(level))
                    || (this.isGuardShot() && owner == null)) {
                burstAndDiscard();
                return;
            }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                this.onHit(hit);
            }
        }
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
        updateAnglesFromVelocity(vel);

        if (this.level().isClientSide() && !this.isGuardShot()) {
            this.level().addParticle(GOLD_SPARK, this.getX(), this.getY() + 0.1, this.getZ(), 0.0, 0.0, 0.0);
            if (this.lifeTicks % 2 == 0) {
                this.level().addParticle(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.1, this.getZ(), 0.0, 0.01, 0.0);
            }
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (this.getOwner() instanceof ValkyrieGuardEntity guard && !guard.canHitWithProjectile(entity)) {
            return false;
        }
        return entity != this.getOwner() && !(entity instanceof ValkyrieFeatherBladeEntity) && BossTargets.projectileCanHit(getOwner(), entity) && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.level().isClientSide()) {
            return;
        }
        Entity target = result.getEntity();
        LivingEntity owner = this.getOwner() instanceof LivingEntity le ? le : null;
        if (target != owner) {
            target.hurt(this.damageSources().mobProjectile(this, owner), this.damage);
            this.playSound(SoundEvents.ARROW_HIT, 0.85F, 1.45F);
            burstAndDiscard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide()) {
            burstAndDiscard();
        }
    }

    private void burstAndDiscard() {
        if (this.level() instanceof ServerLevel sl) {
            if (this.isGuardShot()) {
                ValkyrieGuardEntity.GuardEffect.GOLD_BITS.send(sl, this.position().add(0, .1, 0), Vec3.ZERO, .51F, 6);
            } else {
                sl.sendParticles(GOLD_SPARK, this.getX(), this.getY(), this.getZ(), 8, 0.2, 0.2, 0.2, 0.05);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 4, 0.15, 0.15, 0.15, 0.06);
            }
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Life", this.lifeTicks);
        tag.putBoolean("GuardShot", this.isGuardShot());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.lifeTicks = tag.getInt("Life");
        this.entityData.set(DATA_GUARD_SHOT, tag.getBoolean("GuardShot"));
    }
}
