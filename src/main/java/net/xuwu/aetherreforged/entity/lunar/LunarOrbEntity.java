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
import java.util.List;
import java.util.UUID;

/**
 * Dual-purpose Cataclysm/Rennala crystalline projectile spawned by Astral Lunaris:
 * - MODE_GLINTBLADE (0): Rennala-inspired floating delayed Star-Sword (辉月剑阵). Hovers gracefully in a crescent
 *   array overhead aiming dead-straight at its target with a glowing laser lock-on sightline, then rockets forward
 *   on cue and bursts on impact or mirror-sea surface contact!
 * - MODE_PORTAL_LANCE (1): Onyx-inspired blazing high-velocity Starlight Lance (万隙星门) fired immediately from
 *   floating non-pixel spatial rift gates!
 */
public class LunarOrbEntity extends Entity {
    public static final int MODE_GLINTBLADE = 0;
    public static final int MODE_PORTAL_LANCE = 1;
    public static final int MODE_DANMAKU_BOLT = 2;

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_LAUNCHED =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_AIM_X =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_Y =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_Z =
            SynchedEntityData.defineId(LunarOrbEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID targetUuid;
    private float damage = 10.5F;
    private int delayTicks = 14;
    private int maxLife = 80;
    private double floorY = 64.0;
    private double launchSpeed = 1.65;

    // Client-side smooth lerp state
    private int clientLerpSteps = 0;
    private double clientLerpX, clientLerpY, clientLerpZ;

    public LunarOrbEntity(EntityType<? extends LunarOrbEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /**
     * Initializes a Rennala-style delayed floating Glintblade Star-Sword hovering overhead before firing.
     */
    public void initGlintblade(LivingEntity owner, @Nullable LivingEntity target, Vec3 spawnPos,
                               int fireDelayTicks, float dmg, double floorY, boolean phaseTwo) {
        this.ownerUuid = owner.getUUID();
        this.targetUuid = target != null ? target.getUUID() : null;
        this.damage = dmg;
        this.delayTicks = Math.max(6, fireDelayTicks);
        this.maxLife = this.delayTicks + 42;
        this.floorY = floorY;
        this.launchSpeed = phaseTwo ? 1.85 : 1.58;

        this.entityData.set(DATA_MODE, MODE_GLINTBLADE);
        this.entityData.set(DATA_PHASE2, phaseTwo);
        this.entityData.set(DATA_LAUNCHED, false);
        setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        setDeltaMovement(Vec3.ZERO);

        Vec3 aim = target != null
                ? target.getBoundingBox().getCenter().subtract(spawnPos).normalize()
                : Vec3.directionFromRotation(0.0F, owner.getYRot());
        setAimDir(aim);
    }

    /**
     * Initializes an Onyx-style blazing Starlight Lance firing immediately through a floating spatial rift gate.
     */
    public void initPortalLance(LivingEntity owner, Vec3 spawnPos, Vec3 dir, float dmg,
                                double floorY, boolean phaseTwo) {
        this.ownerUuid = owner.getUUID();
        this.damage = dmg;
        this.delayTicks = 0;
        this.maxLife = 40;
        this.floorY = floorY;
        this.launchSpeed = phaseTwo ? 1.95 : 1.70;

        Vec3 norm = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, 0, 1);
        this.entityData.set(DATA_MODE, MODE_PORTAL_LANCE);
        this.entityData.set(DATA_PHASE2, phaseTwo);
        this.entityData.set(DATA_LAUNCHED, true);
        setAimDir(norm);
        setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        setDeltaMovement(norm.scale(launchSpeed));
    }

    /**
     * Initializes a readable, fair horizontal bullet-hell star-bolt (星穹万华 · 苍月弹幕轮)
     * with tight honest collision so players can weave cleanly through multi-wave 360° patterns.
     */
    public void initDanmakuBolt(LivingEntity owner, Vec3 spawnPos, Vec3 horizDir, double speed,
                                float dmg, double floorY, int lifeTicks, boolean magentaVariant) {
        this.ownerUuid = owner.getUUID();
        this.damage = dmg;
        this.delayTicks = 0;
        this.maxLife = Math.max(30, lifeTicks);
        this.floorY = floorY;
        this.launchSpeed = speed;

        Vec3 norm = new Vec3(horizDir.x, 0.0, horizDir.z);
        norm = norm.lengthSqr() > 1e-4 ? norm.normalize() : new Vec3(0, 0, 1);
        this.entityData.set(DATA_MODE, MODE_DANMAKU_BOLT);
        this.entityData.set(DATA_PHASE2, magentaVariant);
        this.entityData.set(DATA_LAUNCHED, true);
        setAimDir(norm);
        setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        setDeltaMovement(norm.scale(speed));
        this.hasImpulse = true;
    }

    private void setAimDir(Vec3 norm) {
        this.entityData.set(DATA_AIM_X, (float) norm.x);
        this.entityData.set(DATA_AIM_Y, (float) norm.y);
        this.entityData.set(DATA_AIM_Z, (float) norm.z);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_MODE, MODE_GLINTBLADE);
        this.entityData.define(DATA_PHASE2, false);
        this.entityData.define(DATA_LAUNCHED, false);
        this.entityData.define(DATA_AIM_X, 0.0F);
        this.entityData.define(DATA_AIM_Y, 0.0F);
        this.entityData.define(DATA_AIM_Z, 1.0F);
    }

    public int getMode() { return entityData.get(DATA_MODE); }
    public boolean isPhaseTwo() { return entityData.get(DATA_PHASE2); }
    public boolean isLaunched() { return entityData.get(DATA_LAUNCHED); }

    public Vec3 getAimDir() {
        Vec3 v = new Vec3(entityData.get(DATA_AIM_X), entityData.get(DATA_AIM_Y), entityData.get(DATA_AIM_Z));
        return v.lengthSqr() > 1e-5 ? v.normalize() : new Vec3(0, 0, 1);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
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
            } else if (isLaunched()) {
                Vec3 v = getDeltaMovement();
                if (v.lengthSqr() > 1e-4) {
                    setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
                }
            }
            return;
        }

        if (tickCount > maxLife) {
            discard();
            return;
        }

        ServerLevel sl = (ServerLevel) level();

        if (!isLaunched()) {
            // Smoothly track target while hovering until 4 ticks before launch (locks in fair telegraph!)
            if (tickCount < delayTicks - 4 && targetUuid != null
                    && sl.getEntity(targetUuid) instanceof LivingEntity target && target.isAlive()) {
                Vec3 desired = target.getBoundingBox().getCenter().subtract(position());
                if (desired.lengthSqr() > 0.04) {
                    setAimDir(getAimDir().lerp(desired.normalize(), 0.28).normalize());
                }
            }
            if (tickCount == delayTicks - 4) {
                Vec3 end = position().add(getAimDir().scale(28.0));
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RAY,
                        position(), end, 0.12F, 5, isPhaseTwo() ? 0xB8E090FF : 0xB88CEEFF);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.85F, 1.65F);
            }
            if (tickCount >= delayTicks) {
                entityData.set(DATA_LAUNCHED, true);
                Vec3 vel = getAimDir().scale(launchSpeed);
                setDeltaMovement(vel);
                this.hasImpulse = true;
                sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THROW, SoundSource.HOSTILE, 0.95F, 1.55F);
            }
            return;
        }

        // High-speed flight & continuous swept segment collision (never tunnels through players!)
        Vec3 prevPos = position();
        Vec3 vel = getDeltaMovement();
        Vec3 nextPos = prevPos.add(vel);
        setPos(nextPos.x, nextPos.y, nextPos.z);

        boolean danmaku = (getMode() == MODE_DANMAKU_BOLT);
        // Tight honest bullet-hell collision for danmaku bolts so weaving between gaps feels fair & crisp!
        AABB sweep = new AABB(prevPos, nextPos).inflate(danmaku ? 0.24 : 0.75);
        List<LivingEntity> hits = sl.getEntitiesOfClass(LivingEntity.class, sweep,
                e -> e.isAlive() && !e.isSpectator()
                        && !(e instanceof AstralLunarisEntity)
                        && !(e instanceof StarGuardian)
                        && !(e instanceof Player p && p.isCreative())
                        && (ownerUuid == null || !e.getUUID().equals(ownerUuid)));
        if (!hits.isEmpty()) {
            LivingEntity victim = hits.get(0);
            Entity owner = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
            DamageSource src = owner instanceof LivingEntity lo
                    ? sl.damageSources().indirectMagic(this, lo)
                    : sl.damageSources().magic();
            victim.hurt(src, damage);
            Vec3 kb = vel.lengthSqr() > 1e-4 ? vel.normalize().scale(danmaku ? 0.28 : 0.45) : Vec3.ZERO;
            victim.push(kb.x, danmaku ? 0.14 : 0.20, kb.z);
            victim.hurtMarked = true;
            if (danmaku) {
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.7F, 1.75F);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                        nextPos, nextPos, 0.85F, 8, isPhaseTwo() ? 0xFFE296FF : 0xFF8CF2FF);
                discard();
            } else {
                burstAndDiscard(sl, nextPos);
            }
            return;
        }

        // Impact mirror-sea surface with a crisp water-light splash ring (skipped for horizontal danmaku bolts)
        if (!danmaku && nextPos.y <= floorY + 0.15) {
            Vec3 hitFloor = new Vec3(nextPos.x, floorY + 0.08, nextPos.z);
            sl.sendParticles(ParticleTypes.SPLASH, hitFloor.x, hitFloor.y + 0.15, hitFloor.z, 18, 0.8, 0.25, 0.8, 0.14);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    hitFloor, hitFloor, 2.8F, 10, isPhaseTwo() ? 0xDDDA88FF : 0xDD84ECFF);
            // Tiny splash AOE right on blade impact point
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(hitFloor, hitFloor).inflate(2.1, 2.0, 2.1),
                    ent -> ent.isAlive() && !ent.isSpectator()
                            && !(ent instanceof AstralLunarisEntity)
                            && !(ent instanceof StarGuardian)
                            && !(ent instanceof Player p && p.isCreative()))) {
                Entity owner = ownerUuid != null ? sl.getEntity(ownerUuid) : null;
                DamageSource src = owner instanceof LivingEntity lo
                        ? sl.damageSources().indirectMagic(this, lo)
                        : sl.damageSources().magic();
                e.hurt(src, damage * 0.72F);
            }
            burstAndDiscard(sl, hitFloor);
            return;
        }
        // Outside Lunar Expanse (e.g. Diamond Acropolis rooms), burst cleanly on solid block impact!
        if (!danmaku && !net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager.isInLunarExpanse(sl)) {
            net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(nextPos);
            if (sl.getBlockState(bp).isSolidRender(sl, bp)) {
                burstAndDiscard(sl, nextPos);
            }
        }
    }

    private void burstAndDiscard(ServerLevel sl, Vec3 at) {
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.9F, 1.35F);
        sl.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.2, at.z, 10, 0.3, 0.3, 0.3, 0.07);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                at, at, 1.4F, 10, isPhaseTwo() ? 0xFFE296FF : 0xFF8CF2FF);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        if (tag.hasUUID("Target")) targetUuid = tag.getUUID("Target");
        damage = tag.getFloat("Damage");
        delayTicks = tag.getInt("Delay");
        maxLife = tag.getInt("MaxLife");
        floorY = tag.getDouble("FloorY");
        entityData.set(DATA_MODE, tag.getInt("Mode"));
        entityData.set(DATA_PHASE2, tag.getBoolean("Phase2"));
        entityData.set(DATA_LAUNCHED, tag.getBoolean("Launched"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        if (targetUuid != null) tag.putUUID("Target", targetUuid);
        tag.putFloat("Damage", damage);
        tag.putInt("Delay", delayTicks);
        tag.putInt("MaxLife", maxLife);
        tag.putDouble("FloorY", floorY);
        tag.putInt("Mode", getMode());
        tag.putBoolean("Phase2", isPhaseTwo());
        tag.putBoolean("Launched", isLaunched());
    }
}
