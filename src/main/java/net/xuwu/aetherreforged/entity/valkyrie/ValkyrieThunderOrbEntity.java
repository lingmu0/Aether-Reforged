package net.xuwu.aetherreforged.entity.valkyrie;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Compact, high-speed yellow-white Thunder Orb summoned by the Remastered Valkyrie Queen.
 * Tracks targets along crisp Shulker-Bullet-style 90-degree orthogonal cardinal legs at high speed,
 * and can still be struck/parried straight back at the Queen for heavy posture damage.
 */
public class ValkyrieThunderOrbEntity extends Projectile {
    private static final EntityDataAccessor<Boolean> DATA_DEFLECTED =
            SynchedEntityData.defineId(ValkyrieThunderOrbEntity.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions YELLOW_GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.34F), 0.58F);
    private static final DustParticleOptions WHITE_GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.98F, 0.86F), 0.50F);

    private static final double CRUISE_SPEED = 0.62;
    private static final double DEFLECTED_SPEED = 1.45;
    private static final double TURN_BLEND = 0.46;

    private float damage = 7.0F;
    private int lifeTicks = 0;
    private static final EntityDataAccessor<Boolean> DATA_GUARD_SHOT =
            SynchedEntityData.defineId(ValkyrieThunderOrbEntity.class, EntityDataSerializers.BOOLEAN);

    public boolean isGuardShot() {
        return this.entityData.get(DATA_GUARD_SHOT);
    }
    private UUID targetUuid;
    @Nullable
    private Direction currentMoveDirection;
    private int flightSteps = 0;
    private double targetDeltaX = 0.0;
    private double targetDeltaY = 0.0;
    private double targetDeltaZ = 0.0;

    public ValkyrieThunderOrbEntity(EntityType<? extends ValkyrieThunderOrbEntity> type, Level level) {
        super(type, level);
    }

    public ValkyrieThunderOrbEntity(Level level, LivingEntity owner, LivingEntity target, float damage) {
        this(level, owner, target, damage, Direction.UP);
    }

    public ValkyrieThunderOrbEntity(Level level, LivingEntity owner, LivingEntity target, float damage,
                                    @Nullable Direction initialDirection) {
        this(ModRegistries.VALKYRIE_THUNDER_ORB.get(), level);
        this.setOwner(owner);
        this.entityData.set(DATA_GUARD_SHOT, owner instanceof ValkyrieGuardEntity);
        this.damage = damage;
        this.targetUuid = target != null ? target.getUUID() : null;
        this.currentMoveDirection = initialDirection != null ? initialDirection : Direction.UP;
        this.flightSteps = 4 + this.random.nextInt(3);
        this.targetDeltaX = this.currentMoveDirection.getStepX() * CRUISE_SPEED;
        this.targetDeltaY = this.currentMoveDirection.getStepY() * CRUISE_SPEED;
        this.targetDeltaZ = this.currentMoveDirection.getStepZ() * CRUISE_SPEED;
        this.setDeltaMovement(this.targetDeltaX * 0.65, this.targetDeltaY * 0.65, this.targetDeltaZ * 0.65);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DEFLECTED, false);
        builder.define(DATA_GUARD_SHOT, false);
    }

    public boolean isDeflected() {
        return this.entityData.get(DATA_DEFLECTED);
    }

    public void setDeflected(boolean deflected) {
        this.entityData.set(DATA_DEFLECTED, deflected);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public float getPickRadius() {
        return 0.52F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide() || this.isDeflected()) {
            return false;
        }
        if (source.getEntity() instanceof Player player) {
            this.setDeflected(true);
            this.lifeTicks = 0;
            Entity owner = this.getOwner();
            Vec3 bossCenter = owner != null
                    ? owner.getBoundingBox().getCenter()
                    : this.position().add(player.getLookAngle().scale(12.0));
            Vec3 deflectedVel = CombatGeometry.computeDeflectionVelocity(
                    this.position(), bossCenter, player.getLookAngle(), DEFLECTED_SPEED, 0.78);
            this.setDeltaMovement(deflectedVel);
            this.hurtMarked = true;
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.55F, 1.45F);
            this.playSound(SoundEvents.SHIELD_BLOCK, 1.0F, 1.55F);
            if (this.level() instanceof ServerLevel sl) {
                if (this.isGuardShot()) {
                    ValkyrieGuardEntity.GuardEffect.WHITE_BITS.send(sl, this.position().add(0, .21, 0), Vec3.ZERO, .72F, 6);
                } else {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.21, this.getZ(),
                            16, 0.22, 0.22, 0.22, 0.18);
                    sl.sendParticles(WHITE_GOLD_DUST, this.getX(), this.getY() + 0.21, this.getZ(),
                            12, 0.18, 0.18, 0.18, 0.06);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.lifeTicks > (this.isGuardShot() ? 52 : 120)) {
            this.discard();
            return;
        }
        if (this.level() instanceof ServerLevel level) {
            Entity owner = this.getOwner();
            if ((owner instanceof RemasteredValkyrieQueenEntity queen && !queen.isAlive())
                    || (this.isGuardShot() && (!(owner instanceof ValkyrieGuardEntity guard) || !guard.hasLiveCombatProjectiles(level)))) {
                this.discard();
                return;
            }
            if (!this.isDeflected() && this.targetUuid != null) {
                Entity target = level.getEntity(this.targetUuid);
                if (target != null && target.isAlive()) {
                    tickShulkerZigzagHoming(level, target);
                }
            }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                this.onHit(hit);
            }
        }

        Vec3 vel = this.getDeltaMovement();
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);

        if (this.level().isClientSide() && !this.isGuardShot()) {
            double cy = this.getY() + 0.21;
            this.level().addParticle(
                    this.isDeflected() ? WHITE_GOLD_DUST : YELLOW_GOLD_DUST,
                    this.getX(), cy, this.getZ(), 0.0, 0.008, 0.0);
            if (this.lifeTicks % 2 == 0) {
                this.level().addParticle(
                        this.isDeflected() ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,
                        this.getX() - vel.x * 0.45, cy - vel.y * 0.45, this.getZ() - vel.z * 0.45,
                        0.0, 0.006, 0.0);
            }
        }
    }

    /**
     * Fast Shulker-Bullet-style 90-degree orthogonal cardinal navigation:
     * travels along crisp axis-aligned legs, pivots sharply at right angles toward the target,
     * avoids solid blocks along corners, and snaps onto a direct intercept within final close range.
     */
    private void tickShulkerZigzagHoming(ServerLevel sl, Entity target) {
        Vec3 myCenter = this.position().add(0.0, 0.21, 0.0);
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        Vec3 toTarget = targetCenter.subtract(myCenter);
        double dist = toTarget.length();

        // Within final 2.35 blocks, lock smoothly straight into the target so high-speed zigzags connect reliably
        if (dist <= 2.35 && dist > 1.0e-4) {
            Vec3 lockVel = toTarget.normalize().scale(CRUISE_SPEED * 1.08);
            Vec3 blended = this.getDeltaMovement().lerp(lockVel, 0.55);
            this.setDeltaMovement(blended);
            return;
        }

        // Check whether we already crossed the target's plane along our current cardinal axis
        boolean crossedAxisPlane = false;
        if (this.currentMoveDirection != null && this.flightSteps > 0) {
            double axisDelta = switch (this.currentMoveDirection.getAxis()) {
                case X -> toTarget.x * this.currentMoveDirection.getStepX();
                case Y -> toTarget.y * this.currentMoveDirection.getStepY();
                case Z -> toTarget.z * this.currentMoveDirection.getStepZ();
            };
            if (axisDelta <= 0.45) {
                crossedAxisPlane = true;
            }
        }

        // Also pivot early if a solid block is immediately ahead on the current leg
        boolean blockedAhead = this.currentMoveDirection != null
                && !sl.isEmptyBlock(this.blockPosition().relative(this.currentMoveDirection));

        if (this.currentMoveDirection == null || this.flightSteps <= 0 || crossedAxisPlane || blockedAhead) {
            selectNextOrthogonalDirection(sl, targetCenter);
        } else {
            this.flightSteps--;
        }

        Vec3 desired = new Vec3(this.targetDeltaX, this.targetDeltaY, this.targetDeltaZ);
        Vec3 nextVel = this.getDeltaMovement().lerp(desired, TURN_BLEND);
        double len = nextVel.length();
        if (len > CRUISE_SPEED * 1.12) {
            nextVel = nextVel.scale((CRUISE_SPEED * 1.12) / len);
        }
        this.setDeltaMovement(nextVel);
    }

    private void selectNextOrthogonalDirection(ServerLevel sl, Vec3 targetCenter) {
        Direction.Axis prevAxis = this.currentMoveDirection != null ? this.currentMoveDirection.getAxis() : null;
        BlockPos curPos = this.blockPosition();
        double dx = targetCenter.x - this.getX();
        double dy = targetCenter.y - (this.getY() + 0.21);
        double dz = targetCenter.z - this.getZ();

        List<Direction> closingDirs = new ArrayList<>(3);
        List<Direction> fallbackDirs = new ArrayList<>(6);

        for (Direction dir : Direction.values()) {
            if (dir.getAxis() == prevAxis) {
                continue;
            }
            if (!sl.isEmptyBlock(curPos.relative(dir))) {
                continue;
            }
            fallbackDirs.add(dir);
            double component = switch (dir.getAxis()) {
                case X -> dx * dir.getStepX();
                case Y -> dy * dir.getStepY();
                case Z -> dz * dir.getStepZ();
            };
            if (component > 0.35) {
                closingDirs.add(dir);
            }
        }

        Direction chosen;
        if (!closingDirs.isEmpty()) {
            // Bias slightly toward the axis with largest remaining distance while preserving crisp unpredictable zigzags
            chosen = pickWeightedClosingDirection(closingDirs, dx, dy, dz);
        } else if (!fallbackDirs.isEmpty()) {
            chosen = fallbackDirs.get(this.random.nextInt(fallbackDirs.size()));
        } else {
            // Completely boxed in on perpendicular axes: pick best cardinal direction directly toward target
            chosen = Direction.getNearest(dx, dy, dz);
        }

        boolean turned = this.currentMoveDirection != null && chosen != this.currentMoveDirection;
        this.currentMoveDirection = chosen;

        // Compute short crisp leg duration (3..7 ticks) proportional to distance along chosen axis
        double axisDist = switch (chosen.getAxis()) {
            case X -> Math.abs(dx);
            case Y -> Math.abs(dy);
            case Z -> Math.abs(dz);
        };
        int idealSteps = Mth.clamp((int) Math.round((axisDist / CRUISE_SPEED) * 0.65), 3, 7);
        this.flightSteps = Math.max(3, idealSteps + this.random.nextInt(2));

        this.targetDeltaX = chosen.getStepX() * CRUISE_SPEED;
        this.targetDeltaY = chosen.getStepY() * CRUISE_SPEED;
        this.targetDeltaZ = chosen.getStepZ() * CRUISE_SPEED;

        // Crisp 90-degree corner spark & subtle metallic electric tick when pivoting!
        if (turned && this.lifeTicks > 3) {
            double cy = this.getY() + 0.21;
            if (this.isGuardShot()) {
                ValkyrieGuardEntity.GuardEffect.WHITE_BITS.send(sl, this.position().add(0, .21, 0), Vec3.ZERO, .26F, 6);
            } else {
                sl.sendParticles(WHITE_GOLD_DUST, this.getX(), cy, this.getZ(), 4, 0.08, 0.08, 0.08, 0.02);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), cy, this.getZ(), 2, 0.05, 0.05, 0.05, 0.03);
            }
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.35F, 1.85F + this.random.nextFloat() * 0.25F);
        }
    }

    private Direction pickWeightedClosingDirection(List<Direction> dirs, double dx, double dy, double dz) {
        if (dirs.size() == 1) {
            return dirs.get(0);
        }
        double totalWeight = 0.0;
        double[] weights = new double[dirs.size()];
        for (int i = 0; i < dirs.size(); i++) {
            Direction d = dirs.get(i);
            double axisGap = switch (d.getAxis()) {
                case X -> Math.abs(dx);
                case Y -> Math.abs(dy) * 1.15;
                case Z -> Math.abs(dz);
            };
            weights[i] = 0.6 + axisGap;
            totalWeight += weights[i];
        }
        double roll = this.random.nextDouble() * totalWeight;
        double acc = 0.0;
        for (int i = 0; i < dirs.size(); i++) {
            acc += weights[i];
            if (roll <= acc) {
                return dirs.get(i);
            }
        }
        return dirs.get(dirs.size() - 1);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        Entity owner = this.getOwner();
        if (owner instanceof ValkyrieGuardEntity guard) {
            return this.isDeflected() ? entity == guard : guard.canHitWithProjectile(entity) && super.canHitEntity(entity);
        }
        if (this.isDeflected()) {
            return entity == owner || entity instanceof RemasteredValkyrieQueenEntity;
        }
        return entity != owner && BossTargets.projectileCanHit(getOwner(), entity) && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.level().isClientSide()) {
            return;
        }
        Entity target = result.getEntity();
        if (this.isDeflected() && target instanceof RemasteredValkyrieQueenEntity queen) {
            queen.onDeflectedThunderOrbHit(this.damage * 1.85F);
            burstAndDiscard();
            return;
        }
        if (this.isDeflected() && target instanceof ValkyrieGuardEntity guard && target == this.getOwner()) {
            guard.hurt(this.damageSources().mobProjectile(this, null), this.damage * 1.5F);
            burstAndDiscard();
            return;
        }
        if (!this.isDeflected() && target != this.getOwner()) {
            LivingEntity attacker = this.getOwner() instanceof LivingEntity le ? le : null;
            target.hurt(this.damageSources().mobProjectile(this, attacker), this.damage);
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
        this.playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.85F, 1.55F);
        if (this.level() instanceof ServerLevel sl) {
            double cy = this.getY() + 0.21;
            if (this.isGuardShot()) {
                ValkyrieGuardEntity.GuardEffect.GOLD_BITS.send(sl, this.position().add(0, .21, 0), Vec3.ZERO, .68F, 6);
            } else {
                sl.sendParticles(YELLOW_GOLD_DUST, this.getX(), cy, this.getZ(), 12, 0.22, 0.22, 0.22, 0.09);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), cy, this.getZ(), 7, 0.18, 0.18, 0.18, 0.10);
            }
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putBoolean("Deflected", this.isDeflected());
        tag.putInt("Life", this.lifeTicks);
        tag.putBoolean("GuardShot", this.isGuardShot());
        tag.putInt("Steps", this.flightSteps);
        if (this.currentMoveDirection != null) {
            tag.putInt("Dir", this.currentMoveDirection.get3DDataValue());
        }
        if (this.targetUuid != null) tag.putUUID("TargetUuid", this.targetUuid);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.setDeflected(tag.getBoolean("Deflected"));
        this.lifeTicks = tag.getInt("Life");
        this.entityData.set(DATA_GUARD_SHOT, tag.getBoolean("GuardShot"));
        this.flightSteps = tag.getInt("Steps");
        if (tag.contains("Dir")) {
            this.currentMoveDirection = Direction.from3DDataValue(tag.getInt("Dir"));
            this.targetDeltaX = this.currentMoveDirection.getStepX() * CRUISE_SPEED;
            this.targetDeltaY = this.currentMoveDirection.getStepY() * CRUISE_SPEED;
            this.targetDeltaZ = this.currentMoveDirection.getStepZ() * CRUISE_SPEED;
        }
        if (tag.hasUUID("TargetUuid")) this.targetUuid = tag.getUUID("TargetUuid");
    }
}
