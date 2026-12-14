package net.xuwu.aetherreforged.entity.slider;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Minion summoned by the BossRush-ported Remastered Slider (Ability 04).
 * Drops from the ceiling and grants invulnerability to the Slider until all minions are defeated.
 */
public class LittleSliderEntity extends Monster {
    private static final EntityDataAccessor<Boolean> DATA_CRITICAL =
            SynchedEntityData.defineId(LittleSliderEntity.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions CRITICAL_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.08F, 0.08F), 1.0F);
    private static final int ACTIVATION_TICK = 32;
    private static final double HOVER_CLEARANCE = 0.4;
    private static final double DUNGEON_WAKE_RADIUS = 28.0;

    @Nullable
    private UUID bossUuid;
    private int ageTicks = 0;
    private double floorY = Double.NaN;
    private boolean dungeonSleeping = false;

    public LittleSliderEntity(EntityType<? extends LittleSliderEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CRITICAL, false);
    }

    public boolean isCritical() {
        return this.entityData.get(DATA_CRITICAL);
    }

    public void setCritical(boolean critical) {
        this.entityData.set(DATA_CRITICAL, critical);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45);
    }

    public void bindToBoss(UUID bossUuid, double arenaFloorY) {
        bindToBoss(bossUuid, arenaFloorY, false);
    }

    public void bindToBoss(UUID bossUuid, double arenaFloorY, boolean critical) {
        this.bossUuid = bossUuid;
        this.floorY = arenaFloorY;
        this.setCritical(critical);
        this.setNoAi(true);
        this.setNoGravity(true);
    }

    @Nullable
    public UUID getBossUuid() {
        return this.bossUuid;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new HoverAttackGoal());
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.targetSelector.addGoal(0, new BossTargets.KeepMobTargetGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        super.lerpTo(x, y, z, yRot, xRot, 3);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null) {
            this.dungeonSleeping = false;
        }
        super.setTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        this.dungeonSleeping = false;
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        if (this.dungeonSleeping && !this.level().isClientSide() && this.bossUuid == null
                && this.onGround() && this.getDeltaMovement().lengthSqr() < 1.0E-4) {
            return;
        }
        super.aiStep();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (this.isCritical() && this.tickCount % 5 == 0) {
                this.level().addParticle(CRITICAL_DUST,
                        this.getX() + (this.random.nextDouble() - 0.5) * 0.85,
                        this.getY() + 0.55 + (this.random.nextDouble() - 0.5) * 0.4,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 0.85,
                        0.0, 0.03, 0.0);
            }
            return;
        }
        if (this.bossUuid == null) {
            if (this.isAlive()) {
                if (this.getTarget() != null || this.hurtTime > 0 || this.getLastHurtByMob() != null) {
                    this.dungeonSleeping = false;
                } else if (this.tickCount == 1 || (this.tickCount + this.getId()) % 20 == 0) {
                    this.dungeonSleeping = !this.level().hasNearbyAlivePlayer(
                            this.getX(), this.getY(), this.getZ(), DUNGEON_WAKE_RADIUS);
                    if (this.dungeonSleeping) {
                        this.getNavigation().stop();
                    }
                }
            }
            return;
        }
        this.dungeonSleeping = false;
        if (!this.isAlive()) {
            return;
        }

        this.ageTicks++;
        if (this.ageTicks >= 5 && this.ageTicks <= 15) {
            // Keep the ceiling-drop entrance while using the platform height even over broken floor.
            double drop = Mth.clamp(this.getY() - this.minimumHoverY(), 0.0, 1.25);
            this.move(MoverType.SELF, new Vec3(0.0, -drop, 0.0));
            this.setDeltaMovement(Vec3.ZERO);
        } else if (this.ageTicks == ACTIVATION_TICK) {
            this.setNoAi(false);
        }

        // Bring older saved minions back above the platform if they were already below it.
        if (this.getY() < this.floorY) {
            double rise = this.minimumHoverY() - this.getY();
            if (this.level().noBlockCollision(this, this.getBoundingBox().move(0.0, rise, 0.0))) {
                this.setPos(this.getX(), this.minimumHoverY(), this.getZ());
                this.setDeltaMovement(Vec3.ZERO);
            }
        }
        if (this.ageTicks % 10 == 0 && this.level() instanceof ServerLevel sl) {
            Entity parent = sl.getEntity(this.bossUuid);
            if (!(parent instanceof RemasteredSliderEntity slider) || !slider.isAlive() || !slider.isBossFight()) {
                this.discard();
            } else if (!BossTargets.hasMobTarget(this) && BossTargets.hasMobTarget(slider)
                    && BossTargets.canHit(this, slider.getTarget())) {
                this.setTarget(slider.getTarget());
            }
        }
    }

    private double minimumHoverY() {
        return this.floorY + HOVER_CLEARANCE;
    }

    @Override
    public void travel(Vec3 input) {
        if (this.bossUuid != null && !this.level().isClientSide()) {
            Vec3 velocity = this.getDeltaMovement();
            double toHoverY = this.minimumHoverY() - this.getY();
            if (velocity.y < toHoverY) {
                this.setDeltaMovement(velocity.x, Math.min(toHoverY, 0.30), velocity.z);
            }
        }
        super.travel(input);
    }

    private final class HoverAttackGoal extends Goal {
        private int attackCooldown;
        private int climbTicks;

        private HoverAttackGoal() {
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return LittleSliderEntity.this.bossUuid != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LittleSliderEntity minion = LittleSliderEntity.this;
            LivingEntity target = minion.getTarget();
            this.attackCooldown = Math.max(0, this.attackCooldown - 1);
            this.climbTicks = Math.max(0, this.climbTicks - 1);
            double hoverY = minion.minimumHoverY();
            Vec3 horizontal = Vec3.ZERO;

            if (target != null && target.isAlive()) {
                minion.getLookControl().setLookAt(target, 30.0F, 30.0F);
                double dx = target.getX() - minion.getX();
                double dz = target.getZ() - minion.getZ();
                if (dx * dx + dz * dz > 0.01) {
                    float yaw = (float) Math.toDegrees(Mth.atan2(dz, dx)) - 90.0F;
                    minion.setYRot(Mth.approachDegrees(minion.getYRot(), yaw, 25.0F));
                }

                if (minion.isWithinMeleeAttackRange(target) && minion.getSensing().hasLineOfSight(target)) {
                    if (this.attackCooldown == 0) {
                        this.attackCooldown = 20;
                        minion.swing(InteractionHand.MAIN_HAND);
                        minion.doHurtTarget(target);
                    }
                } else {
                    double speed = minion.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.15;
                    double distance = Math.hypot(dx, dz);
                    double scale = distance > 0.0 ? Math.min(0.55, speed / distance) : 0.0;
                    horizontal = new Vec3(dx * scale, 0.0, dz * scale);
                    if (minion.horizontalCollision) {
                        this.climbTicks = 12;
                    }
                }
                hoverY = Math.max(hoverY, target.getY() + HOVER_CLEARANCE);
                if (this.climbTicks > 0) {
                    hoverY += 1.25;
                }
            }

            double vertical = Mth.clamp((hoverY - minion.getY()) * 0.36, -0.26, 0.30);
            Vec3 desired = horizontal.add(0.0, vertical, 0.0);
            minion.setDeltaMovement(minion.getDeltaMovement().lerp(desired, 0.45));
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.STONE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STONE_BREAK;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.bossUuid != null) {
            tag.putUUID("BossUuid", this.bossUuid);
        }
        tag.putInt("AgeTicks", this.ageTicks);
        if (!Double.isNaN(this.floorY)) {
            tag.putDouble("FloorY", this.floorY);
        }
        tag.putBoolean("Critical", this.isCritical());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("BossUuid")) {
            this.bossUuid = tag.getUUID("BossUuid");
        }
        this.ageTicks = tag.getInt("AgeTicks");
        if (tag.contains("FloorY")) {
            this.floorY = tag.getDouble("FloorY");
        }
        if (this.bossUuid != null) {
            if (!Double.isFinite(this.floorY)) {
                this.floorY = this.getY() - HOVER_CLEARANCE;
            }
            this.setNoGravity(true);
        }
        this.setCritical(tag.getBoolean("Critical"));
    }
}
