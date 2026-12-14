package net.xuwu.aetherreforged.entity.sunspirit;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Unified native Java construct entity powering all 17 BossRush Legendary Sun Spirit (Boss 2) abilities:
 * fireballs, deflectable iceballs, fire/yellow/blue/lava rays, shadow clones, sun altar & orbiting tablets,
 * stone pillars, rotating barriers, falling stone cones, sun/ice spears, fire ghosts, rising lava lake,
 * and final-ability barrages.
 */
public class SunConstructEntity extends Entity {
    public enum Kind {
        FIREBALL(0),
        ICEBALL(1),
        FIRE_RAY(2),
        SHADOW_CLONE(3),
        FIRE_FLAME(4),
        SUN_ALTAR(5),
        SUN_TABLET(6),
        ENERGY_BALL(7),
        WARNING_LINE(8),
        YELLOW_RAY(9),
        ALTAR_FIREBALL(10),
        MAGICAL_CIRCLE_22(11),
        MAGICAL_CIRCLE_23(12),
        STONEWALL_23(13),
        BLUE_RAY(14),
        BARRIER_24(15),
        MAGICAL_CIRCLE_25(16),
        STONE_CONE_25(17),
        SUN_ARROW(18),
        ICE_ARROW(19),
        FIREGHOST(20),
        LAVA_LAKE(21),
        LAVA_RAY(22),
        MAGICAL_CIRCLE_29(23),
        STONEWALL_29(24),
        Y_RAY_WARNING(25),
        Y_RAY_PILLAR(26);

        public final int id;
        Kind(int id) { this.id = id; }
        public static Kind byId(int id) {
            for (Kind k : values()) {
                if (k.id == id) return k;
            }
            return FIREBALL;
        }
    }

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_VISUAL_STATE =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SCALE_X =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SCALE_Y =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SCALE_Z =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_PITCH =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_FORWARD_RAY =
            SynchedEntityData.defineId(SunConstructEntity.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions DUST_WHITE = new DustParticleOptions(new Vector3f(1.0F, 1.0F, 1.0F), 2.0F);
    private static final DustParticleOptions DUST_YELLOW = new DustParticleOptions(new Vector3f(1.0F, 0.95F, 0.1F), 2.4F);

    // Server-side behavior state
    @Nullable
    private UUID ownerBossUuid;
    private int ageTicks;
    private int growTicks;
    private int maxLife = 240;
    private int subMode;
    private int variant;
    private float hp = 12.0F;
    private float speed = 0.0F;
    private double anchorX, anchorY, anchorZ;
    private double arenaYOffset;
    private double arenaY(double templateY) { return templateY + arenaYOffset; }
    private double targetX, targetY, targetZ;
    private boolean hasTargetSample;
    private double prevTargetX, prevTargetZ;
    @Nullable
    private UUID trackedTargetUuid;
    @Nullable
    private UUID lockedVictimUuid;
    private float orbitAngle;
    private float orbitRadius;
    private int cycleTick;
    private int fireCooldown;
    private boolean deflected;
    private boolean impacted;
    private boolean hitShieldAlready;

    // Client-side smooth render interpolation
    private double lerpX, lerpY, lerpZ;
    private int lerpSteps;
    private boolean clientInit;
    private float oSX, cSX, oSY, cSY, oSZ, cSZ;
    private float oYaw, cYaw, oPitch, cPitch, oRoll, cRoll;

    public SunConstructEntity(EntityType<? extends SunConstructEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static SunConstructEntity spawn(ServerLevel level, LegendarySunSpiritEntity boss, Kind kind,
                                           double x, double y, double z,
                                           float sx, float sy, float sz,
                                           float yaw, float pitch, int maxLife) {
        SunConstructEntity e = ModRegistries.SUN_CONSTRUCT.get().create(level);
        if (e == null) throw new IllegalStateException("SUN_CONSTRUCT entity type missing");
        e.setKind(kind);
        e.ownerBossUuid = boss.getUUID();
        e.setPos(x, y, z);
        e.setScale(sx, sy, sz);
        e.setAngles(yaw, pitch, 0.0F);
        e.maxLife = maxLife;
        e.anchorX = x;
        e.anchorY = y;
        e.anchorZ = z;
        level.addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_KIND, 0);
        builder.define(DATA_VISUAL_STATE, 0);
        builder.define(DATA_SCALE_X, 1.0F);
        builder.define(DATA_SCALE_Y, 1.0F);
        builder.define(DATA_SCALE_Z, 1.0F);
        builder.define(DATA_YAW, 0.0F);
        builder.define(DATA_PITCH, 0.0F);
        builder.define(DATA_ROLL, 0.0F);
        builder.define(DATA_FORWARD_RAY, false);
    }

    public Kind getKind() { return Kind.byId(this.entityData.get(DATA_KIND)); }
    public void setKind(Kind k) { this.entityData.set(DATA_KIND, k.id); }
    public int getVisualState() { return this.entityData.get(DATA_VISUAL_STATE); }
    public void setVisualState(int s) { this.entityData.set(DATA_VISUAL_STATE, s); }
    public boolean isForwardRay() { return this.entityData.get(DATA_FORWARD_RAY); }
    public void setForwardRay(boolean f) { this.entityData.set(DATA_FORWARD_RAY, f); }

    public void setScale(float sx, float sy, float sz) {
        this.entityData.set(DATA_SCALE_X, sx);
        this.entityData.set(DATA_SCALE_Y, sy);
        this.entityData.set(DATA_SCALE_Z, sz);
    }

    public void setAngles(float yaw, float pitch, float roll) {
        this.entityData.set(DATA_YAW, yaw);
        this.entityData.set(DATA_PITCH, pitch);
        this.entityData.set(DATA_ROLL, roll);
        this.setYRot(yaw);
        this.setXRot(pitch);
    }

    public SunConstructEntity withSubMode(int m) { this.subMode = m; return this; }
    public SunConstructEntity withVariant(int v) { this.variant = v; setVisualState(v); return this; }
    public SunConstructEntity withSpeed(float s) { this.speed = s; return this; }
    public SunConstructEntity withTarget(double x, double y, double z) { this.targetX = x; this.targetY = y; this.targetZ = z; return this; }
    public SunConstructEntity withAnchor(double x, double y, double z) { this.anchorX = x; this.anchorY = y; this.anchorZ = z; return this; }
    public SunConstructEntity withOrbit(float angleDeg, float radius) { this.orbitAngle = angleDeg; this.orbitRadius = radius; return this; }
    public SunConstructEntity withCycleTick(int c) { this.cycleTick = c; return this; }
    public SunConstructEntity withAge(int a) { this.ageTicks = a; return this; }
    public SunConstructEntity withFireCooldown(int c) { this.fireCooldown = c; return this; }
    public SunConstructEntity withLockedVictim(@Nullable UUID id) { this.lockedVictimUuid = id; return this; }

    public int getAgeTicks() { return this.ageTicks; }
    public boolean isDeflected() { return this.deflected; }
    @Nullable public UUID getOwnerBossUuid() { return this.ownerBossUuid; }

    public float getScaleX() { return this.entityData.get(DATA_SCALE_X); }
    public float getScaleY() { return this.entityData.get(DATA_SCALE_Y); }
    public float getScaleZ() { return this.entityData.get(DATA_SCALE_Z); }
    public float getSyncedYaw() { return this.entityData.get(DATA_YAW); }
    public float getSyncedPitch() { return this.entityData.get(DATA_PITCH); }
    public float getSyncedRoll() { return this.entityData.get(DATA_ROLL); }

    public float getLerpedSX(float pt) { return clientInit ? Mth.lerp(pt, oSX, cSX) : getScaleX(); }
    public float getLerpedSY(float pt) { return clientInit ? Mth.lerp(pt, oSY, cSY) : getScaleY(); }
    public float getLerpedSZ(float pt) { return clientInit ? Mth.lerp(pt, oSZ, cSZ) : getScaleZ(); }
    public float getLerpedYaw(float pt) { return clientInit ? Mth.rotLerp(pt, oYaw, cYaw) : getSyncedYaw(); }
    public float getLerpedPitch(float pt) { return clientInit ? Mth.lerp(pt, oPitch, cPitch) : getSyncedPitch(); }
    public float getLerpedRoll(float pt) { return clientInit ? Mth.lerp(pt, oRoll, cRoll) : getSyncedRoll(); }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (this.tickCount <= 1 || this.distanceToSqr(x, y, z) > 100.0) {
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
    public boolean isPickable() {
        Kind k = getKind();
        if (k == Kind.ICEBALL) {
            if (deflected) return false;
            if (subMode == 0) return ageTicks >= 135;
            if (subMode == 1) return ageTicks >= 11;
            return ageTicks >= 95;
        }
        return (k == Kind.ICE_ARROW && impacted && !deflected) || k == Kind.FIREGHOST;
    }

    @Override
    public float getPickRadius() {
        Kind k = getKind();
        if (k == Kind.ICEBALL) return 0.9F;
        if (k == Kind.ICE_ARROW) return 1.4F;
        if (k == Kind.FIREGHOST) return 0.85F;
        return 0.0F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) return false;
        Kind k = getKind();
        if (k == Kind.ICEBALL && isPickable()) {
            deflectTowardBoss(source.getEntity());
            return true;
        }
        if (k == Kind.ICE_ARROW && this.impacted && !this.deflected) {
            launchIceArrowCounter(source.getEntity());
            return true;
        }
        if (k == Kind.FIREGHOST) {
            this.hp -= Math.max(2.0F, amount);
            this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.BLAZE_HURT, SoundSource.HOSTILE, 0.8F, 1.3F);
            if (this.hp <= 0.0F) {
                if (this.level() instanceof ServerLevel sl) {
                    sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 0.8, getZ(), 16, 0.35, 0.35, 0.35, 0.06);
                }
                this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 0.9F, 1.4F);
                this.discard();
            }
            return true;
        }
        return false;
    }

    private void deflectTowardBoss(@Nullable Entity attacker) {
        this.deflected = true;
        this.ageTicks = 0;
        this.maxLife = 100;
        if (getScaleX() < 1.0F) {
            setScale(1.0F, 1.0F, 1.0F);
        }
        LegendarySunSpiritEntity boss = findOwnerBoss();
        Vec3 dir;
        if (attacker instanceof Player p) {
            Vec3 look = p.getLookAngle().normalize();
            if (boss != null) {
                Vec3 toBoss = boss.position().add(0, 1.2, 0).subtract(this.position()).normalize();
                // Generous deflection aim-assist if player aims roughly toward the Boss!
                if (look.dot(toBoss) > 0.72) {
                    dir = toBoss;
                } else {
                    dir = look;
                }
            } else {
                dir = look;
            }
        } else if (boss != null) {
            dir = boss.position().add(0, 1.2, 0).subtract(this.position()).normalize();
        } else {
            dir = new Vec3(0, 0, -1);
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        float pitch = (float) (Math.toDegrees(-Math.asin(Mth.clamp(dir.y, -1.0, 1.0))));
        setAngles(yaw, pitch, 0.0F);
        this.speed = 1.25F;
        if (this.level() instanceof ServerLevel sl) {
            sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                    getX(), getY(), getZ(), 18, 0.4, 0.4, 0.4, 0.12);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.4F, 1.25F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_HIT, SoundSource.PLAYERS, 1.2F, 1.4F);
        }
    }

    private void launchIceArrowCounter(@Nullable Entity triggerer) {
        this.deflected = true;
        this.ageTicks = 0;
        this.maxLife = 90;
        this.setScale(3.0F, 3.0F, 3.0F);
        LegendarySunSpiritEntity boss = findOwnerBoss();
        Vec3 dir;
        if (boss != null) {
            dir = boss.position().add(0, 1.0, 0).subtract(this.position()).normalize();
        } else if (triggerer != null) {
            dir = triggerer.getLookAngle().normalize();
        } else {
            dir = new Vec3(0, 0.4, -1).normalize();
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        float pitch = (float) (Math.toDegrees(-Math.asin(Mth.clamp(dir.y, -1.0, 1.0))));
        setAngles(yaw, pitch, 0.0F);
        this.speed = 2.6F;
        if (triggerer instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.aether_reforged.sun_ice_spear_counter"), true);
        }
        if (this.level() instanceof ServerLevel sl) {
            sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                    getX(), getY() + 1.0, getZ(), 32, 0.6, 0.8, 0.6, 0.18);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.8F, 1.15F);
        }
    }

    @Nullable
    public LegendarySunSpiritEntity findOwnerBoss() {
        if (this.ownerBossUuid == null || !(this.level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(this.ownerBossUuid);
        return (e instanceof LegendarySunSpiritEntity b && b.isAlive()) ? b : null;
    }

    private void sendFx(ServerLevel level, ParticleOptions particle, double x, double y, double z,
                        int count, double dx, double dy, double dz, double speed) {
        LegendarySunSpiritEntity boss = findOwnerBoss();
        if (boss != null) boss.sendFx(level, particle, x, y, z, count, dx, dy, dz, speed);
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
            if (!clientInit) {
                clientInit = true;
                oSX = cSX = getScaleX();
                oSY = cSY = getScaleY();
                oSZ = cSZ = getScaleZ();
                oYaw = cYaw = getSyncedYaw();
                oPitch = cPitch = getSyncedPitch();
                oRoll = cRoll = getSyncedRoll();
            } else {
                oSX = cSX; cSX = getScaleX();
                oSY = cSY; cSY = getScaleY();
                oSZ = cSZ; cSZ = getScaleZ();
                oYaw = cYaw; cYaw = getSyncedYaw();
                oPitch = cPitch; cPitch = getSyncedPitch();
                oRoll = cRoll; cRoll = getSyncedRoll();
            }
            return;
        }

        if (!(this.level() instanceof ServerLevel sl)) return;
        this.ageTicks++;
        if (this.ageTicks > this.maxLife) {
            this.discard();
            return;
        }

        LegendarySunSpiritEntity boss = findOwnerBoss();
        if (boss != null) arenaYOffset = boss.arenaY(0);
        if (boss == null && this.ageTicks > 10) {
            this.discard();
            return;
        }

        Kind kind = getKind();
        // Some beams survive their card. Sun-arrow impacts also create a delayed chain of
        // vertical rays. Start focusing at the warning circles, before the first eruption.
        if (boss != null && switch (kind) {
            case FIRE_RAY, YELLOW_RAY, BLUE_RAY, LAVA_RAY, Y_RAY_WARNING, Y_RAY_PILLAR -> true;
            case MAGICAL_CIRCLE_23 -> subMode == 1;
            default -> false;
        }) {
            boss.markActiveRay();
        }

        switch (kind) {
            case FIREBALL -> tickFireball(sl, boss);
            case ICEBALL -> tickIceball(sl, boss);
            case FIRE_RAY -> tickFireRay(sl, boss);
            case SHADOW_CLONE -> tickShadowClone(sl, boss);
            case FIRE_FLAME -> tickFireFlame(sl, boss);
            case SUN_ALTAR -> tickSunAltar(sl, boss);
            case SUN_TABLET -> tickSunTablet(sl, boss);
            case ENERGY_BALL -> tickEnergyBall(sl, boss);
            case WARNING_LINE -> tickWarningLine(sl, boss);
            case YELLOW_RAY -> tickYellowRay(sl, boss);
            case ALTAR_FIREBALL -> tickAltarFireball(sl, boss);
            case MAGICAL_CIRCLE_22 -> tickMagicCircle22(sl, boss);
            case MAGICAL_CIRCLE_23 -> tickMagicCircle23(sl, boss);
            case STONEWALL_23 -> tickStonewall23(sl, boss);
            case BLUE_RAY -> tickBlueRay(sl, boss);
            case BARRIER_24 -> tickBarrier24(sl, boss);
            case MAGICAL_CIRCLE_25 -> tickMagicCircle25(sl, boss);
            case STONE_CONE_25 -> tickStoneCone25(sl, boss);
            case SUN_ARROW -> tickSunArrow(sl, boss);
            case ICE_ARROW -> tickIceArrow(sl, boss);
            case FIREGHOST -> tickFireGhost(sl, boss);
            case LAVA_LAKE -> tickLavaLake(sl, boss);
            case LAVA_RAY -> tickLavaRay(sl, boss);
            case MAGICAL_CIRCLE_29 -> tickMagicCircle29();
            case STONEWALL_29 -> tickStonewall29(sl, boss);
            case Y_RAY_WARNING -> tickYRayWarning(sl, boss);
            case Y_RAY_PILLAR -> tickYRayPillar(sl, boss);
        }
    }

    // =========================================================================
    // Individual Construct Behaviors (Ported 1:1 from BossRush Boss 2)
    // =========================================================================

    private void tickFireball(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            // Ability 14: independent 10-tick scale-in matching BossRush 'transformation' score (even when staggered withAge!)
            if (growTicks < 10) {
                growTicks++;
                float s = growTicks * 0.1F;
                setScale(s, s, s);
            }
            if (ageTicks <= 140) {
                setAngles(getSyncedYaw() + 3.0F, getSyncedPitch() - 2.0F, 0.0F);
                if (ageTicks >= 139) {
                    aimAtTarget(sl, boss);
                }
            } else {
                if (ageTicks == 141) {
                    aimAtTarget(sl, boss);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 1.6F, 1.0F);
                } else if (ageTicks == 142) {
                    aimAtTarget(sl, boss);
                }
                Vec3 prev = position();
                moveForward(0.85);
                damageVictimsAlongSegment(sl, boss, prev, position(), 0.9, 4.0F);
                if (isInSolidBlock(sl)) {
                    sendFx(sl, ParticleTypes.FLAME, getX(), getY(), getZ(), 8, 0.2, 0.2, 0.2, 0.05);
                    discard();
                }
            }
        } else if (subMode == 1) {
            // Ability 16 spinning top barrage: grow 1..10 moving 0.1, then fly 0.7/tick
            if (ageTicks <= 10) {
                float s = ageTicks * 0.1F;
                setScale(s, s, s);
                moveForward(0.1);
                if (ageTicks == 10) {
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 0.9F, 1.15F);
                }
            } else {
                Vec3 prev = position();
                moveForward(0.7);
                damageVictimsAlongSegment(sl, boss, prev, position(), 0.95, 4.0F);
                if (isInSolidBlock(sl)) discard();
            }
        } else if (subMode == 2) {
            // Ability 26 diffuse sky shower: rise 1..40, suspend in sky dome until synchronized release, then rain down!
            if (ageTicks == 1) {
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 0.65F, 1.1F);
            }
            if (ageTicks <= 40) {
                moveForward(this.speed > 0 ? this.speed : 0.52);
            } else if (variant == 1) {
                if (ageTicks == 101) {
                    aimAtTarget(sl, boss);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 0.85F, 1.2F);
                }
                if (ageTicks >= 101) {
                    moveForward(0.45);
                    if (isInSolidBlock(sl) || getY() <= arenaY(57.0)) {
                        explodeDiffuseFireball(sl, boss);
                    }
                }
            } else {
                int releaseAge = this.fireCooldown > 0 ? this.fireCooldown : 91;
                if (ageTicks >= releaseAge) {
                    setPos(getX(), getY() - 0.42, getZ());
                    if (isInSolidBlock(sl) || getY() <= arenaY(57.0)) {
                        explodeDiffuseFireball(sl, boss);
                    }
                }
            }
        }
    }

    private void explodeDiffuseFireball(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss) {
        sendFx(sl, ParticleTypes.EXPLOSION, getX(), Math.max(arenaY(57.2), getY()), getZ(), 1, 0, 0, 0, 0);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.75F, 1.2F);
        damageVictimsNearPoint(sl, boss, getX(), Math.max(arenaY(57.0), getY()), getZ(), 1.15, -0.5, 1.8, 3.0F);
        discard();
    }

    private void tickIceball(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (((ageTicks + getId()) & 3) == 0) {
            sendFx(sl, DUST_WHITE, getX(), getY(), getZ(), 1, 0.1, 0.1, 0.1, 0.0);
        }
        if (this.deflected) {
            // Homing-assisted return straight into Boss to shatter Blue Solar Shield!
            if (boss != null && ageTicks <= 40) {
                Vec3 toBoss = boss.position().add(0, 1.2, 0).subtract(this.position());
                double dist = toBoss.length();
                if (dist < 18.0 && dist > 0.1) {
                    Vec3 cur = forwardVec();
                    Vec3 desired = toBoss.normalize();
                    if (cur.dot(desired) > 0.5) {
                        Vec3 blended = cur.scale(0.82).add(desired.scale(0.18)).normalize();
                        float yaw = (float) Math.toDegrees(Math.atan2(-blended.x, blended.z));
                        float pitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(blended.y, -1.0, 1.0)));
                        setAngles(yaw, pitch, 0.0F);
                    }
                }
            }
            Vec3 prev = position();
            moveForward(this.speed > 0 ? this.speed : 1.25);
            if (boss != null && !hitShieldAlready
                    && CombatGeometry.distanceToSegment(prev, position(), boss.position().add(0, 1.2, 0)) <= 3.5) {
                hitShieldAlready = true;
                boss.onDeflectedIceHit(1000.0F, 70.0F);
                sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                        getX(), getY(), getZ(), 28, 0.6, 0.6, 0.6, 0.15);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.0F, 1.0F);
                discard();
                return;
            }
            if (isInSolidBlock(sl)) {
                sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                        getX(), getY(), getZ(), 18, 0.5, 0.5, 0.5, 0.1);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.5F, 1.0F);
                discard();
            }
            return;
        }

        // Non-deflected movement modes
        if (subMode == 0) {
            // Ability 14 iceball: independent 10-tick scale-in matching BossRush 'transformation' score!
            if (growTicks < 10) {
                growTicks++;
                float s = growTicks * 0.1F;
                setScale(s, s, s);
            }
            if (ageTicks <= 140) {
                setAngles(getSyncedYaw() + 3.0F, getSyncedPitch() - 2.0F, 0.0F);
                if (ageTicks >= 139) {
                    aimAtTarget(sl, boss);
                }
            } else {
                if (ageTicks == 141) {
                    aimAtTarget(sl, boss);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 1.6F, 1.25F);
                } else if (ageTicks == 142) {
                    aimAtTarget(sl, boss);
                }
                Vec3 prev = position();
                moveForward(0.8);
                damageVictimsAlongSegment(sl, boss, prev, position(), 0.85, 4.0F);
                if (isInSolidBlock(sl)) discard();
            }
        } else if (subMode == 1) {
            // Ability 16 iceball
            if (ageTicks <= 10) {
                float s = ageTicks * 0.1F;
                setScale(s, s, s);
                moveForward(0.15);
            } else {
                Vec3 prev = position();
                moveForward(0.45);
                damageVictimsAlongSegment(sl, boss, prev, position(), 0.9, 4.0F);
                if (isInSolidBlock(sl)) discard();
            }
        } else if (subMode == 2) {
            // Ability 26 sky-dropping iceball (falls gently so player can punch it back!)
            if (ageTicks <= 40) {
                moveForward(0.4);
            } else if (ageTicks >= 95) {
                if (ageTicks == 95) {
                    sendFx(sl, DUST_WHITE, getX(), getY(), getZ(), 10, 0.3, 0.1, 0.3, 0.0);
                }
                setPos(getX(), getY() - 0.45, getZ());
                if (getY() <= arenaY(57.5) || isInSolidBlock(sl)) {
                    sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                            getX(), getY(), getZ(), 16, 0.4, 0.4, 0.4, 0.1);
                    discard();
                }
            }
        }
    }

    private void tickFireRay(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            // Teleport flash pillar (15-3/15-4/15-5): grow 1..5, shrink 6..10
            float w = ageTicks <= 5 ? ageTicks * 1.4F : Math.max(0.0F, (10 - ageTicks) * 1.4F);
            setScale(w, 150.0F, w);
            if (ageTicks == 5) {
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.6F, 1.0F);
            }
        } else if (subMode == 1) {
            // Ability 15 spinning pillar beam (15-7): grows 1..10 to width 3.0, stays 11..50, shrinks 51..60
            float w;
            if (ageTicks <= 10) w = ageTicks * 0.3F;
            else if (ageTicks <= 50) w = 3.0F;
            else w = Math.max(0.0F, (60 - ageTicks) * 0.3F);
            setScale(w, 15.0F, w);
            setAngles(getSyncedYaw() + 45.0F, 0.0F, 0.0F);
            if (ageTicks >= 10 && ageTicks <= 52) {
                if (orbitRadius > 0.1F && ageTicks >= 20) {
                    Vec3 next = SolarAltar.advanceOutwardSpiral(anchorX, anchorZ, getX(), arenaY(57.0), getZ());
                    setPos(next.x, next.y, next.z);
                }
                damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 2.5, -0.5, 15.0, 5.0F);
                if (ageTicks % 4 == 0) {
                    sendFx(sl, ParticleTypes.EXPLOSION, getX(), arenaY(57.5), getZ(), 2, 1.0, 0.4, 1.0, 0.0);
                    sl.playSound(null, getX(), arenaY(57.5), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.7F, 1.1F);
                }
            }
        } else if (subMode == 2) {
            if (ageTicks == 21 && boss != null) boss.focusIn(10);
            // Ability 17 random-motion ray (17-3): thin telegraph 20..30, blast 31..40, shrink 41..50
            setForwardRay(true);
            float w = 0.0F;
            if (ageTicks >= 20 && ageTicks < 31) w = 0.15F;
            else if (ageTicks >= 31 && ageTicks <= 40) w = 0.15F + (ageTicks - 30) * 0.12F;
            else if (ageTicks > 40) w = Math.max(0.0F, (50 - ageTicks) * 0.135F);
            setScale(w, getScaleY(), w);
            if (ageTicks >= 20 && ageTicks % 2 == 0) {
                sendFx(sl, DUST_YELLOW, getX(), getY(), getZ(), 2, 0.3, 0.3, 0.3, 0.0);
            }
            if (ageTicks >= 35 && ageTicks <= 45) {
                if (ageTicks == 35) {
                    sl.playSound(null, targetX, targetY, targetZ, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.5F, 1.0F);
                    damageVictimsNearPoint(sl, boss, targetX, targetY, targetZ, 3.2, 6.0F);
                    // Spawn 18-way radial ground fire wave!
                    for (int i = 0; i < 18; i++) {
                        SunConstructEntity flame = spawn(sl, boss, Kind.FIRE_FLAME,
                                targetX, targetY, targetZ, 1.0F, 1.0F, 1.0F, i * 20.0F, 0.0F, 160);
                        flame.withSpeed(0.45F);
                    }
                }
                sendFx(sl, ParticleTypes.EXPLOSION, targetX, targetY + 0.5, targetZ, 3, 1.0, 0.5, 1.0, 0.0);
            }
        } else if (subMode == 3) {
            // Ability 18 predictive snipe ray (18-3): tracks true per-tick motion lead 1..13, locks 14..20, fires 21..25, shrinks 26..30
            setForwardRay(true);
            if (boss != null) {
                setPos(boss.getX(), boss.getY() + LegendarySunSpiritEntity.APERTURE_Y, boss.getZ());
            }
            if (ageTicks <= 13) {
                LivingEntity target = aimTarget(sl, boss, 60.0);
                if (target != null) {
                    double vx, vz;
                    if (hasTargetSample && target.getUUID().equals(trackedTargetUuid)) {
                        vx = target.getX() - prevTargetX;
                        vz = target.getZ() - prevTargetZ;
                        if (vx * vx + vz * vz < 1.0E-6 && target instanceof ServerPlayer sp) {
                            Vec3 km = sp.getKnownMovement();
                            vx = km.x;
                            vz = km.z;
                        }
                    } else {
                        Vec3 vel = (target instanceof ServerPlayer sp) ? sp.getKnownMovement() : target.getDeltaMovement();
                        vx = vel.x;
                        vz = vel.z;
                    }
                    prevTargetX = target.getX();
                    prevTargetZ = target.getZ();
                    trackedTargetUuid = target.getUUID();
                    hasTargetSample = true;
                    Vec3 pred = SolarAltar.predictGroundPoint(target.getX(), target.getZ(), vx, vz, arenaY(57.0));
                    if (boss != null) {
                        targetX = Mth.clamp(pred.x, boss.getArenaOriginX() - 24.0, boss.getArenaOriginX() + 24.0);
                        targetZ = Mth.clamp(pred.z, boss.getArenaOriginZ() - 24.0, boss.getArenaOriginZ() + 24.0);
                    } else {
                        targetX = pred.x;
                        targetZ = pred.z;
                    }
                    targetY = pred.y;
                }
                aimGroundRay(0.12F);
                sendFx(sl, ParticleTypes.SMOKE, targetX, targetY + 0.2, targetZ, 2, 0.1, 0.1, 0.1, 0.05);
                if (ageTicks == 13) {
                    sl.playSound(null, targetX, targetY, targetZ, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1.5F, 1.2F);
                }
            } else if (ageTicks <= 20) {
                aimGroundRay(0.16F);
            } else if (ageTicks <= 25) {
                float w = (ageTicks - 20) * 0.34F;
                aimGroundRay(w);
                if (ageTicks >= 23) {
                    damageVictimsNearPoint(sl, boss, targetX, targetY, targetZ, 3.0, 6.0F);
                }
                if (ageTicks == 25) {
                    sendFx(sl, ParticleTypes.LAVA, targetX, targetY + 0.3, targetZ, 24, 1.0, 0.2, 1.0, 0.1);
                    sendFx(sl, ParticleTypes.SMOKE, targetX, targetY + 0.3, targetZ, 35, 1.0, 0.2, 1.0, 0.1);
                    sl.playSound(null, targetX, targetY, targetZ, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.6F, 1.1F);
                }
            } else {
                float w = Math.max(0.0F, (30 - ageTicks) * 0.34F);
                aimGroundRay(w);
            }
            if (boss != null && ageTicks <= 30 && !boss.isFrozenVulnerable()) {
                if (ageTicks == 11) boss.focusIn(10);
                boss.setVisualYaw(getSyncedYaw());
                boss.setVisualPitch(getSyncedPitch());
            }
        } else if (subMode == 4) {
            // Ability 19 sweeping fire ray (shadow clone oscillating OR boss center sweep with side flames)
            setForwardRay(true);
            float w;
            if (ageTicks <= 20) w = ageTicks * 0.1F;
            else if (ageTicks <= 139) w = 2.0F;
            else w = Math.max(0.0F, (150 - ageTicks) * 0.18F);
            setScale(w, 50.0F, w);

            if (variant == 1 || variant == 2) {
                // Oscillating shadow clone ray
                cycleTick = (cycleTick % 40) + 1;
                float dYaw = cycleTick <= 20 ? -3.5F : 3.5F;
                setAngles(getSyncedYaw() + dYaw, 30.0F, 0.0F);
                if (ageTicks >= 15 && ageTicks <= 149) {
                    double rad = Math.toRadians(orbitAngle);
                    setPos(getX() - Math.sin(rad) * 0.6, getY(), getZ() + Math.cos(rad) * 0.6);
                }
            } else if (variant == 3 && boss != null) {
                // Boss center sweeping ray
                setPos(boss.getX(), boss.getY() + LegendarySunSpiritEntity.APERTURE_Y, boss.getZ());
            }

            if (ageTicks >= 20 && ageTicks <= 145) {
                Vec3 fwd = forwardVec();
                double hitDist = (getY() - arenaY(57.0)) / Math.max(0.1, -fwd.y);
                Vec3 hit = position().add(fwd.scale(hitDist));
                sendFx(sl, ParticleTypes.LAVA, hit.x, arenaY(57.2), hit.z, 2, 0.5, 0.1, 0.5, 0.0);
                damageVictimsNearPoint(sl, boss, hit.x, arenaY(57.0), hit.z, 2.5, -0.5, 2.2, 5.0F);
                if (variant == 3 && ageTicks % 5 == 0) {
                    // Boss center sweep spawns perpendicular expanding ground flames!
                    float baseYaw = getSyncedYaw();
                    spawn(sl, boss, Kind.FIRE_FLAME, hit.x, arenaY(57.0), hit.z, 1.0F, 1.0F, 1.0F, baseYaw + 90.0F, 0.0F, 120).withSpeed(0.4F);
                    spawn(sl, boss, Kind.FIRE_FLAME, hit.x, arenaY(57.0), hit.z, 1.0F, 1.0F, 1.0F, baseYaw - 90.0F, 0.0F, 120).withSpeed(0.4F);
                }
            }
        } else if (subMode == 5) {
            // Ability 27 vertical laser eruption from sun spear chain (27-4)
            float w = ageTicks <= 5 ? ageTicks * 0.25F : Math.max(0.0F, (10 - ageTicks) * 0.25F);
            setScale(w, 100.0F, w);
            if (ageTicks >= 4 && ageTicks <= 6) {
                damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 1.0, -0.5, 20.0, 5.0F);
            }
        }
    }

    private void tickShadowClone(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            // Ability 15 hovering scorching clone locked 1:1 with its outward-spiraling pillar (cardTick 20 + 55 = 75)
            if (ageTicks >= 55) {
                Vec3 next = SolarAltar.advanceOutwardSpiral(anchorX, anchorZ, getX(), arenaY(72.0), getZ());
                setPos(next.x, next.y, next.z);
            }
            if (ageTicks >= 25 && ageTicks <= 55 && ageTicks % 2 == 0) {
                sendFx(sl, DUST_YELLOW, getX(), getY(), getZ(), 2, 0.3, 0.3, 0.3, 0.0);
            }
        } else {
            // Ability 19 shadow clone: materialize 1..10, advance 35..169, fade 169..179
            float sy;
            if (ageTicks <= 10) sy = ageTicks * 0.3F;
            else if (ageTicks <= 169) sy = 3.0F;
            else sy = Math.max(0.0F, (179 - ageTicks) * 0.3F);
            setScale(3.0F, sy, 3.0F);
            if (ageTicks == 20 && boss != null) {
                float startYaw = getSyncedYaw() + (variant == 1 ? -50.0F : 50.0F);
                SunConstructEntity ray = spawn(sl, boss, Kind.FIRE_RAY, getX(), getY(), getZ(),
                        0.0F, 50.0F, 0.0F, startYaw, 30.0F, 158);
                ray.setForwardRay(true);
                ray.withSubMode(4).withVariant(variant).withOrbit(getSyncedYaw(), 0.0F)
                        .withCycleTick(variant == 1 ? 21 : 1);
            }
            if (ageTicks >= 35 && ageTicks <= 169) {
                double rad = Math.toRadians(getSyncedYaw());
                setPos(getX() - Math.sin(rad) * 0.6, getY(), getZ() + Math.cos(rad) * 0.6);
            }
        }
    }

    private void tickFireFlame(ServerLevel sl, LegendarySunSpiritEntity boss) {
        moveForward(this.speed > 0 ? this.speed : 0.42);
        damageVictimsNearPoint(sl, boss, getX(), getY(), getZ(), 0.75, -0.5, 1.0, 4.0F);
        if (ageTicks > 8 && isInSolidBlock(sl)) {
            discard();
        }
    }

    private void tickSunAltar(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            int travelTicks = Math.min(ageTicks, maxLife - ageTicks);
            setPos(getX(), anchorY + 9.125 * Math.min(1.0, travelTicks / (double) SolarAltar.TRAVEL), getZ());
            if (variant == 1) {
                int wallAge = ageTicks + SolarAltar.ALTAR_SPAWN - SolarAltar.WALL_SPAWN;
                setAngles(SolarAltar.wallYaw(wallAge), 0.0F, 0.0F);
            } else if (boss != null) {
                setAngles(Mth.approachDegrees(getSyncedYaw(), boss.getAltarTargetYaw(), 12.0F), 0.0F, 0.0F);
            }
        }
    }

    private void tickSunTablet(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Rise 1..60 (+0.175/tick), stay locked in 90-degree cross formation around center, shoot synchronized ENERGY_BALLs after tick 100
        if (ageTicks <= 60) {
            setPos(getX(), getY() + 0.175, getZ());
            aimAtPoint(anchorX, getY(), anchorZ);
        } else if (ageTicks < maxLife - 20) {
            float angle = (boss != null) ? (boss.getTabletOrbitAngle() + variant * 90.0F) : orbitAngle;
            double rad = Math.toRadians(angle);
            double tx = anchorX + Math.cos(rad) * orbitRadius;
            double tz = anchorZ + Math.sin(rad) * orbitRadius;
            setPos(tx, arenaY(57.5), tz);
            aimAtPoint(anchorX, arenaY(57.5), anchorZ);
            if (ageTicks >= 100 && boss != null && boss.isTabletFireTick()) {
                spawn(sl, boss, Kind.ENERGY_BALL, getX(), getY() + 0.25, getZ(),
                        1.5F, 1.5F, 1.5F, getSyncedYaw(), 0.0F, 65)
                        .withSpeed(0.40F).withTarget(anchorX, arenaY(57.5), anchorZ);
            }
        } else {
            setPos(getX(), getY() - 0.5, getZ());
        }
    }

    private void tickEnergyBall(ServerLevel sl, LegendarySunSpiritEntity boss) {
        moveForward(this.speed > 0 ? this.speed : 0.40);
        damageVictimsNearPoint(sl, boss, getX(), getY(), getZ(), 0.9, -0.8, 1.4, 4.0F);
        if (ageTicks > 30) {
            double dx = getX() - targetX;
            double dz = getZ() - targetZ;
            if (dx * dx + dz * dz <= 2.4 * 2.4) {
                discard();
            }
        }
    }

    private void tickWarningLine(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Ability 21 spinning cross warning line decelerating 1..20, fires YELLOW_RAY at tick 23!
        float step;
        if (ageTicks <= 5) step = 20.0F;
        else if (ageTicks <= 10) step = 10.0F;
        else if (ageTicks <= 15) step = 5.0F;
        else if (ageTicks <= 20) step = 1.0F;
        else step = 0.0F;
        setAngles(getSyncedYaw() + step, 0.0F, 0.0F);
        if (variant == 1 && boss != null && ageTicks <= 20) {
            boss.setAltarTargetYaw(getSyncedYaw());
        }
        if (ageTicks == 23 && boss != null) {
            // Each warning becomes one two-sided wall, preserving its final orientation.
            spawn(sl, boss, Kind.YELLOW_RAY, getX(), getY(), getZ(),
                    0.0F, SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_REACH, getSyncedYaw(), 0.0F, 13);
            if (variant == 1) {
                sl.playSound(null, getX(), arenaY(58.0), getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.6F, 1.7F);
            }
        }
    }

    private void tickYellowRay(ServerLevel sl, LegendarySunSpiritEntity boss) {
        float power = Math.min(ageTicks / 6.0F, (13 - ageTicks) / 7.0F);
        setScale(power, SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_REACH);
        if (ageTicks == 6) {
            damageVictimsAlongWall(sl, boss, SolarAltar.CROSS_RADIUS, 6.0F);
        }
    }

    private void tickAltarFireball(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            // Ability 22 altar sphere: fly 1..40 outward 11.3 blocks, spawn persistent MAGICAL_CIRCLE_22 at tick 41
            if (ageTicks <= 40) {
                moveForward(0.283);
            } else {
                setAngles(getSyncedYaw() + 5.0F, 0.0F, 0.0F);
                if (ageTicks == 41 && boss != null) {
                    spawn(sl, boss, Kind.MAGICAL_CIRCLE_22, getX(), arenaY(57.05), getZ(),
                            0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 800);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.4F, 1.0F);
                }
                if (ageTicks == 99) {
                    sendFx(sl, ParticleTypes.FLAME, getX(), getY(), getZ(), 20, 0.4, 0.4, 0.4, 0.06);
                }
            }
        } else {
            // Ability 29 out-of-bounds homing lava bomb: pursue the specific out-of-bounds player first!
            LivingEntity p = null;
            if (lockedVictimUuid != null && sl.getEntity(lockedVictimUuid) instanceof LivingEntity locked
                    && BossTargets.canHit(boss, locked)) {
                p = locked;
            }
            if (p == null) {
                p = aimTarget(sl, boss, 120.0);
            }
            if (p != null) {
                aimAtPoint(p.getX(), p.getY() + 1.0, p.getZ());
                moveForward(1.05);
                if (this.distanceToSqr(p) <= 4.5) {
                    p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(),
                            boss != null ? boss.scaledDamage(10.0F) : 10.0F);
                    sendFx(sl, ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
                    sendFx(sl, ParticleTypes.FLAME, getX(), getY(), getZ(), 40, 0.8, 0.8, 0.8, 0.15);
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F, 0.9F);
                    discard();
                }
            }
        }
    }

    private void tickMagicCircle22(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks <= 50) {
            float xz = ageTicks * 0.2F;
            float y = ageTicks * 0.4F;
            setScale(xz, y, xz);
            setAngles(getSyncedYaw() + 7.2F, 0.0F, 0.0F);
        } else {
            setAngles(getSyncedYaw() + 2.0F, 0.0F, 0.0F);
            if (ageTicks % 10 == 0) {
                AABB area = new AABB(getX() - 5.0, arenaY(56.0), getZ() - 5.0, getX() + 5.0, arenaY(62.0), getZ() + 5.0);
                for (LivingEntity p : victimsIn(sl, boss, area)) {
                    double d2 = (p.getX() - getX()) * (p.getX() - getX()) + (p.getZ() - getZ()) * (p.getZ() - getZ());
                    if (d2 <= 25.0) {
                        p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(),
                                boss != null ? boss.scaledDamage(3.5F) : 3.5F);
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1, false, true));
                    }
                }
            }
        }
    }

    private void tickMagicCircle23(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (subMode == 0) {
            // Ability 23 warning circle -> spawns STONEWALL_23 at tick 60
            if (ageTicks <= 20 && ageTicks % 4 == 0) {
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 1.2F, 1.8F);
            }
            if (ageTicks == 60 && boss != null) {
                spawn(sl, boss, Kind.STONEWALL_23, getX(), arenaY(43.0), getZ(), 7.5F, 7.5F, 7.5F, 0.0F, 0.0F, 405);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 1.8F, 0.55F);
            }
            if (ageTicks >= 60) {
                sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
                        getX(), arenaY(57.2), getZ(), 3, 0.4, 0.0, 0.4, 0.0);
            }
        } else {
            // Ability 27 sun spear laser chain warning circle: hidden while waiting for ripple (age <= 0),
            // holds 1.0F for ticks 1..4, shrinks 5..24, erupts vertical FIRE_RAY at tick 25
            if (ageTicks <= 0) {
                setScale(0.0F, 0.0F, 0.0F);
                return;
            }
            float s = ageTicks <= 4 ? 1.0F : Math.max(0.05F, (25 - ageTicks) * 0.05F);
            setScale(s, 1.0F, s);
            if (ageTicks == 25 && boss != null) {
                SunConstructEntity ray = spawn(sl, boss, Kind.FIRE_RAY, getX(), arenaY(57.0), getZ(),
                        0.0F, 100.0F, 0.0F, 0.0F, 0.0F, 11);
                ray.withSubMode(5);
                sl.playSound(null, getX(), arenaY(57.5), getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.85F, 1.2F);
                discard();
            }
        }
    }

    private void tickStonewall23(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Rise 1..40 (+0.35/tick from Y=43 to Y=57), spawn sweeping BLUE_RAY at tick 60, retract 360..400
        if (ageTicks <= 40) {
            setPos(getX(), getY() + 0.35, getZ());
        } else if (ageTicks >= 360) {
            setPos(getX(), getY() - 0.35, getZ());
        }
        if (ageTicks == 60 && boss != null) {
            double tx = boss.getArenaOriginX() + (sl.random.nextInt(31) - 15);
            double tz = boss.getArenaOriginZ() + (sl.random.nextInt(31) - 15);
            var initialAim = CombatGeometry.aimRay(new Vec3(getX(), arenaY(69.0), getZ()), new Vec3(tx, arenaY(57.0), tz));
            SunConstructEntity ray = spawn(sl, boss, Kind.BLUE_RAY, getX(), arenaY(69.0), getZ(),
                    1.0F, 1.0F, 100.0F, initialAim.yaw(), initialAim.pitch(), 290);
            ray.withTarget(tx, arenaY(57.0), tz);
        }
        if (ageTicks >= 20 && ageTicks <= 360 && getY() >= arenaY(55.0)) {
            damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 1.35, -0.5, 4.0, 4.0F);
        }
    }

    private void tickBlueRay(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Move ground target anchor smoothly across arena, sweeping beam from pillar top (Y=69) toward anchor (Y=57)
        if (ageTicks >= 40) {
            cycleTick++;
            if (cycleTick == 1 || cycleTick >= 80) {
                LivingEntity p = aimTarget(sl, boss, 60.0);
                if (p != null) {
                    orbitAngle = (float) Math.toDegrees(Math.atan2(-(p.getX() - targetX), p.getZ() - targetZ));
                }
                cycleTick = 1;
            } else if (cycleTick == 40) {
                orbitAngle += sl.random.nextInt(81) - 40;
            }
            double rad = Math.toRadians(orbitAngle);
            targetX -= Math.sin(rad) * 0.4;
            targetZ += Math.cos(rad) * 0.4;
            if (boss != null) {
                targetX = Mth.clamp(targetX, boss.getArenaOriginX() - 18.0, boss.getArenaOriginX() + 18.0);
                targetZ = Mth.clamp(targetZ, boss.getArenaOriginZ() - 18.0, boss.getArenaOriginZ() + 18.0);
            }
            if (ageTicks % 2 == 0) {
                sendFx(sl, ParticleTypes.SMOKE, targetX, arenaY(57.2), targetZ, 2, 0.3, 0.05, 0.3, 0.0);
                sendFx(sl, ParticleTypes.LAVA, targetX, arenaY(57.2), targetZ, 1, 0.1, 0.05, 0.1, 0.0);
            }
            damageVictimsAlongRay(sl, boss, 0.0, 50.0, 0.45, 1.5F);
        }
        aimAtPoint(targetX, targetY, targetZ);
    }

    private void tickBarrier24(ServerLevel sl, LegendarySunSpiritEntity boss) {
        setScale(1.0F, SolarAltar.BLUE_HEIGHT * SolarAltar.wallFraction(ageTicks), SolarAltar.BLUE_REACH);
        setAngles(SolarAltar.wallYaw(ageTicks), 0.0F, 0.0F);
        if (ageTicks == 1) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.8F, 1.6F);
        }
        if (ageTicks >= 30 && ageTicks <= SolarAltar.WALL_LIFE - 10) {
            damageVictimsAlongGappedBarrier(sl, boss, SolarAltar.BLUE_RADIUS, 4.0F);
        }
    }

    private void damageVictimsAlongWall(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss, float radius, float damage) {
        Vec3 direction = forwardVec();
        float reach = getScaleZ();
        float height = getScaleY();
        AABB area = getBoundingBox().inflate(reach + radius, 0, reach + radius).expandTowards(0, height, 0);
        for (LivingEntity player : victimsIn(sl, boss, area)) {
            Vec3 center = player.getBoundingBox().getCenter().subtract(position());
            if (SolarAltar.touchesWall(center, direction, reach, height, radius)) {
                player.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(),
                        boss != null ? boss.scaledDamage(damage) : damage);
            }
        }
    }

    private void damageVictimsAlongGappedBarrier(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss, float radius, float damage) {
        Vec3 direction = forwardVec();
        float reach = getScaleZ();
        float height = getScaleY();
        AABB area = getBoundingBox().inflate(reach + radius, 0, reach + radius).expandTowards(0, height, 0);
        for (LivingEntity player : victimsIn(sl, boss, area)) {
            Vec3 center = player.getBoundingBox().getCenter().subtract(position());
            if (SolarAltar.touchesGappedBarrier(center, direction, height, radius)) {
                player.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(),
                        boss != null ? boss.scaledDamage(damage) : damage);
            }
        }
    }

    private void tickMagicCircle25(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks <= 20) {
            float xz = ageTicks * 0.4F;
            setScale(xz, 8.0F, xz);
        }
        if (ageTicks == 20 && boss != null) {
            spawn(sl, boss, Kind.STONE_CONE_25, getX(), getY() + 100.0, getZ(), 16.0F, 16.0F, 16.0F, 0.0F, 0.0F, 212);
        }
    }

    private void tickStoneCone25(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks <= 40) {
            setPos(getX(), getY() - 2.5, getZ());
        } else if (ageTicks <= 45) {
            setPos(getX(), getY() - 2.0, getZ());
        } else {
            setPos(getX(), getY() - 0.075, getZ());
        }
        if (ageTicks == 20 || ageTicks == 100) {
            sl.playSound(null, getX(), arenaY(58.0), getZ(), SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 1.6F, 0.85F);
        }
        if (ageTicks == 40) {
            sendFx(sl, ParticleTypes.EXPLOSION, getX(), arenaY(57.5), getZ(), 12, 2.0, 1.0, 2.0, 0.05);
            sl.playSound(null, getX(), arenaY(57.5), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8F, 0.8F);
        }
        if (ageTicks >= 40 && ageTicks <= 200) {
            if (ageTicks % 3 == 0) {
                sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
                        getX(), arenaY(57.2), getZ(), 5, 1.4, 0.0, 1.4, 0.0);
            }
            damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 3.3, 5.0F);
        }
    }

    private void tickSunArrow(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (!impacted) {
            if (ageTicks <= 40) {
                float s = ageTicks * 0.15F;
                setScale(s, s, s);
            } else if (ageTicks <= 60) {
                moveForward(-0.4); // windup pullback!
            } else {
                moveForward(2.27);
                if (getY() <= arenaY(57.5) || isInSolidBlock(sl)) {
                    impacted = true;
                    ageTicks = 0;
                    maxLife = 140;
                    setPos(getX(), Math.max(arenaY(57.0), getY()), getZ());
                    sendFx(sl, ParticleTypes.EXPLOSION, getX(), arenaY(57.5), getZ(), 1, 0, 0, 0, 0);
                    sl.playSound(null, getX(), arenaY(57.5), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8F, 0.9F);
                    damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 3.6, 8.0F);
                    // Spawn 8 radial laser chains outward spanning the full arena!
                    if (boss != null) {
                        for (int dir = 0; dir < 8; dir++) {
                            double ang = Math.toRadians(dir * 45.0);
                            for (int step = 1; step <= 14; step++) {
                                double cx = getX() - Math.sin(ang) * (step * 4.0);
                                double cz = getZ() + Math.cos(ang) * (step * 4.0);
                                if (Math.hypot(cx - boss.getArenaOriginX(), cz - boss.getArenaOriginZ()) > 23.5) break;
                                SunConstructEntity mc = spawn(sl, boss, Kind.MAGICAL_CIRCLE_23,
                                        cx, arenaY(57.1), cz, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 30);
                                mc.withSubMode(1).withAge(-step * 2); // ripple outward!
                            }
                        }
                    }
                }
            }
        } else if (ageTicks >= 139) {
            Vec3 back = forwardVec();
            for (int k = 0; k < 12; k++) {
                Vec3 p = position().subtract(back.scale(k));
                sendFx(sl, ParticleTypes.FLAME, p.x, p.y, p.z, 5, 0.3, 0.3, 0.3, 0.08);
            }
            discard();
        }
    }

    private void tickIceArrow(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (deflected) {
            // Super-fast counter ice spear flying straight into Boss!
            if (boss != null) {
                aimAtPoint(boss.getX(), boss.getY() + 1.0, boss.getZ());
            }
            moveForward(2.6);
            sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                    getX(), getY(), getZ(), 4, 0.25, 0.25, 0.25, 0.04);
            if (boss != null && !hitShieldAlready && this.distanceToSqr(boss.position().add(0, 1.0, 0)) <= 16.0) {
                hitShieldAlready = true;
                boss.onDeflectedIceHit(1500.0F, 100.0F);
                sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                        getX(), getY(), getZ(), 50, 1.0, 1.0, 1.0, 0.2);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.2F, 0.85F);
                discard();
            }
            return;
        }
        if (!impacted) {
            if (ageTicks <= 40) {
                float s = ageTicks * 0.15F;
                setScale(s, s, s);
            } else if (ageTicks <= 60) {
                moveForward(-0.4);
            } else {
                moveForward(2.27);
                if (getY() <= arenaY(57.5) || isInSolidBlock(sl)) {
                    impacted = true;
                    ageTicks = 0;
                    maxLife = 160;
                    setPos(getX(), Math.max(arenaY(57.0), getY()), getZ());
                    sendFx(sl, ParticleTypes.EXPLOSION, getX(), arenaY(57.5), getZ(), 1, 0, 0, 0, 0);
                    sl.playSound(null, getX(), arenaY(57.5), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F, 1.2F);
                    damageVictimsNearPoint(sl, boss, getX(), arenaY(57.0), getZ(), 3.0, 6.0F);
                    if (boss != null) {
                        for (Player p : boss.getNearbyArenaPlayers(sl)) {
                            p.displayClientMessage(Component.translatable("message.aether_reforged.sun_ice_spear_landed"), true);
                        }
                    } else {
                        for (Player p : sl.players()) {
                            if (p.distanceToSqr(getX(), arenaY(57.0), getZ()) <= 45.0 * 45.0) {
                                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_ice_spear_landed"), true);
                            }
                        }
                    }
                }
            }
        } else {
            // Embedded glowing Ice Spear waiting for player to walk near (distance <= 4.0) or punch!
            if (ageTicks % 4 == 0) {
                sendFx(sl, ParticleTypes.SNOWFLAKE, getX(), getY() + 1.0, getZ(), 4, 0.6, 0.8, 0.6, 0.04);
            }
            if (ageTicks >= 8) {
                LivingEntity near = nearbyVictim(sl, boss, arenaY(57.5), 4.2);
                if (near != null && (near instanceof Player || (boss != null && BossTargets.engaged(boss, near)))) {
                    launchIceArrowCounter(near);
                }
            }
        }
    }

    private void tickFireGhost(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks <= 30) {
            // Exact rise to arenaY(57.05) — strictly in the air block above floor Y=56!
            double nextY = (ageTicks == 30) ? arenaY(57.05) : (getY() + 7.05 / 30.0);
            setPos(getX(), nextY, getZ());
            if (ageTicks == 1) {
                aimAtTarget(sl, boss);
                setAngles(getSyncedYaw(), 0.0F, 0.0F);
            }
        } else {
            if (ageTicks == 31) {
                setPos(getX(), arenaY(57.05), getZ());
                this.variant = sl.random.nextInt(7) < 2 ? 1 : 2; // 2/7 home on player, 5/7 dash across arena
                if (variant == 2 && boss != null) {
                    aimAtPoint(boss.getArenaOriginX(), arenaY(57.5), boss.getArenaOriginZ());
                    setAngles(getSyncedYaw() + (sl.random.nextFloat() * 90.0F - 45.0F), 0.0F, 0.0F);
                }
            }
            if (ageTicks >= 40) {
                if (variant == 1) {
                    aimAtTarget(sl, boss);
                    setAngles(getSyncedYaw(), 0.0F, 0.0F);
                    moveForward(0.22);
                } else {
                    moveForward(0.36);
                }
                setPos(getX(), arenaY(57.05), getZ());
                if (isInSolidBlock(sl)) {
                    discard();
                    return;
                }
            }
        }
        // Bobbing visual & flame trail
        if (ageTicks % 3 == 0) {
            sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 0.7, getZ(), 1, 0.1, 0.1, 0.1, 0.0);
        }
        LivingEntity hit = nearbyVictim(sl, boss, getY() + 0.5, 0.75);
        if (hit != null) {
            damageVictimsNearPoint(sl, boss, getX(), getY(), getZ(), 2.0, -0.5, 2.0, 6.0F);
            sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.0, getZ(), 24, 0.5, 0.5, 0.5, 0.12);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.3F, 1.15F);
            discard();
        }
    }

    private void tickLavaLake(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Rise 1..60 (+0.132/tick from Y=50 to Y=57.9), burn players on ground 60..650, recede 650..710
        if (ageTicks <= 60) {
            setPos(getX(), getY() + 0.1323, getZ());
        } else if (ageTicks >= 650) {
            setPos(getX(), getY() - 0.1323, getZ());
        }
        if (ageTicks >= 60 && ageTicks <= 650 && ageTicks % 10 == 0 && boss != null) {
            AABB lavaBox = new AABB(
                    boss.getArenaOriginX() - 28, arenaY(46), boss.getArenaOriginZ() - 28,
                    boss.getArenaOriginX() + 28, arenaY(58.2), boss.getArenaOriginZ() + 28);
            for (LivingEntity p : victimsIn(sl, boss, lavaBox)) {
                p.hurt(new net.minecraft.world.damagesource.DamageSource(sl.damageSources().lava().typeHolder(), this, boss), boss.scaledDamage(6.0F));
            }
        }
    }

    private void tickLavaRay(ServerLevel sl, LegendarySunSpiritEntity boss) {
        // Ultimate Ability 29 horizontal molten beams orbiting in an exact 20x20 square then collapsing inward!
        int shift = Math.max(0, Math.min(80, this.fireCooldown));
        int stopOrbit = 210 - shift;
        int startCollapse = 220 - shift;
        int endBeam = 285 - shift;
        if (ageTicks > endBeam + 5) {
            discard();
            return;
        }
        if (ageTicks == 20) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.4F, 1.1F);
        }
        float w;
        if (ageTicks < 30) w = 0.0F;
        else if (ageTicks <= 33) w = (ageTicks - 29) * 0.15F;
        else if (ageTicks <= endBeam) w = 0.6F;
        else w = Math.max(0.0F, (endBeam + 5 - ageTicks) * 0.15F);
        setScale(140.0F, w, w);

        if (ageTicks < 33 && ageTicks % 2 == 0 && boss != null) {
            sendFx(sl, ParticleTypes.FLAME, getX(), getY(), boss.getArenaOriginZ() - 70.0, 3, 0.5, 0.5, 0.5, 0.02);
        }
        if (ageTicks >= 35 && ageTicks <= stopOrbit) {
            cycleTick = (cycleTick % 80) + 1;
            if (cycleTick <= 20) setPos(getX(), getY() + 1.0, getZ());
            else if (cycleTick <= 40) setPos(getX() - 1.0, getY(), getZ());
            else if (cycleTick <= 60) setPos(getX(), getY() - 1.0, getZ());
            else setPos(getX() + 1.0, getY(), getZ());
        } else if (ageTicks >= startCollapse) {
            // Collapse straight inward toward the square center (matching BossRush ray_control!)
            if (cycleTick <= 20) setPos(getX() - 0.6, getY(), getZ());
            else if (cycleTick <= 40) setPos(getX(), getY() - 0.6, getZ());
            else if (cycleTick <= 60) setPos(getX() + 0.6, getY(), getZ());
            else setPos(getX(), getY() + 0.6, getZ());
        }
        if (ageTicks >= 33 && ageTicks <= endBeam && ageTicks % 5 == 0) {
            // Line along Z at (getX(), getY())
            AABB beamBox = new AABB(getX() - 1.05, getY() - 1.05, getZ() - 70.0, getX() + 1.05, getY() + 1.05, getZ() + 70.0);
            for (LivingEntity p : victimsIn(sl, boss, beamBox)) {
                p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(),
                        boss != null ? boss.scaledDamage(4.0F) : 4.0F);
            }
        }
    }

    private void tickMagicCircle29() {
        float s;
        if (ageTicks <= 60) s = Math.max(1.0F, ageTicks * 1.0F);
        else if (ageTicks <= 660) s = 60.0F;
        else s = Math.max(0.0F, (720 - ageTicks) * 1.0F);
        setScale(s, s, s);
        // magical_circle_29.json is authored in the vertical XY plane facing +/-Z; spin around Z!
        setAngles(0.0F, 0.0F, getSyncedRoll() + 0.6F);
    }

    private void tickStonewall29(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks == 2) {
            setScale(16.0F, 16.0F, 16.0F);
        }
        setPos(getX(), getY(), getZ() + 0.55); // flying South across cavern
        if (ageTicks % 3 == 0) {
            AABB box = new AABB(getX() - 1.5, getY() - 1.5, getZ() - 6.0, getX() + 1.5, getY() + 1.5, getZ() + 6.0);
            for (LivingEntity p : victimsIn(sl, boss, box)) {
                p.hurt(boss != null ? sl.damageSources().mobAttack(boss) : sl.damageSources().fallingBlock(this),
                        boss != null ? boss.scaledDamage(5.0F) : 5.0F);
            }
        }
    }

    private void tickYRayWarning(ServerLevel sl, LegendarySunSpiritEntity boss) {
        if (ageTicks == 40 && boss != null) {
            spawn(sl, boss, Kind.Y_RAY_PILLAR, getX(), arenaY(57.0), getZ(), 7.0F, 4.0F, 7.0F, 0.0F, 0.0F, 126);
            sl.playSound(null, getX(), arenaY(65.0), getZ(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 1.8F, 0.5F);
            discard();
        }
    }

    private void tickYRayPillar(ServerLevel sl, LegendarySunSpiritEntity boss) {
        float h;
        if (ageTicks <= 25) h = ageTicks * 4.0F;
        else if (ageTicks <= 100) h = 100.0F;
        else h = Math.max(0.0F, (125 - ageTicks) * 4.0F);
        setScale(7.0F, h, 7.0F);
        if (ageTicks >= 10 && ageTicks <= 115 && ageTicks % 5 == 0) {
            AABB col = new AABB(getX() - 3.4, arenaY(56.0), getZ() - 3.4, getX() + 3.4, arenaY(156.0), getZ() + 3.4);
            for (LivingEntity p : victimsIn(sl, boss, col)) {
                p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().inFire(),
                        boss != null ? boss.scaledDamage(4.0F) : 4.0F);
            }
        }
    }

    // =========================================================================
    // Geometry & Damage Helpers
    // =========================================================================

    private Vec3 forwardVec() {
        float yawRad = (float) Math.toRadians(getSyncedYaw());
        float pitchRad = (float) Math.toRadians(getSyncedPitch());
        double cp = Math.cos(pitchRad);
        return new Vec3(-Math.sin(yawRad) * cp, -Math.sin(pitchRad), Math.cos(yawRad) * cp);
    }

    private void moveForward(double dist) {
        Vec3 f = forwardVec();
        setPos(getX() + f.x * dist, getY() + f.y * dist, getZ() + f.z * dist);
    }

    // Homing skills follow the assigned mob. For multiplayer retain nearest-player targeting.
    private LivingEntity aimTarget(ServerLevel sl, LegendarySunSpiritEntity boss, double range) {
        if (boss == null) return null;
        if (BossTargets.hasMobTarget(boss)) return boss.getTarget();
        return sl.getNearestPlayer(getX(), getY(), getZ(), range,
                candidate -> candidate instanceof Player player && BossTargets.canHit(boss, player));
    }

    private java.util.List<LivingEntity> victimsIn(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss, AABB area) {
        if (boss != null) {
            java.util.List<LivingEntity> cached = boss.getCachedArenaVictims(sl);
            if (cached.isEmpty()) return java.util.List.of();
            java.util.List<LivingEntity> filtered = null;
            for (LivingEntity e : cached) {
                if (e.isAlive() && area.intersects(e.getBoundingBox())) {
                    if (filtered == null) filtered = new java.util.ArrayList<>(cached.size());
                    filtered.add(e);
                }
            }
            return filtered != null ? filtered : java.util.List.of();
        }
        return sl.getEntitiesOfClass(LivingEntity.class, area, victim -> BossTargets.canHit(boss, victim));
    }

    private LivingEntity nearbyVictim(ServerLevel sl, LegendarySunSpiritEntity boss, double y, double radius) {
        AABB area = AABB.ofSize(new Vec3(getX(), y, getZ()), radius * 2, radius * 2, radius * 2);
        double r2 = radius * radius;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity victim : victimsIn(sl, boss, area)) {
            double d2 = victim.distanceToSqr(getX(), y, getZ());
            if (d2 <= r2) {
                double selfDist = this.distanceToSqr(victim);
                if (selfDist < bestDist) {
                    bestDist = selfDist;
                    best = victim;
                }
            }
        }
        return best;
    }

    private void aimAtTarget(ServerLevel sl, LegendarySunSpiritEntity boss) {
        LivingEntity p = aimTarget(sl, boss, 80.0);
        if (p != null) {
            aimAtPoint(p.getX(), p.getY() + 1.0, p.getZ());
        }
    }

    private void aimGroundRay(float width) {
        // fireray.json spans exactly one model unit from the emitter along local +Y.
        var aim = CombatGeometry.aimRay(position(), new Vec3(targetX, targetY, targetZ));
        setAngles(aim.yaw(), aim.pitch(), 0);
        setScale(width, aim.length(), width);
    }

    private void aimAtPoint(double tx, double ty, double tz) {
        var aim = CombatGeometry.aimRay(position(), new Vec3(tx, ty, tz));
        setAngles(aim.yaw(), aim.pitch(), getSyncedRoll());
    }

    private boolean isInSolidBlock(ServerLevel sl) {
        BlockPos bp = blockPosition();
        var st = sl.getBlockState(bp);
        return !st.isAir() && !st.is(Blocks.BARRIER) && !st.is(Blocks.LIGHT) && st.blocksMotion();
    }

    private void damageVictimsNear(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss, double radius, float baseDmg, boolean magic) {
        damageVictimsNearPoint(sl, boss, getX(), getY(), getZ(), radius, baseDmg);
    }

    private void damageVictimsNearPoint(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss,
                                        double x, double y, double z, double radius, float baseDmg) {
        damageVictimsNearPoint(sl, boss, x, y, z, radius, -1.5, 2.5, baseDmg);
    }

    private void damageVictimsNearPoint(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss,
                                        double x, double y, double z, double radius,
                                        double minDy, double maxDy, float baseDmg) {
        AABB box = new AABB(x - radius, y + minDy, z - radius, x + radius, y + maxDy, z + radius);
        float dmg = boss != null ? boss.scaledDamage(baseDmg) : baseDmg;
        double r2 = radius * radius;
        for (LivingEntity p : victimsIn(sl, boss, box)) {
            double d2 = (p.getX() - x) * (p.getX() - x) + (p.getZ() - z) * (p.getZ() - z);
            if (d2 <= r2) {
                p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(), dmg);
            }
        }
    }

    private void damageVictimsAlongSegment(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss,
                                           Vec3 from, Vec3 to, double radius, float baseDmg) {
        AABB box = new AABB(
                Math.min(from.x, to.x) - radius, Math.min(from.y, to.y) - radius, Math.min(from.z, to.z) - radius,
                Math.max(from.x, to.x) + radius, Math.max(from.y, to.y) + radius, Math.max(from.z, to.z) + radius);
        float dmg = boss != null ? boss.scaledDamage(baseDmg) : baseDmg;
        for (LivingEntity p : victimsIn(sl, boss, box)) {
            Vec3 center = p.getBoundingBox().getCenter();
            double hitR = radius + Math.max(p.getBbWidth() * 0.4, 0.25);
            if (CombatGeometry.distanceToSegment(from, to, center) <= hitR) {
                p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(), dmg);
            }
        }
    }

    private void damageVictimsAlongRay(ServerLevel sl, @Nullable LegendarySunSpiritEntity boss,
                                       double minT, double maxT, double hitRadius, float baseDmg) {
        Vec3 origin = position();
        Vec3 dir = forwardVec();
        double r2 = hitRadius * hitRadius;
        float dmg = boss != null ? boss.scaledDamage(baseDmg) : baseDmg;
        AABB search = new AABB(origin.x - 52, origin.y - 25, origin.z - 52, origin.x + 52, origin.y + 25, origin.z + 52);
        for (LivingEntity p : victimsIn(sl, boss, search)) {
            Vec3 pt = p.getBoundingBox().getCenter();
            Vec3 rel = pt.subtract(origin);
            double t = rel.dot(dir);
            if (t >= minT && t <= maxT) {
                Vec3 closest = origin.add(dir.scale(t));
                if (closest.distanceToSqr(pt) <= r2) {
                    p.hurt(boss != null ? sl.damageSources().indirectMagic(this, boss) : sl.damageSources().magic(), dmg);
                }
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setKind(Kind.byId(tag.getInt("Kind")));
        setVisualState(tag.getInt("VS"));
        this.ageTicks = tag.getInt("Age");
        this.maxLife = tag.getInt("MaxLife");
        if (this.maxLife <= 0) this.maxLife = 120;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Kind", getKind().id);
        tag.putInt("VS", getVisualState());
        tag.putInt("Age", this.ageTicks);
        tag.putInt("MaxLife", this.maxLife);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSqr) {
        return distSqr < 220.0 * 220.0;
    }
}
