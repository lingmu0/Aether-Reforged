package net.xuwu.aetherreforged.entity.valkyrie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Radiant Golden Mirage Clone for Skill 7 (twin_seraph_cross).
 * Uses the exact Valkyrie Queen Geckolib geometry & twin_seraph_cross animation,
 * rendering as a translucent luminous golden phantom that cross-dashes in sync with the real Queen!
 */
public class ValkyrieSeraphCloneEntity extends Entity implements GeoEntity {
    private static final EntityDataAccessor<Boolean> DATA_DASHING =
            SynchedEntityData.defineId(ValkyrieSeraphCloneEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_ALPHA =
            SynchedEntityData.defineId(ValkyrieSeraphCloneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_CLONE_YAW =
            SynchedEntityData.defineId(ValkyrieSeraphCloneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(ValkyrieSeraphCloneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WINDUP =
            SynchedEntityData.defineId(ValkyrieSeraphCloneEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions GOLD_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.34F), 1.0F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final List<RemasteredValkyrieQueenEntity.Afterimage> afterimages = new ArrayList<>();

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID targetUuid;
    private Vec3 dashDirection = new Vec3(0.0, 0.0, 1.0);
    private Vec3 crossPoint = Vec3.ZERO;
    private float damage = 11.0F;
    private final Set<Integer> hitPlayers = new HashSet<>();

    public ValkyrieSeraphCloneEntity(EntityType<? extends ValkyrieSeraphCloneEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ValkyrieSeraphCloneEntity(Level level, RemasteredValkyrieQueenEntity owner, LivingEntity target,
                                     Vec3 spawnPos, Vec3 crossPoint, float damage, int windupTicks) {
        this(ModRegistries.VALKYRIE_SERAPH_CLONE.get(), level);
        this.ownerUuid = owner.getUUID();
        this.targetUuid = target != null ? target.getUUID() : null;
        this.crossPoint = crossPoint;
        this.damage = damage;
        this.entityData.set(DATA_WINDUP, windupTicks);
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        facePoint(crossPoint);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_DASHING, false);
        this.entityData.define(DATA_ALPHA, 0.72F);
        this.entityData.define(DATA_CLONE_YAW, 0.0F);
        this.entityData.define(DATA_AGE, 0);
        this.entityData.define(DATA_WINDUP, RemasteredValkyrieQueenEntity.TWIN_SERAPH_WINDUP);
    }

    public boolean isDashing() {
        return this.entityData.get(DATA_DASHING);
    }

    public float getPhantomAlpha() {
        return this.entityData.get(DATA_ALPHA);
    }

    public float getCloneYaw() {
        return this.entityData.get(DATA_CLONE_YAW);
    }

    public int getAttackAge() {
        return this.entityData.get(DATA_AGE);
    }

    public int getWindupTicks() {
        return this.entityData.get(DATA_WINDUP);
    }

    public List<RemasteredValkyrieQueenEntity.Afterimage> getAfterimages() {
        return this.afterimages;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    private void facePoint(Vec3 pt) {
        double dx = pt.x - this.getX();
        double dz = pt.z - this.getZ();
        if (dx * dx + dz * dz < 1.0e-5) {
            return;
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.entityData.set(DATA_CLONE_YAW, yaw);
        double rad = CombatGeometry.yawDegreesToRad(yaw);
        this.dashDirection = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            for (int i = this.afterimages.size() - 1; i >= 0; i--) {
                var next = this.afterimages.get(i).aged();
                if (next.age() >= next.maxAge()) {
                    this.afterimages.remove(i);
                } else {
                    this.afterimages.set(i, next);
                }
            }
            if (this.isDashing()) {
                this.afterimages.add(new RemasteredValkyrieQueenEntity.Afterimage(
                        this.getX(), this.getY(), this.getZ(), this.getCloneYaw(), 0, 8));
            }
            return;
        }

        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        Entity ownerEnt = this.ownerUuid != null ? sl.getEntity(this.ownerUuid) : null;
        if (!(ownerEnt instanceof RemasteredValkyrieQueenEntity queen) || !queen.isAlive()
                || !queen.isExecutingTwinSeraphCross()) {
            shatterAndDiscard(sl);
            return;
        }

        int age = this.getAttackAge() + 1;
        int windup = this.getWindupTicks();
        this.entityData.set(DATA_AGE, age);
        if (age < windup) {
            // Smoothly fade in and track target until 4 ticks before dash so player has a fair dodge window!
            float fadeIn = Mth.clamp(age / 5.0F, 0.15F, 0.78F);
            this.entityData.set(DATA_ALPHA, fadeIn);
            if (age < windup - 4 && this.targetUuid != null) {
                Entity tgt = sl.getEntity(this.targetUuid);
                if (tgt != null && tgt.isAlive()) {
                    this.crossPoint = tgt.position();
                    facePoint(this.crossPoint);
                }
            } else if (age == windup - 4) {
                this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 1.85F);
            }
            return;
        }

        int dashTick = age - windup;
        if (dashTick == 0) {
            this.entityData.set(DATA_DASHING, true);
            this.entityData.set(DATA_ALPHA, 0.84F);
            this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.45F, 1.48F);
        }

        if (dashTick < 12) {
            double speed = dashTick < 8 ? 1.65 : (1.65 * (1.0 - (dashTick - 7) / 5.0));
            Vec3 next = this.position().add(this.dashDirection.scale(speed));
            this.setPos(next.x, this.getY(), next.z);

            if (dashTick % 2 == 0) {
                sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.4, 0.5, 0.4, 0.06);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX() + this.dashDirection.x * 1.6,
                        this.getY() + 1.55, this.getZ() + this.dashDirection.z * 1.6, 4, 0.25, 0.25, 0.25, 0.05);
            }

            double yaw = CombatGeometry.yawDegreesToRad(this.getCloneYaw());
            AABB search = this.getBoundingBox().inflate(5.5, 2.5, 5.5);
            for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, search, queen::isValidHostileTarget)) {
                if (!this.hitPlayers.contains(victim.getId())
                        && CombatGeometry.isInsideObb(this.position(), yaw, victim.position(), 4.8, 1.4, -1.0, 2.7)) {
                    this.hitPlayers.add(victim.getId());
                    victim.hurt(this.damageSources().mobAttack(queen), this.damage);
                    victim.push(this.dashDirection.x * 0.95, 0.32, this.dashDirection.z * 0.95);
                    victim.hurtMarked = true;
                    this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.35F, 1.25F);
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.1, victim.getZ(), 2, 0.1, 0.1, 0.1, 0.0);
                }
            }
        } else {
            this.entityData.set(DATA_DASHING, false);
            float fadeOut = Mth.clamp(1.0F - (dashTick - 12) / 6.0F, 0.0F, 1.0F);
            this.entityData.set(DATA_ALPHA, fadeOut * 0.78F);
            if (dashTick >= 18) {
                shatterAndDiscard(sl);
            }
        }
    }

    private void shatterAndDiscard(ServerLevel sl) {
        sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 1.7, this.getZ(), 24, 0.65, 1.0, 0.65, 0.12);
        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.7, this.getZ(), 16, 0.55, 0.9, 0.55, 0.14);
        this.discard();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "clone_main", 2, this::animPredicate));
    }

    private PlayState animPredicate(AnimationState<ValkyrieSeraphCloneEntity> state) {
        return state.setAndContinue(RawAnimation.begin().thenPlay("lance_charge").thenLoop("idle"));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) this.ownerUuid = tag.getUUID("Owner");
        this.damage = tag.getFloat("Damage");
        this.entityData.set(DATA_AGE, tag.getInt("Age"));
        if (tag.contains("Windup")) {
            this.entityData.set(DATA_WINDUP, Math.max(4, tag.getInt("Windup")));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) tag.putUUID("Owner", this.ownerUuid);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Age", this.getAttackAge());
        tag.putInt("Windup", this.getWindupTicks());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0 * 96.0;
    }
}
