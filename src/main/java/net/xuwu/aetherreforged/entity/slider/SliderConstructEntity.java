package net.xuwu.aetherreforged.entity.slider;

import net.xuwu.aetherreforged.combat.BossTargets;
import com.aetherteam.aether.block.AetherBlocks;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Unified native Java entity driving all BossRush Slider (Boss 1) constructs, lasers,
 * rolling stones, turrets, energy balls, magic circles, earthshakers, phantom sliders, and falling stone pillars.
 * Replaces all original datapack ItemDisplay + ArmorStand + scoreboard chains with exact Java math.
 */
public class SliderConstructEntity extends Entity {
    public enum ConstructKind {
        BLUE_RAY(0),
        RED_RAY(1),
        ROLLING_STONE(2),
        IMPACT_WAVE(3),
        RAY_LAUNCHER(4),
        SWEEP_RAY(5),
        ENERGY_BALL(6),
        MAGIC_CIRCLE(7),
        VERTICAL_RED_RAY(8),
        FINAL_LAUNCHER(9),
        CAGE_RAY(10),
        ENERGY_FLOOR(11),
        EARTHSHAKER(12),
        VIRTUAL_SLIDER(13),
        FALLING_PERISTELE(14);

        private final int id;

        ConstructKind(int id) {
            this.id = id;
        }

        public int id() {
            return this.id;
        }

        public static ConstructKind byId(int id) {
            ConstructKind[] all = values();
            return (id >= 0 && id < all.length) ? all[id] : BLUE_RAY;
        }
    }

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SX =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SY =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SZ =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_PITCH =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TARGET_Y =
            SynchedEntityData.defineId(SliderConstructEntity.class, EntityDataSerializers.FLOAT);

    private static final DustColorTransitionOptions RED_TO_WHITE =
            new DustColorTransitionOptions(new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(1.0F, 1.0F, 1.0F), 2.0F);
    private static final DustParticleOptions RED_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.0F), 1.4F);

    @Nullable
    private UUID bossUuid;
    @Nullable
    private UUID parentConstructUuid;
    private float damage = 5.0F;
    private float yawSpeedDeg = 0.0F;
    private Vec3 moveDir = Vec3.ZERO;
    private boolean followBoss = false;
    private int quadrantIndex = -1;
    private double targetY = 0.0;
    private int subTimer = 0;

    // Smooth 60-240 FPS client-side interpolation state
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private int lerpSteps = 0;
    private boolean clientInterpInit = false;
    private int lastClientState = -1;
    private float oSX = 1.0F, cSX = 1.0F;
    private float oSY = 1.0F, cSY = 1.0F;
    private float oSZ = 1.0F, cSZ = 1.0F;
    private float oYaw = 0.0F, cYaw = 0.0F;
    private float oPitch = 0.0F, cPitch = 0.0F;
    private float oRoll = 0.0F, cRoll = 0.0F;

    public SliderConstructEntity(EntityType<? extends SliderConstructEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static SliderConstructEntity create(Level level, RemasteredSliderEntity boss, ConstructKind kind,
                                               Vec3 pos, int maxAge, float damage) {
        SliderConstructEntity e = new SliderConstructEntity(ModRegistries.SLIDER_CONSTRUCT.get(), level);
        e.bossUuid = boss.getUUID();
        e.damage = damage;
        e.setKind(kind);
        e.setMaxAge(maxAge);
        e.setPos(pos.x, pos.y, pos.z);
        return e;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_KIND, ConstructKind.BLUE_RAY.id());
        this.entityData.define(DATA_AGE, 0);
        this.entityData.define(DATA_MAX_AGE, 100);
        this.entityData.define(DATA_SX, 1.0F);
        this.entityData.define(DATA_SY, 1.0F);
        this.entityData.define(DATA_SZ, 1.0F);
        this.entityData.define(DATA_YAW, 0.0F);
        this.entityData.define(DATA_PITCH, 0.0F);
        this.entityData.define(DATA_ROLL, 0.0F);
        this.entityData.define(DATA_STATE, 0);
        this.entityData.define(DATA_TARGET_Y, 0.0F);
    }

    public ConstructKind getKind() { return ConstructKind.byId(this.entityData.get(DATA_KIND)); }
    public void setKind(ConstructKind k) { this.entityData.set(DATA_KIND, k.id()); }
    public int getAge() { return this.entityData.get(DATA_AGE); }
    public void setAge(int a) { this.entityData.set(DATA_AGE, a); }
    public int getMaxAge() { return this.entityData.get(DATA_MAX_AGE); }
    public void setMaxAge(int m) { this.entityData.set(DATA_MAX_AGE, m); }
    public float getScaleX() { return this.entityData.get(DATA_SX); }
    public float getScaleY() { return this.entityData.get(DATA_SY); }
    public float getScaleZ() { return this.entityData.get(DATA_SZ); }
    public void setScale(float x, float y, float z) {
        this.entityData.set(DATA_SX, x);
        this.entityData.set(DATA_SY, y);
        this.entityData.set(DATA_SZ, z);
    }
    public float getVisualYaw() { return this.entityData.get(DATA_YAW); }
    public void setVisualYaw(float y) { this.entityData.set(DATA_YAW, y); }
    public float getVisualPitch() { return this.entityData.get(DATA_PITCH); }
    public void setVisualPitch(float p) { this.entityData.set(DATA_PITCH, p); }
    public float getVisualRoll() { return this.entityData.get(DATA_ROLL); }
    public void setVisualRoll(float r) { this.entityData.set(DATA_ROLL, r); }
    public int getVisualState() { return this.entityData.get(DATA_STATE); }
    public void setVisualState(int s) { this.entityData.set(DATA_STATE, s); }

    @Nullable
    public UUID getBossUuid() { return this.bossUuid; }
    public void setParentConstruct(@Nullable UUID uuid) { this.parentConstructUuid = uuid; }
    public void setYawSpeedDeg(float deg) { this.yawSpeedDeg = deg; }
    public void setMoveDir(Vec3 dir) { this.moveDir = dir; }
    public void setFollowBoss(boolean follow) { this.followBoss = follow; }
    public void setQuadrantIndex(int q) { this.quadrantIndex = q; }
    public int getQuadrantIndex() { return this.quadrantIndex; }
    public void setTargetY(double y) {
        this.targetY = y;
        this.entityData.set(DATA_TARGET_Y, (float) y);
    }
    public double getSyncedTargetY() {
        return this.entityData.get(DATA_TARGET_Y);
    }
    public boolean isSolidPeristele() {
        return getKind() == ConstructKind.FALLING_PERISTELE && getVisualState() == 3;
    }

    public float getLerpedScaleX(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oSX, this.cSX) : this.getScaleX(); }
    public float getLerpedScaleY(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oSY, this.cSY) : this.getScaleY(); }
    public float getLerpedScaleZ(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oSZ, this.cSZ) : this.getScaleZ(); }
    public float getLerpedYaw(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oYaw, this.cYaw) : this.getVisualYaw(); }
    public float getLerpedPitch(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oPitch, this.cPitch) : this.getVisualPitch(); }
    public float getLerpedRoll(float pt) { return this.clientInterpInit ? Mth.lerp(pt, this.oRoll, this.cRoll) : this.getVisualRoll(); }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (this.tickCount <= 1 || this.distanceToSqr(x, y, z) > 36.0) {
            this.setPos(x, y, z);
            this.xo = x;
            this.yo = y;
            this.zo = z;
            this.lerpSteps = 0;
        } else {
            this.lerpX = x;
            this.lerpY = y;
            this.lerpZ = z;
            this.lerpSteps = 2;
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        return distanceSqr < 140.0 * 140.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (this.lerpSteps > 0) {
                double nx = this.getX() + (this.lerpX - this.getX()) / this.lerpSteps;
                double ny = this.getY() + (this.lerpY - this.getY()) / this.lerpSteps;
                double nz = this.getZ() + (this.lerpZ - this.getZ()) / this.lerpSteps;
                this.lerpSteps--;
                this.setPos(nx, ny, nz);
            }
            int st = this.getVisualState();
            if (!this.clientInterpInit || st != this.lastClientState) {
                this.clientInterpInit = true;
                this.lastClientState = st;
                this.oSX = this.cSX = this.getScaleX();
                this.oSY = this.cSY = this.getScaleY();
                this.oSZ = this.cSZ = this.getScaleZ();
                this.oYaw = this.cYaw = this.getVisualYaw();
                this.oPitch = this.cPitch = this.getVisualPitch();
                this.oRoll = this.cRoll = this.getVisualRoll();
            } else {
                this.oSX = this.cSX; this.cSX = this.getScaleX();
                this.oSY = this.cSY; this.cSY = this.getScaleY();
                this.oSZ = this.cSZ; this.cSZ = this.getScaleZ();
                this.oYaw = this.cYaw; this.cYaw = this.getVisualYaw();
                this.oPitch = this.cPitch; this.cPitch = this.getVisualPitch();
                this.oRoll = this.cRoll; this.cRoll = this.getVisualRoll();
            }
            return;
        }
        ServerLevel sl = (ServerLevel) this.level();
        int age = this.getAge() + 1;
        this.setAge(age);

        RemasteredSliderEntity boss = resolveBoss(sl);
        if (boss == null || !boss.isAlive() || !boss.isBossFight()) {
            if (getKind() != ConstructKind.IMPACT_WAVE || age > getMaxAge()) {
                this.discard();
                return;
            }
        }

        switch (getKind()) {
            case BLUE_RAY, RED_RAY -> tickRotatingOrSweepLaser(sl, boss, age);
            case ROLLING_STONE -> tickRollingStone(sl, boss, age);
            case IMPACT_WAVE -> tickImpactWave(sl, boss, age);
            case RAY_LAUNCHER -> tickRayLauncher(sl, boss, age);
            case SWEEP_RAY -> tickSweepRay(sl, boss, age);
            case ENERGY_BALL -> tickEnergyBall(sl, boss, age);
            case MAGIC_CIRCLE -> tickMagicCircle(sl, boss, age);
            case VERTICAL_RED_RAY -> tickVerticalRedRay(sl, boss, age);
            case FINAL_LAUNCHER -> tickFinalLauncher(sl, boss, age);
            case CAGE_RAY -> tickCageRay(sl, boss, age);
            case ENERGY_FLOOR -> tickEnergyFloor(age);
            case EARTHSHAKER -> tickEarthshaker(age);
            case VIRTUAL_SLIDER -> tickVirtualSlider(sl, boss, age);
            case FALLING_PERISTELE -> tickFallingPeristele(sl, boss, age);
        }

        if (age >= this.getMaxAge()) {
            this.discard();
        }
    }

    @Nullable
    private RemasteredSliderEntity resolveBoss(ServerLevel sl) {
        if (this.bossUuid == null) return null;
        Entity e = sl.getEntity(this.bossUuid);
        return e instanceof RemasteredSliderEntity slider ? slider : null;
    }

    private List<LivingEntity> getVictims(ServerLevel sl, @Nullable RemasteredSliderEntity boss, double radius) {
        if (boss != null) {
            return boss.getCachedArenaVictims();
        }
        return sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius, 8.0, radius),
                target -> BossTargets.canHit(boss, target));
    }

    private void tickRotatingOrSweepLaser(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (this.followBoss && boss != null) {
            this.setPos(boss.getX(), boss.getY() + 1.0, boss.getZ());
        }
        int max = this.getMaxAge();
        boolean isQuickCross = (max <= 10); // Ability 06 quick flash cross
        float thickness;
        if (isQuickCross) {
            thickness = age <= 3 ? age * 2.67F : Math.max(0.0F, (7 - age) * 2.67F);
        } else {
            if (age <= 10) {
                thickness = age * 0.8F;
            } else if (age >= max - 10) {
                thickness = Math.max(0.0F, (max - age) * 0.8F);
            } else {
                thickness = 8.0F;
            }
        }
        this.setScale(18.0F, thickness, thickness);
        // Keep square-prism beams crisply axis-aligned (roll = 0) instead of rolling diagonally.
        this.setVisualRoll(0.0F);

        // Rotate horizontal yaw during active sweep window (Ability 02: ticks 41..85)
        if (this.yawSpeedDeg != 0.0F && age >= 41 && age <= 85) {
            this.setVisualYaw(this.getVisualYaw() + this.yawSpeedDeg);
            if (boss != null && getVisualState() == 1) {
                boss.setVisualYaw(boss.getVisualYaw() + this.yawSpeedDeg);
            }
        }

        if (!isQuickCross && age >= 10 && age <= max - 10 && age % 6 == 0) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BEACON_DEACTIVATE, this.getSoundSource(), 1.2F, 0.5F);
        }
        if (isQuickCross && age == 3) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 1.2F, 2.0F);
        }

        // Exact beam segment damage (blue_ray/red_ray spans along local X axis: [-27..+27])
        boolean activeHit = isQuickCross ? (age == 3) : (age >= 10 && age <= max - 10);
        if (activeHit && thickness >= 1.5F) {
            double rad = Math.toRadians(this.getVisualYaw());
            Vec3 axis = new Vec3(Math.cos(rad), 0.0, Math.sin(rad));
            Vec3 a = this.position().subtract(axis.scale(26.0));
            Vec3 b = this.position().add(axis.scale(26.0));
            for (LivingEntity p : getVictims(sl, boss, 28.0)) {
                double dy = Math.abs((p.getY() + 0.9) - this.getY());
                if (dy <= 1.35) {
                    double dist = CombatGeometry.distanceToSegment(
                            new Vec3(a.x, 0, a.z), new Vec3(b.x, 0, b.z), new Vec3(p.getX(), 0, p.getZ()));
                    if (dist <= 0.95) {
                        p.hurt(boss != null ? boss.damageSources().indirectMagic(this, boss) : this.damageSources().magic(), this.damage);
                    }
                }
            }
        }
    }

    // --- 03-rolling_stone ---
    private void tickRollingStone(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (age <= 20) {
            this.setPos(this.getX(), this.getY() + 0.525, this.getZ());
        } else if (age >= 30 && age <= 75) {
            int hop = (age - 30) % 6;
            double dy = (hop < 3) ? 0.069 : -0.069;
            this.setPos(this.getX() + this.moveDir.x * 0.6, this.getY() + dy, this.getZ() + this.moveDir.z * 0.6);
            this.setVisualPitch(this.getVisualPitch() + 15.0F);
            if (hop == 3) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.STONE_BREAK, this.getSoundSource(), 0.7F, 1.0F);
            }
            // Collide with Boss Slider -> shatter into carved stone debris!
            if (boss != null && this.position().distanceToSqr(boss.getX(), boss.getY() + 0.8, boss.getZ()) <= 2.4 * 2.4) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, AetherBlocks.CARVED_STONE.get().defaultBlockState()),
                        this.getX(), this.getY() + 0.5, this.getZ(), 18, 0.3, 0.3, 0.3, 0.1);
                sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.STONE_BREAK, this.getSoundSource(), 1.0F, 0.9F);
                this.discard();
                return;
            }
            // Damage players
            for (LivingEntity p : getVictims(sl, boss, 2.0)) {
                if (p.distanceToSqr(this.getX(), this.getY(), this.getZ()) <= 1.25 * 1.25) {
                    p.hurt(boss != null ? boss.damageSources().mobAttack(boss) : this.damageSources().generic(), this.damage);
                }
            }
        } else if (age > 75) {
            this.setPos(this.getX() + this.moveDir.x * 0.1, this.getY() - 0.9, this.getZ() + this.moveDir.z * 0.1);
        }
    }

    // --- 05-jump / 09 / 10 slider_impart shockwave ring ---
    private void tickImpactWave(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        boolean isSmall = (this.getVisualState() == 1); // Earthshaker quadrant wave
        float maxScale = isSmall ? 8.5F : 28.0F;
        float progress = Math.min(1.0F, (float) age / Math.max(1, this.getMaxAge() - 1));
        float sc = 1.0F + progress * maxScale;
        this.setScale(sc, 1.0F, sc);

        if (!isSmall && age == 3) {
            for (LivingEntity p : getVictims(sl, boss, 26.0)) {
                if (!p.isAlive() || Math.abs(p.getX() - this.getX()) > 26.5 || Math.abs(p.getZ() - this.getZ()) > 26.5) continue;
                // Grounded check: players jumping above the shockwave safely dodge!
                if (p.onGround() || Math.abs(p.getY() - this.getY()) < 0.85) {
                    p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().fall().typeHolder(), this, boss), this.damage);
                    p.push(0.0, 0.38, 0.0);
                    p.hurtMarked = true;
                }
            }
        }
        if (isSmall && age == 3) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.3F, 1.5F);
        }
    }

    // --- 07-ray-launcher ---
    private void tickRayLauncher(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (age <= 40) {
            this.setPos(this.getX(), this.getY() + 0.25, this.getZ());
        } else if (age == 60 && boss != null) {
            SliderConstructEntity ray = create(sl, boss, ConstructKind.SWEEP_RAY, this.position(), 90, this.damage);
            ray.setParentConstruct(this.getUUID());
            ray.setVisualYaw(this.getVisualYaw());
            ray.setMoveDir(this.moveDir);
            // Launcher muzzles sit at +-1.40 blocks along local X; red_ray half-length is 1.50 -> sx=0.96 spans muzzle-to-muzzle!
            ray.setScale(0.96F, 0.0F, 0.0F);
            sl.addFreshEntity(ray);
        } else if (age >= 81 && age <= 140) {
            this.setPos(this.getX() + this.moveDir.x * 0.5, this.getY(), this.getZ() + this.moveDir.z * 0.5);
        } else if (age >= 160 && age <= 200) {
            this.setPos(this.getX(), this.getY() - 0.25, this.getZ());
        }
    }

    // --- 07-2 sweeping corridor laser ---
    private void tickSweepRay(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        float thick;
        if (age <= 10) thick = age * 0.4F;
        else if (age >= 80) thick = Math.max(0.0F, (90 - age) * 0.4F);
        else thick = 4.0F;
        // Exact muzzle-to-muzzle length (0.96 * 1.50 = +-1.44 blocks, snugly seated inside both turret bores!)
        this.setScale(0.96F, thick, thick);

        if (age == 5) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BEACON_DEACTIVATE, this.getSoundSource(), 1.1F, 0.67F);
        }
        // Lock directly onto parent RAY_LAUNCHER's exact same-tick coordinates so beam NEVER lags or drifts!
        Entity parent = (this.parentConstructUuid != null) ? sl.getEntity(this.parentConstructUuid) : null;
        if (parent instanceof SliderConstructEntity launcher && launcher.isAlive()) {
            this.setPos(launcher.getX(), launcher.getY(), launcher.getZ());
            this.setVisualYaw(launcher.getVisualYaw());
        } else if (age >= 21 && age <= 80) {
            this.setPos(this.getX() + this.moveDir.x * 0.5, this.getY(), this.getZ() + this.moveDir.z * 0.5);
        }
        if (age >= 10 && age <= 80) {
            // Lateral beam axis perpendicular to moveDir (muzzle-to-muzzle corridor)
            Vec3 lat = new Vec3(-this.moveDir.z, 0.0, this.moveDir.x);
            Vec3 a = this.position().subtract(lat.scale(1.45));
            Vec3 b = this.position().add(lat.scale(1.45));
            for (LivingEntity p : getVictims(sl, boss, 4.0)) {
                double dy = Math.abs((p.getY() + 0.8) - this.getY());
                if (dy <= 1.5) {
                    double dist = CombatGeometry.distanceToSegment(
                            new Vec3(a.x, 0, a.z), new Vec3(b.x, 0, b.z), new Vec3(p.getX(), 0, p.getZ()));
                    if (dist <= 1.1) {
                        p.hurt(boss != null ? boss.damageSources().indirectMagic(this, boss) : this.damageSources().magic(), this.damage);
                    }
                }
            }
        }
    }

    // --- 08-energy_ball (Phase 2 crimson plasma orb) ---
    private void tickEnergyBall(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (age >= 60) {
            this.setPos(this.getX() + this.moveDir.x * 0.5, this.getY(), this.getZ() + this.moveDir.z * 0.5);
            if (age % 2 == 0) {
                sl.sendParticles(RED_DUST, this.getX(), this.getY(), this.getZ(), 2, 0.14, 0.14, 0.14, 0.0);
            }
        } else if (age % 4 == 0) {
            sl.sendParticles(RED_TO_WHITE, this.getX(), this.getY(), this.getZ(), 2, 0.18, 0.18, 0.18, 0.0);
        }
        for (LivingEntity p : getVictims(sl, boss, 2.0)) {
            double hDistSq = (p.getX() - this.getX()) * (p.getX() - this.getX())
                    + (p.getZ() - this.getZ()) * (p.getZ() - this.getZ());
            if (hDistSq <= 0.85 * 0.85 && Math.abs((p.getY() + 0.8) - this.getY()) <= 1.35) {
                p.hurt(boss != null ? boss.damageSources().indirectMagic(this, boss) : this.damageSources().magic(), this.damage);
            }
        }
    }

    // --- 09-magic-circle ---
    private void tickMagicCircle(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        float sc = Math.min(3.0F, age * 0.1F);
        this.setScale(sc, 1.0F, sc);
        this.setVisualYaw(this.getVisualYaw() + 2.0F);
        if (age == 40 && boss != null) {
            SliderConstructEntity beam = create(sl, boss, ConstructKind.VERTICAL_RED_RAY,
                    this.position(), 31, this.damage);
            beam.setScale(0.0F, 20.0F, 0.0F);
            sl.addFreshEntity(beam);
        }
    }

    // --- 09-2 vertical crimson pillar ---
    private void tickVerticalRedRay(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        float w;
        if (age <= 5) w = age * 0.4F;
        else if (age <= 20) w = 2.0F;
        else w = Math.max(0.0F, (30 - age) * 0.2F);
        this.setScale(w, 20.0F, w);
        // Smooth gentle spin in sync with the floor magic circle instead of jittering 45 deg/tick.
        this.setVisualYaw(this.getVisualYaw() + 2.0F);
        if (age == 10) {
            sl.sendParticles(RED_TO_WHITE, this.getX(), this.getY() + 0.5, this.getZ(), 28, 0.9, 0.4, 0.9, 0.0);
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 0.9F, 1.1F);
        }
        if (age >= 10 && age <= 20) {
            for (LivingEntity p : getVictims(sl, boss, 3.0)) {
                double dx = p.getX() - this.getX();
                double dz = p.getZ() - this.getZ();
                if (dx * dx + dz * dz <= 1.45 * 1.45 && p.getY() >= this.getY() - 1.0 && p.getY() <= this.getY() + 18.0) {
                    p.hurt(boss != null ? boss.damageSources().indirectMagic(this, boss) : this.damageSources().magic(), this.damage);
                }
            }
        }
    }

    // --- 10-final-ability corner launcher ---
    private void tickFinalLauncher(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (age <= 23) {
            this.setPos(this.getX(), this.getY() + 0.5, this.getZ());
        } else if (age >= 71 && age <= 110) {
            this.setPos(this.getX() + this.moveDir.x * 0.2, this.getY(), this.getZ() + this.moveDir.z * 0.2);
        } else if (age >= 341 && age <= 380) {
            this.setPos(this.getX() - this.moveDir.x * 0.2, this.getY(), this.getZ() - this.moveDir.z * 0.2);
        } else if (age >= 390 && age <= 420) {
            this.setPos(this.getX(), this.getY() - 0.5, this.getZ());
        }
    }

    // --- 10-2 perimeter cage laser ---
    private void tickCageRay(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        int max = this.getMaxAge();
        float thick;
        if (age <= 10) thick = age * 0.42F;
        else if (age >= max - 10) thick = Math.max(0.0F, (max - age) * 0.42F);
        else thick = 4.2F;

        if (age == 3) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BEACON_ACTIVATE, this.getSoundSource(), 1.1F, 0.5F);
        }
        // Exact lockstep with FINAL_LAUNCHER (spawned 50 ticks earlier: moves inward at 71..110 -> cage age 21..60;
        // retracts outward at 341..380 -> cage age 291..330) with exact diagonal axis component 0.2 / sqrt(2) = 0.14142136!
        final double stepPerAxis = 0.2 / Math.sqrt(2.0);
        if (age >= 21 && age <= 60) {
            this.setPos(this.getX() + this.moveDir.x * stepPerAxis, this.getY(), this.getZ() + this.moveDir.z * stepPerAxis);
        } else if (age >= 291 && age <= 330) {
            this.setPos(this.getX() - this.moveDir.x * stepPerAxis, this.getY(), this.getZ() - this.moveDir.z * stepPerAxis);
        }

        // Dynamically size beam length to connect muzzle-to-muzzle between the 4 corner FINAL_LAUNCHERs!
        double halfSpan;
        if (age <= 20) {
            halfSpan = 14.0;
        } else if (age <= 60) {
            halfSpan = 14.0 - (age - 20) * stepPerAxis;
        } else if (age <= 290) {
            halfSpan = 14.0 - 40.0 * stepPerAxis;
        } else if (age <= 330) {
            halfSpan = (14.0 - 40.0 * stepPerAxis) + (age - 290) * stepPerAxis;
        } else {
            halfSpan = 14.0;
        }
        float lenScale = (float) Math.max(0.5, (halfSpan - 0.50) / 1.5);
        this.setScale(lenScale, thick, thick);

        if (age >= 10 && age <= max - 10) {
            double rad = Math.toRadians(this.getVisualYaw());
            Vec3 axis = new Vec3(Math.cos(rad), 0.0, Math.sin(rad));
            double hitHalf = Math.max(1.0, halfSpan - 0.4);
            Vec3 a = this.position().subtract(axis.scale(hitHalf));
            Vec3 b = this.position().add(axis.scale(hitHalf));
            for (LivingEntity p : getVictims(sl, boss, 16.0)) {
                if (Math.abs((p.getY() + 0.8) - this.getY()) <= 1.5) {
                    double dist = CombatGeometry.distanceToSegment(
                            new Vec3(a.x, 0, a.z), new Vec3(b.x, 0, b.z), new Vec3(p.getX(), 0, p.getZ()));
                    if (dist <= 0.85) {
                        p.hurt(boss != null ? boss.damageSources().indirectMagic(this, boss) : this.damageSources().magic(), this.damage);
                    }
                }
            }
        }
    }

    // --- 10-3 memory quadrant glowing floor ---
    private void tickEnergyFloor(int age) {
        if (this.subTimer > 0) {
            this.subTimer--;
            this.setVisualState(1); // Light Blue (SAFE flash!)
        } else {
            this.setVisualState(0); // Red (default danger!)
        }
    }

    public void flashSafeBlue(int ticks) {
        this.subTimer = ticks;
        this.setVisualState(1);
    }

    // --- 10-4 earthshaker pylon ---
    private void tickEarthshaker(int age) {
        if (age <= 22) {
            this.setPos(this.getX(), this.getY() + 0.5, this.getZ());
        } else if (age >= 250 && age <= 270) {
            this.setPos(this.getX(), this.getY() - 0.5, this.getZ());
        }
    }

    // --- 11-lateral_propulsion phantom slider ---
    private void tickVirtualSlider(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        int max = this.getMaxAge();
        if (age <= 20) {
            this.setVisualState(0); // Hologram rising
            this.setScale(2.01F, age * 0.1F, 2.01F);
        } else if (age < max - 12) {
            if (age == 30) {
                this.setVisualState(1); // Materialize into Critical Phantom Slider!
                this.setScale(2.0F, 2.0F, 2.0F);
            }
            if (age >= 60) {
                // Exact BossRush 70-tick zigzag sweep loop: fwd 30 -> strafe 5 -> rev 30 -> strafe back 5
                int cycle = (age - 60) % 70;
                Vec3 fwd = this.moveDir;
                Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
                if (cycle < 30) {
                    this.setPos(this.getX() + fwd.x * 0.8, this.getY(), this.getZ() + fwd.z * 0.8);
                } else if (cycle < 35) {
                    this.setPos(this.getX() + right.x * 0.4, this.getY(), this.getZ() + right.z * 0.4);
                } else if (cycle < 65) {
                    this.setPos(this.getX() - fwd.x * 0.8, this.getY(), this.getZ() - fwd.z * 0.8);
                } else {
                    this.setPos(this.getX() - right.x * 0.4, this.getY(), this.getZ() - right.z * 0.4);
                }
                // Contact damage
                for (LivingEntity p : getVictims(sl, boss, 2.5)) {
                    double dx = Math.abs(p.getX() - this.getX());
                    double dz = Math.abs(p.getZ() - this.getZ());
                    if (dx <= 1.1 && dz <= 1.1 && Math.abs((p.getY() + 0.8) - this.getY()) <= 1.4) {
                        p.hurt(boss != null ? boss.damageSources().mobAttack(boss) : this.damageSources().generic(), this.damage);
                    }
                }
            }
        } else {
            this.setVisualState(0); // Dissolve back into shrinking crimson hologram!
            float rem = Math.max(0.0F, (max - age) * 0.18F);
            this.setScale(2.01F, rem, 2.01F);
        }
    }

    // --- 12-peristele falling carved stone pillar ---
    private void tickFallingPeristele(ServerLevel sl, @Nullable RemasteredSliderEntity boss, int age) {
        if (age <= 10) {
            this.setVisualState(0); // Expanding floor magic circle
            float sc = age * 0.3F;
            this.setScale(sc, 0.78F, sc);
        } else if (age <= 25) {
            this.setVisualState(1); // Inner crimson impact warning square
            float sc = Math.min(2.0F, (age - 10) * 0.2F);
            this.setScale(sc, 0.05F, sc);
        } else if (age <= 45) {
            if (age == 26) {
                this.setVisualState(2); // Giant falling Aether stone pillar!
                this.setScale(8.0F, 8.0F, 8.0F);
                this.setPos(this.getX(), this.targetY + 20.0, this.getZ());
            } else {
                this.setPos(this.getX(), Math.max(this.targetY, this.getY() - 1.0), this.getZ());
            }
        } else if (age == 46) {
            this.setVisualState(3); // Grounded impact obstacle!
            this.setPos(this.getX(), this.targetY, this.getZ());
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 1.2F, 0.6F);
            boolean overAir = sl.isEmptyBlock(this.blockPosition().below());
            if (overAir) {
                sl.sendParticles(RED_DUST, this.getX(), this.getY() + 0.3, this.getZ(), 36, 0.8, 0.2, 0.8, 0.0);
            } else {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, AetherBlocks.CARVED_STONE.get().defaultBlockState()),
                        this.getX(), this.getY() + 0.4, this.getZ(), 65, 0.8, 0.6, 0.8, 0.15);
            }
            for (LivingEntity p : getVictims(sl, boss, 2.6)) {
                double dx = p.getX() - this.getX();
                double dz = p.getZ() - this.getZ();
                if (dx * dx + dz * dz <= 1.5 * 1.5 && Math.abs(p.getY() - this.getY()) <= 3.0) {
                    p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().fall().typeHolder(), this, boss), this.damage);
                    p.push(dx * 0.4, 0.28, dz * 0.4);
                    p.hurtMarked = true;
                }
            }
        } else if (age <= 57) {
            // Solid pillar obstacle for 11 ticks — gently deflects players trying to walk through it
            for (LivingEntity p : getVictims(sl, boss, 2.2)) {
                double dx = p.getX() - this.getX();
                double dz = p.getZ() - this.getZ();
                double dSq = dx * dx + dz * dz;
                if (dSq > 0.001 && dSq < 1.35 * 1.35 && Math.abs(p.getY() - this.getY()) <= 4.0) {
                    double d = Math.sqrt(dSq);
                    p.push((dx / d) * 0.25, 0.0, (dz / d) * 0.25);
                    p.hurtMarked = true;
                }
            }
        } else {
            this.setVisualState(4); // Retract smoothly upward!
            this.setPos(this.getX(), this.getY() + 1.0, this.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.setKind(ConstructKind.byId(tag.getInt("Kind")));
        this.setAge(tag.getInt("Age"));
        this.setMaxAge(tag.getInt("MaxAge"));
        this.setScale(tag.getFloat("SX"), tag.getFloat("SY"), tag.getFloat("SZ"));
        this.setVisualYaw(tag.getFloat("VYaw"));
        this.setVisualPitch(tag.getFloat("VPitch"));
        this.setVisualRoll(tag.getFloat("VRoll"));
        this.setVisualState(tag.getInt("VState"));
        if (tag.contains("TargetY")) {
            this.setTargetY(tag.getDouble("TargetY"));
        }
        if (tag.hasUUID("BossUuid")) this.bossUuid = tag.getUUID("BossUuid");
        if (tag.hasUUID("ParentConstruct")) this.parentConstructUuid = tag.getUUID("ParentConstruct");
        this.damage = tag.getFloat("Damage");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Kind", this.getKind().id());
        tag.putInt("Age", this.getAge());
        tag.putInt("MaxAge", this.getMaxAge());
        tag.putFloat("SX", this.getScaleX());
        tag.putFloat("SY", this.getScaleY());
        tag.putFloat("SZ", this.getScaleZ());
        tag.putFloat("VYaw", this.getVisualYaw());
        tag.putFloat("VPitch", this.getVisualPitch());
        tag.putFloat("VRoll", this.getVisualRoll());
        tag.putInt("VState", this.getVisualState());
        tag.putDouble("TargetY", this.targetY);
        if (this.bossUuid != null) tag.putUUID("BossUuid", this.bossUuid);
        if (this.parentConstructUuid != null) tag.putUUID("ParentConstruct", this.parentConstructUuid);
        tag.putFloat("Damage", this.damage);
    }
}
