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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.network.ModNetworking;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Versatile celestial crescent construct spawned by Astral Lunaris:
 * - MODE_CRESCENT_WAVE (0): Sweeping wide horizontal/diagonal razor crescent light blade skimming across the Mirror Sea.
 * - MODE_MOON_CHAKRAM (1): Colossal astral crescent boomerang blade sweeping smoothly across the arena.
 * - MODE_FALLING_MOON (2): Colossal descending Phantom Eclipse Moon summoned during Total Eclipse.
 *
 * All curved/non-linear trajectories (Chakram & Falling Moon) run strictly server-side and smoothly
 * interpolate via client lerpTo so there is ZERO client-server teleport twitching!
 */
public class LunarCrescentWaveEntity extends Entity {
    public static final int MODE_CRESCENT_WAVE = 0;
    public static final int MODE_MOON_CHAKRAM = 1;
    public static final int MODE_FALLING_MOON = 2;
    public static final int MODE_TWIN_FULL_MOON = 3;
    public static final int MODE_TWIN_DARK_MOON = 4;
    public static final int MODE_ORBITAL_SATELLITE = 5;

    public static final int BLADE_LOW_JUMP = 0;
    public static final int BLADE_VERTICAL_SIDESTEP = 1;
    public static final int BLADE_HIGH_CROUCH = 2;

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(LunarCrescentWaveEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(LunarCrescentWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_RADIUS =
            SynchedEntityData.defineId(LunarCrescentWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
            SynchedEntityData.defineId(LunarCrescentWaveEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BLADE_STYLE =
            SynchedEntityData.defineId(LunarCrescentWaveEntity.class, EntityDataSerializers.INT);

    @Nullable
    private UUID ownerUuid;
    private float damage = 12.0F;
    private int maxLife = 48;

    // Server-side boomerang arc state (MODE_MOON_CHAKRAM)
    private Vec3 arcOrigin = Vec3.ZERO;
    private Vec3 arcForward = new Vec3(0, 0, 1);
    private Vec3 arcRight = new Vec3(1, 0, 0);
    private double arcOutDist = 22.0;
    private double arcSideSpan = 11.5;
    private double floorY = 64.0;

    // Server-side Falling Phantom Moon / Twin Moons state
    private double fallStartY = 90.0;
    private double fallEndY = 67.5;
    private int twinHoverTicks = 14;
    private int twinPlungeTicks = 12;

    // Server-side Orbital Satellite Ring (朔望星轨 · 环绕卫星阵) state
    private double orbitAngle = 0.0;
    private double orbitMaxRadius = 18.0;
    private double orbitAngSpeed = 0.115;
    private int orbitSlot = 0;
    private float collapseBurstRadius = 9.5F;
    private float collapseBurstDamage = 11.5F;

    // Client-side smooth position & radius interpolation state (prevents twitching!)
    private int clientLerpSteps = 0;
    private double clientLerpX;
    private double clientLerpY;
    private double clientLerpZ;
    private float prevVisualRadius = 3.2F;
    private boolean hasPrevRadius = false;

    private final Set<UUID> struckOnce = new HashSet<>();
    private final Map<UUID, Integer> chakramHitCooldown = new HashMap<>();

    public LunarCrescentWaveEntity(EntityType<? extends LunarCrescentWaveEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public void initCrescentWave(LivingEntity owner, Vec3 origin, Vec3 horizDir, float rollDeg,
                                 float radius, float dmg, double waterY, boolean phaseTwo) {
        initCrescentWave(owner, origin, horizDir, rollDeg, radius, dmg, waterY, phaseTwo, BLADE_LOW_JUMP, 0.96);
    }

    public void initCrescentWave(LivingEntity owner, Vec3 origin, Vec3 horizDir, float rollDeg,
                                 float radius, float dmg, double waterY, boolean phaseTwo,
                                 int bladeStyle, double speed) {
        this.ownerUuid = owner.getUUID();
        this.damage = dmg;
        this.maxLife = 54;
        this.floorY = waterY;
        this.entityData.set(DATA_MODE, MODE_CRESCENT_WAVE);
        this.entityData.set(DATA_ROLL, rollDeg);
        this.entityData.set(DATA_RADIUS, radius);
        this.entityData.set(DATA_PHASE2, phaseTwo);
        this.entityData.set(DATA_BLADE_STYLE, bladeStyle);

        Vec3 dir = new Vec3(horizDir.x, 0.0, horizDir.z);
        if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90.0F;
        setPos(origin.x, origin.y, origin.z);
        setYRot(yaw);
        this.yRotO = yaw;
        setDeltaMovement(dir.scale(speed));
    }

    public void initMoonChakram(LivingEntity owner, Vec3 origin, Vec3 forwardDir, double outDist, double sideSpan,
                                float dmg, int durationTicks, double waterY) {
        this.ownerUuid = owner.getUUID();
        this.damage = dmg;
        this.maxLife = Math.max(24, durationTicks);
        this.floorY = waterY;
        this.arcOrigin = origin;
        Vec3 fwd = new Vec3(forwardDir.x, 0.0, forwardDir.z);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        this.arcForward = fwd.normalize();
        this.arcRight = new Vec3(-arcForward.z, 0.0, arcForward.x);
        this.arcOutDist = outDist;
        this.arcSideSpan = sideSpan;

        this.entityData.set(DATA_MODE, MODE_MOON_CHAKRAM);
        this.entityData.set(DATA_ROLL, 0.0F);
        this.entityData.set(DATA_RADIUS, 4.8F);
        this.entityData.set(DATA_PHASE2, true);
        setPos(origin.x, waterY + 0.72, origin.z);
        setDeltaMovement(Vec3.ZERO);
    }

    public void initFallingMoon(LivingEntity owner, double cx, double startY, double endY, double cz, int descentTicks) {
        this.ownerUuid = owner.getUUID();
        this.maxLife = descentTicks + 12;
        this.fallStartY = startY;
        this.fallEndY = endY;
        this.floorY = endY - 3.5;
        this.entityData.set(DATA_MODE, MODE_FALLING_MOON);
        this.entityData.set(DATA_ROLL, 0.0F);
        this.entityData.set(DATA_RADIUS, 3.6F);
        this.entityData.set(DATA_PHASE2, true);
        setPos(cx, startY, cz);
        setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Summons one of the Twin Moons (Ice-Blue Full Moon or Violet-Gold Dark Moon) for Rellana-style Twin Moon slams:
     * smoothly swells while hovering high overhead for {@code hoverTicks}, then plunges swiftly into the Mirror Sea over {@code plungeTicks}.
     */
    public void initTwinMoon(LivingEntity owner, double cx, double startY, double endY, double cz,
                             int hoverTicks, int plungeTicks, boolean darkMoon) {
        this.ownerUuid = owner.getUUID();
        this.twinHoverTicks = Math.max(4, hoverTicks);
        this.twinPlungeTicks = Math.max(4, plungeTicks);
        this.maxLife = this.twinHoverTicks + this.twinPlungeTicks + 6;
        this.fallStartY = startY;
        this.fallEndY = endY;
        this.floorY = endY - 2.6;
        this.entityData.set(DATA_MODE, darkMoon ? MODE_TWIN_DARK_MOON : MODE_TWIN_FULL_MOON);
        this.entityData.set(DATA_ROLL, 0.0F);
        this.entityData.set(DATA_RADIUS, 0.85F);
        this.entityData.set(DATA_PHASE2, darkMoon);
        setPos(cx, startY, cz);
        setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Summons a mini Dual-Layer Shader Moon Cube satellite that spirals outward around the Boss, pauses &amp; flashes at apogee,
     * reverses orbit spiraling inward, and triggers a synchronized convergence shockwave on collapse!
     */
    public void initOrbitalSatellite(LivingEntity owner, double startAngle, double maxRadius, double angSpeed,
                                     int slot, int totalTicks, float contactDmg, float burstRadius, float burstDmg,
                                     double waterY, boolean darkVariant) {
        this.ownerUuid = owner.getUUID();
        this.arcOrigin = owner.position();
        this.orbitAngle = startAngle;
        this.orbitMaxRadius = maxRadius;
        this.orbitAngSpeed = angSpeed;
        this.orbitSlot = slot;
        this.maxLife = Math.max(44, totalTicks);
        this.damage = contactDmg;
        this.collapseBurstRadius = burstRadius;
        this.collapseBurstDamage = burstDmg;
        this.floorY = waterY;
        this.entityData.set(DATA_MODE, MODE_ORBITAL_SATELLITE);
        this.entityData.set(DATA_ROLL, slot * 45.0F);
        this.entityData.set(DATA_RADIUS, 0.35F);
        this.entityData.set(DATA_PHASE2, darkVariant);
        double sx = owner.getX() + Math.cos(startAngle) * 2.6;
        double sz = owner.getZ() + Math.sin(startAngle) * 2.6;
        setPos(sx, waterY + 1.35, sz);
        setDeltaMovement(Vec3.ZERO);
    }

    public void shatterMidAir() {
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.0F, 0.65F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 2.0F, 0.9F);
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 90, 3.8, 3.8, 3.8, 0.24);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(), getZ(), 2, 1.5, 1.5, 1.5, 0.0);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    position(), position(), 22.0F, 18, 0xFFD488FF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position(), position(), 6.8F, 24, 0xFFE29CFF);
        }
        discard();
    }

    public void detonateImpact() {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), floorY + 1.2, getZ(), 120, 6.0, 2.5, 6.0, 0.28);
            sl.sendParticles(ParticleTypes.SPLASH, getX(), floorY + 0.5, getZ(), 100, 8.0, 1.2, 8.0, 0.22);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    new Vec3(getX(), floorY + 1.4, getZ()), new Vec3(getX(), floorY + 1.4, getZ()), 8.0F, 24, 0xFFD88CFF);
        }
        discard();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_MODE, MODE_CRESCENT_WAVE);
        this.entityData.define(DATA_ROLL, 0.0F);
        this.entityData.define(DATA_RADIUS, 3.2F);
        this.entityData.define(DATA_PHASE2, false);
        this.entityData.define(DATA_BLADE_STYLE, BLADE_LOW_JUMP);
    }

    public int getBladeStyle() {
        return entityData.get(DATA_BLADE_STYLE);
    }

    public int getMode() {
        return entityData.get(DATA_MODE);
    }

    public float getRollDeg() {
        return entityData.get(DATA_ROLL);
    }

    public float getVisualRadius() {
        return entityData.get(DATA_RADIUS);
    }

    public boolean isPhaseTwo() {
        return entityData.get(DATA_PHASE2);
    }

    public float getInterpolatedRadius(float partialTick) {
        float cur = getVisualRadius();
        if (!hasPrevRadius) return cur;
        return Mth.lerp(partialTick, prevVisualRadius, cur);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        this.clientLerpX = x;
        this.clientLerpY = y;
        this.clientLerpZ = z;
        this.clientLerpSteps = Math.max(2, steps);
        if (getMode() == MODE_CRESCENT_WAVE) {
            setYRot(yRot);
        }
    }

    @Override
    public void tick() {
        float currentR = getVisualRadius();
        if (!hasPrevRadius) {
            prevVisualRadius = currentR;
            hasPrevRadius = true;
        } else {
            prevVisualRadius = currentR;
        }

        super.tick();

        if (level().isClientSide()) {
            tickClient();
            return;
        }

        if (tickCount > maxLife) {
            discard();
            return;
        }
        int mode = getMode();
        if (mode == MODE_CRESCENT_WAVE) {
            tickCrescentWave();
        } else if (mode == MODE_MOON_CHAKRAM) {
            tickMoonChakram();
        } else if (mode == MODE_FALLING_MOON) {
            tickFallingMoon();
        } else if (mode == MODE_TWIN_FULL_MOON || mode == MODE_TWIN_DARK_MOON) {
            tickTwinMoon();
        } else if (mode == MODE_ORBITAL_SATELLITE) {
            tickOrbitalSatellite();
        }
    }

    private void tickClient() {
        int mode = getMode();
        if (clientLerpSteps > 0) {
            double inv = 1.0 / (double) clientLerpSteps;
            double nx = Mth.lerp(inv, getX(), clientLerpX);
            double ny = Mth.lerp(inv, getY(), clientLerpY);
            double nz = Mth.lerp(inv, getZ(), clientLerpZ);
            clientLerpSteps--;
            setPos(nx, ny, nz);
        } else if (mode == MODE_CRESCENT_WAVE) {
            Vec3 vel = getDeltaMovement();
            setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
        }
    }

    private void tickCrescentWave() {
        Vec3 vel = getDeltaMovement();
        setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);

        if (level() instanceof ServerLevel sl) {
            float r = getVisualRadius();
            int style = getBladeStyle();
            Vec3 fwd = new Vec3(vel.x, 0.0, vel.z);
            if (fwd.lengthSqr() < 1e-5) {
                fwd = Vec3.directionFromRotation(0.0F, getYRot());
            } else {
                fwd = fwd.normalize();
            }
            if (tickCount % 2 == 0) {
                if (style == BLADE_VERTICAL_SIDESTEP) {
                    for (int k = -2; k <= 2; k++) {
                        double ang = k * 0.45;
                        double ay = getY() + 0.82 + Math.sin(ang) * r;
                        double along = Math.cos(ang) * r;
                        sl.sendParticles(ParticleTypes.END_ROD, getX() + fwd.x * along, ay, getZ() + fwd.z * along,
                                1, 0.12, 0.12, 0.12, 0.01);
                    }
                    sl.sendParticles(ParticleTypes.SPLASH, getX() + fwd.x * r * 0.65, floorY + 0.12, getZ() + fwd.z * r * 0.65,
                            3, 0.25, 0.08, 0.25, 0.05);
                } else {
                    for (int k = -4; k <= 4; k++) {
                        double ang = k * 0.28;
                        double cos = Math.cos(ang), sin = Math.sin(ang);
                        double ax = getX() + (fwd.x * cos - fwd.z * sin) * r;
                        double az = getZ() + (fwd.x * sin + fwd.z * cos) * r;
                        sl.sendParticles(ParticleTypes.END_ROD, ax, getY() + 0.82, az, 1, 0.15, 0.08, 0.15, 0.01);
                        if (style == BLADE_LOW_JUMP && (k % 2 == 0)) {
                            sl.sendParticles(ParticleTypes.SPLASH, ax, floorY + 0.12, az, 2, 0.25, 0.08, 0.25, 0.05);
                        }
                    }
                }
            }

            AABB box = new AABB(getX() - r - 1.5, floorY - 1.0, getZ() - r - 1.5,
                    getX() + r + 1.5, getY() + r + 2.5, getZ() + r + 1.5);
            Entity owner = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
            float rollRad = (float) Math.toRadians(getRollDeg());

            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
                if (struckOnce.contains(e.getUUID())) continue;
                double dx = e.getX() - getX();
                double dz = e.getZ() - getZ();
                double lat = (fwd.z * dx - fwd.x * dz);

                if (style == BLADE_VERTICAL_SIDESTEP) {
                    // Razor-thin vertical crescent guillotine: sidestep left/right to dodge!
                    if (Math.abs(lat) > 0.90) continue;
                    double along = dx * fwd.x + dz * fwd.z;
                    if (along < r * 0.12 || along > r + 1.15) continue;
                    double centerY = getY() + 0.82;
                    double bodyMidY = e.getY() + e.getBbHeight() * 0.5;
                    double dy = bodyMidY - centerY;
                    double arcDist = Math.hypot(along, dy);
                    if (arcDist < Math.max(0.5, r - 1.95) || arcDist > r + 1.15) continue;
                } else {
                    double horizDist = Math.hypot(dx, dz);
                    if (horizDist < Math.max(0.5, r - 1.65) || horizDist > r + 1.35) continue;
                    double dot = (dx * fwd.x + dz * fwd.z) / Math.max(1e-4, horizDist);
                    if (dot < 0.24) continue; // Forward ±76° crescent arc

                    if (style == BLADE_HIGH_CROUCH) {
                        // High head-level horizontal blade (visual center floorY + 1.72): PRESS SHIFT / CROUCH on ground to duck cleanly underneath!
                        double topY = e.getY() + e.getBbHeight();
                        boolean crouchedSafely = (e.isCrouching() && e.getY() <= floorY + 0.25)
                                || (topY <= floorY + 1.62);
                        if (crouchedSafely || e.getY() >= floorY + 2.25) continue;
                    } else {
                        // Low horizontal blade (~floorY + 0.52): JUMP (feet >= floorY + 0.78) to leap cleanly over!
                        boolean isFlat = Math.abs(getRollDeg()) < 10.0F;
                        if (isFlat) {
                            if (e.getY() >= floorY + 0.78) continue;
                        } else {
                            double bladeY = getY() + 0.82 + lat * Math.sin(rollRad) * 0.55;
                            if (Math.abs((e.getY() + e.getBbHeight() * 0.5) - bladeY) > 1.85) continue;
                        }
                    }
                }

                struckOnce.add(e.getUUID());
                DamageSource src = owner instanceof LivingEntity lo
                        ? sl.damageSources().indirectMagic(this, lo)
                        : sl.damageSources().magic();
                e.hurt(src, damage);
                Vec3 kb = fwd.scale(0.68);
                e.push(kb.x, 0.30, kb.z);
                e.hurtMarked = true;
                sl.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.HOSTILE, 1.1F, 1.25F);
            }
        }
    }

    private void tickMoonChakram() {
        double t = Mth.clamp((double) tickCount / (double) maxLife, 0.0, 1.0);
        // Smooth full elliptical boomerang loop: starts at boss (0), sweeps wide across arena, returns to boss (1.0)
        double angle = t * Math.PI * 2.0;
        double fwdOff = (1.0 - Math.cos(angle)) * 0.5 * arcOutDist;
        double sideOff = Math.sin(angle) * arcSideSpan;

        Vec3 anchor = arcOrigin;
        if (level() instanceof ServerLevel sl && ownerUuid != null && sl.getEntity(ownerUuid) instanceof LivingEntity boss && boss.isAlive()) {
            anchor = arcOrigin.lerp(boss.position(), Mth.clamp((t - 0.55) / 0.45, 0.0, 1.0));
        }

        double nx = anchor.x + arcForward.x * fwdOff + arcRight.x * sideOff;
        double nz = anchor.z + arcForward.z * fwdOff + arcRight.z * sideOff;
        double ny = floorY + 0.72 + Math.sin(t * Math.PI) * 0.28;
        setDeltaMovement(nx - getX(), ny - getY(), nz - getZ());
        setPos(nx, ny, nz);

        if (level() instanceof ServerLevel sl) {
            if (tickCount % 6 == 0) {
                sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.25F, 0.72F);
            }
            sl.sendParticles(ParticleTypes.END_ROD, nx, ny, nz, 5, 2.2, 0.35, 2.2, 0.05);
            sl.sendParticles(ParticleTypes.SPLASH, nx, floorY + 0.15, nz, 8, 2.4, 0.15, 2.4, 0.12);

            float r = getVisualRadius();
            AABB box = new AABB(nx - r, floorY - 0.5, nz - r, nx + r, ny + 2.4, nz + r);
            Entity owner = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
                Integer cd = chakramHitCooldown.get(e.getUUID());
                if (cd != null && tickCount < cd) continue;
                double distSq = (e.getX() - nx) * (e.getX() - nx) + (e.getZ() - nz) * (e.getZ() - nz);
                if (distSq <= (r + 0.4) * (r + 0.4)) {
                    chakramHitCooldown.put(e.getUUID(), tickCount + 10);
                    DamageSource src = owner instanceof LivingEntity lo
                            ? sl.damageSources().indirectMagic(this, lo)
                            : sl.damageSources().magic();
                    e.hurt(src, damage);
                    Vec3 out = new Vec3(e.getX() - nx, 0.0, e.getZ() - nz);
                    if (out.lengthSqr() > 0.01) {
                        out = out.normalize().scale(0.82);
                        e.push(out.x, 0.36, out.z);
                        e.hurtMarked = true;
                    }
                    sl.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.2F, 0.9F);
                }
            }
        }
    }

    private void tickFallingMoon() {
        double descentDur = Math.max(1.0, maxLife - 12.0);
        double t = Mth.clamp((double) tickCount / descentDur, 0.0, 1.0);
        double eased = t * t * (0.45 + 0.55 * t);
        double ny = Mth.lerp(eased, fallStartY, fallEndY);
        setDeltaMovement(0.0, ny - getY(), 0.0);
        setPos(getX(), ny, getZ());

        if (level() instanceof ServerLevel sl) {
            float r = (float) Mth.lerp(t, 3.6, 5.4);
            entityData.set(DATA_RADIUS, r);
            if (tickCount % 2 == 0) {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), ny, getZ(), 8, r * 0.8, r * 0.8, r * 0.8, 0.06);
            }
        }
    }

    private void tickTwinMoon() {
        double ny;
        float r;
        if (tickCount <= twinHoverTicks) {
            double ht = Mth.clamp((double) tickCount / (double) twinHoverTicks, 0.0, 1.0);
            double swell = 1.0 - (1.0 - ht) * (1.0 - ht);
            ny = fallStartY + Math.sin(ht * Math.PI) * 1.15;
            r = (float) Mth.lerp(swell, 1.0, 3.85);
        } else {
            double pt = Mth.clamp((double) (tickCount - twinHoverTicks) / (double) twinPlungeTicks, 0.0, 1.0);
            // Crisp accelerating drop right into the Mirror Sea!
            double eased = pt * pt * (0.35 + 0.65 * pt);
            ny = Mth.lerp(eased, fallStartY, fallEndY);
            r = (float) Mth.lerp(pt, 3.85, 4.45);
        }
        setDeltaMovement(0.0, ny - getY(), 0.0);
        setPos(getX(), ny, getZ());

        if (level() instanceof ServerLevel sl) {
            entityData.set(DATA_RADIUS, r);
            if (tickCount % 2 == 0) {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), ny, getZ(), 5, r * 0.65, r * 0.65, r * 0.65, 0.05);
            }
        }
    }

    private void tickOrbitalSatellite() {
        if (!(level() instanceof ServerLevel sl)) return;
        Entity ownerEnt = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
        if (!(ownerEnt instanceof LivingEntity boss) || !boss.isAlive()) {
            discard();
            return;
        }
        double cx = boss.getX();
        double cz = boss.getZ();

        // Single continuous same-direction spiral galaxy curve: expands smoothly to maxR at t=0.50,
        // then contracts smoothly back to center WITHOUT reversing rotation direction!
        double t = Mth.clamp((double) tickCount / (double) maxLife, 0.0, 1.0);
        double radialWave = Math.sin(t * Math.PI);
        double startR = t < 0.5 ? 2.6 : 1.5;
        double curR = Mth.lerp(radialWave, startR, orbitMaxRadius);

        // Maintain constant forward spin direction (slight natural angular ease near wide outer rim, speeding up on inward pull)
        double angMult = 1.0 - 0.18 * radialWave + 0.22 * t;
        orbitAngle += orbitAngSpeed * angMult;

        float visualR = t < 0.14
                ? (float) Mth.lerp(t / 0.14, 0.38, 0.94)
                : (float) (0.94 + 0.12 * radialWave);
        double ny = floorY + 1.35 + Math.sin(tickCount * 0.20 + orbitSlot) * 0.18;

        int peakTick = maxLife / 2;
        if (tickCount == peakTick) {
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position(), position(), 2.1F, 12, isPhaseTwo() ? 0xFFE296FF : 0xFF88F2FF);
            if (orbitSlot == 0) {
                sl.playSound(null, boss.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.45F, 1.55F);
            }
        }

        double nx = cx + Math.cos(orbitAngle) * curR;
        double nz = cz + Math.sin(orbitAngle) * curR;
        setDeltaMovement(nx - getX(), ny - getY(), nz - getZ());
        setPos(nx, ny, nz);
        entityData.set(DATA_RADIUS, visualR);

        // Contact damage along spiral path (fair 12-tick per-victim cooldown)
        float hitR = visualR + 0.55F;
        AABB box = new AABB(nx - hitR, floorY - 0.3, nz - hitR, nx + hitR, ny + 1.45, nz + hitR);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
            Integer cd = chakramHitCooldown.get(e.getUUID());
            if (cd != null && tickCount < cd) continue;
            double distSq = (e.getX() - nx) * (e.getX() - nx) + (e.getZ() - nz) * (e.getZ() - nz);
            if (distSq <= hitR * hitR && e.getY() <= ny + 1.2 && e.getY() + e.getBbHeight() >= ny - 0.9) {
                chakramHitCooldown.put(e.getUUID(), tickCount + 12);
                DamageSource src = sl.damageSources().indirectMagic(this, boss);
                e.hurt(src, damage);
                Vec3 push = new Vec3(e.getX() - nx, 0.0, e.getZ() - nz);
                if (push.lengthSqr() > 0.01) {
                    push = push.normalize().scale(0.62);
                    e.push(push.x, 0.28, push.z);
                    e.hurtMarked = true;
                }
                sl.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.HOSTILE, 1.05F, 1.4F);
            }
        }

        if (tickCount >= maxLife) {
            if (orbitSlot == 0 && boss instanceof AstralLunarisEntity lunaris) {
                lunaris.onOrbitalSatellitesConverged(new Vec3(cx, floorY + 0.08, cz), floorY,
                        collapseBurstRadius, collapseBurstDamage);
            }
            discard();
        }
    }

    private boolean isValidVictim(LivingEntity e) {
        return e.isAlive() && !e.isSpectator()
                && !(e instanceof AstralLunarisEntity)
                && !(e instanceof StarGuardian)
                && !(e instanceof Player p && p.isCreative())
                && (ownerUuid == null || !e.getUUID().equals(ownerUuid));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        damage = tag.getFloat("Damage");
        maxLife = tag.getInt("MaxLife");
        floorY = tag.getDouble("FloorY");
        entityData.set(DATA_MODE, tag.getInt("Mode"));
        entityData.set(DATA_ROLL, tag.getFloat("Roll"));
        entityData.set(DATA_RADIUS, tag.contains("Radius") ? tag.getFloat("Radius") : 3.2F);
        entityData.set(DATA_PHASE2, tag.getBoolean("Phase2"));
        entityData.set(DATA_BLADE_STYLE, tag.getInt("BladeStyle"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        tag.putFloat("Damage", damage);
        tag.putInt("MaxLife", maxLife);
        tag.putDouble("FloorY", floorY);
        tag.putInt("Mode", getMode());
        tag.putFloat("Roll", getRollDeg());
        tag.putFloat("Radius", getVisualRadius());
        tag.putBoolean("Phase2", isPhaseTwo());
        tag.putInt("BladeStyle", getBladeStyle());
    }
}
