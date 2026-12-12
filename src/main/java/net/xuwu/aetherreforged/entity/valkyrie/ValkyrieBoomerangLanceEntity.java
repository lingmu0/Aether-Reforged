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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Thrown Boomerang Lance for Skill 2 (spear_boomerang).
 * Phase 0 (FLYING_OUT): Rockets to target's foot position, piercing players in flight.
 * Phase 1 (PLANTED): Drives into ground with a crackling golden lightning pillar & periodic shock pulses while tethered to Queen.
 * Phase 2 (RETURNING): Telekinetically ripped back in a high-speed straight line to the Queen's hand, impaling anyone between!
 */
public class ValkyrieBoomerangLanceEntity extends Entity {
    public static final int PHASE_OUT = 0;
    public static final int PHASE_PLANTED = 1;
    public static final int PHASE_RETURN = 2;

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(ValkyrieBoomerangLanceEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(ValkyrieBoomerangLanceEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_LANCE_YAW =
            SynchedEntityData.defineId(ValkyrieBoomerangLanceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LANCE_PITCH =
            SynchedEntityData.defineId(ValkyrieBoomerangLanceEntity.class, EntityDataSerializers.FLOAT);

    private static final DustParticleOptions GOLD_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.34F), 1.05F);
    private static final DustParticleOptions WHITE_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.99F, 0.88F), 0.92F);

    @Nullable
    private UUID ownerUuid;
    private Vec3 startPos = Vec3.ZERO;
    private Vec3 targetPos = Vec3.ZERO;
    private float damage = 10.0F;
    private int ageTicks = 0;
    private int phaseTicks = 0;
    private final Set<Integer> hitOnOutbound = new HashSet<>();
    private final Set<Integer> hitOnReturn = new HashSet<>();

    public ValkyrieBoomerangLanceEntity(EntityType<? extends ValkyrieBoomerangLanceEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ValkyrieBoomerangLanceEntity(Level level, RemasteredValkyrieQueenEntity owner,
                                        Vec3 startPos, Vec3 targetPos, float damage) {
        this(ModRegistries.VALKYRIE_BOOMERANG_LANCE.get(), level);
        this.ownerUuid = owner.getUUID();
        this.entityData.set(DATA_OWNER_ID, owner.getId());
        this.startPos = startPos;
        this.targetPos = targetPos;
        this.damage = damage;
        this.setPos(startPos.x, startPos.y, startPos.z);
        orientAlong(targetPos.subtract(startPos));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PHASE, PHASE_OUT);
        builder.define(DATA_OWNER_ID, -1);
        builder.define(DATA_LANCE_YAW, 0.0F);
        builder.define(DATA_LANCE_PITCH, 0.0F);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public int getOwnerEntityId() {
        return this.entityData.get(DATA_OWNER_ID);
    }

    public float getLanceYaw() {
        return this.entityData.get(DATA_LANCE_YAW);
    }

    public float getLancePitch() {
        return this.entityData.get(DATA_LANCE_PITCH);
    }

    private void orientAlong(Vec3 dir) {
        if (dir.lengthSqr() < 1.0e-5) {
            return;
        }
        Vec3 n = dir.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-n.x, n.z));
        float horiz = (float) Math.hypot(n.x, n.z);
        float pitch = (float) Math.toDegrees(Math.atan2(-n.y, horiz));
        this.entityData.set(DATA_LANCE_YAW, yaw);
        this.entityData.set(DATA_LANCE_PITCH, pitch);
    }

    public void beginRecall() {
        if (this.getPhase() == PHASE_RETURN) {
            return;
        }
        this.entityData.set(DATA_PHASE, PHASE_RETURN);
        this.phaseTicks = 0;
        this.hitOnReturn.clear();
        this.playSound(SoundEvents.TRIDENT_RETURN, 1.85F, 1.15F);
        this.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.65F, 1.25F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(WHITE_SPARK, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.45, 0.85, 0.45, 0.14);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.2, this.getZ(), 20, 0.4, 0.8, 0.4, 0.22);
        }
    }

    @Nullable
    private RemasteredValkyrieQueenEntity findOwner(ServerLevel sl) {
        if (this.ownerUuid == null) {
            return null;
        }
        Entity e = sl.getEntity(this.ownerUuid);
        return e instanceof RemasteredValkyrieQueenEntity queen ? queen : null;
    }

    @Override
    public void tick() {
        super.tick();
        this.ageTicks++;
        this.phaseTicks++;

        if (this.level().isClientSide()) {
            tickClientParticles();
            return;
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        RemasteredValkyrieQueenEntity owner = findOwner(sl);
        if (owner == null || !owner.isAlive() || owner.isStaggered() || this.ageTicks > 110) {
            if (owner != null) {
                owner.onBoomerangLanceCaught();
            }
            this.discard();
            return;
        }

        int phase = this.getPhase();
        if (phase == PHASE_OUT) {
            int flightDuration = 9;
            float u = Mth.clamp(this.phaseTicks / (float) flightDuration, 0.0F, 1.0F);
            Vec3 prev = this.position();
            Vec3 next = this.startPos.lerp(this.targetPos, u);
            this.setPos(next.x, next.y, next.z);
            orientAlong(next.subtract(prev));
            hurtPlayersAlongSegment(sl, owner, prev, next, 1.25, this.damage, this.hitOnOutbound);

            if (this.phaseTicks >= flightDuration) {
                this.setPos(this.targetPos.x, this.targetPos.y, this.targetPos.z);
                this.entityData.set(DATA_PHASE, PHASE_PLANTED);
                this.phaseTicks = 0;
                // Planted nearly vertically with dramatic forward slant into stone
                this.entityData.set(DATA_LANCE_PITCH, 76.0F);
                this.playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.8F, 1.05F);
                this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.65F, 1.25F);
                ModNetworking.broadcastCameraShake(sl, this.targetPos, 0.85F, 12);
                sl.sendParticles(GOLD_SPARK, this.targetPos.x, this.targetPos.y + 0.6, this.targetPos.z, 34, 0.9, 0.5, 0.9, 0.12);
                sl.sendParticles(ParticleTypes.END_ROD, this.targetPos.x, this.targetPos.y + 1.2, this.targetPos.z, 22, 0.5, 1.4, 0.5, 0.14);
                damagePlantedRadius(sl, owner, 3.2, this.damage * 0.85F);
            }
        } else if (phase == PHASE_PLANTED) {
            // Periodic golden lightning tremor around planted spear every 11 ticks
            if (this.phaseTicks == 11 || this.phaseTicks == 22 || this.phaseTicks == 31) {
                this.playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.95F, 1.45F + this.random.nextFloat() * 0.25F);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.4, this.getZ(), 18, 1.1, 1.2, 1.1, 0.18);
                damagePlantedRadius(sl, owner, 2.85, this.damage * 0.58F);
            }
            if (this.phaseTicks >= 34) {
                beginRecall();
            }
        } else if (phase == PHASE_RETURN) {
            Vec3 handTarget = owner.position().add(0.0, 2.1, 0.0);
            Vec3 prev = this.position();
            Vec3 toHand = handTarget.subtract(prev);
            double dist = toHand.length();
            double speed = 2.25;
            if (dist <= speed + 0.65 || this.phaseTicks >= 16) {
                hurtPlayersAlongSegment(sl, owner, prev, handTarget, 1.35, this.damage * 1.15F, this.hitOnReturn);
                this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 1.35F);
                this.playSound(SoundEvents.SHIELD_BLOCK, 1.1F, 1.45F);
                sl.sendParticles(WHITE_SPARK, handTarget.x, handTarget.y, handTarget.z, 22, 0.45, 0.45, 0.45, 0.14);
                owner.onBoomerangLanceCaught();
                this.discard();
                return;
            }
            Vec3 step = toHand.normalize().scale(speed);
            Vec3 next = prev.add(step);
            this.setPos(next.x, next.y, next.z);
            orientAlong(step);
            hurtPlayersAlongSegment(sl, owner, prev, next, 1.35, this.damage * 1.15F, this.hitOnReturn);
        }
    }

    private void tickClientParticles() {
        int phase = this.getPhase();
        if (phase == PHASE_PLANTED) {
            if (this.tickCount % 2 == 0) {
                double a = this.tickCount * 0.55;
                this.level().addParticle(GOLD_SPARK,
                        this.getX() + Math.cos(a) * 0.65,
                        this.getY() + 0.3 + (this.tickCount % 10) * 0.25,
                        this.getZ() + Math.sin(a) * 0.65,
                        0.0, 0.06, 0.0);
            }
            if (this.tickCount % 3 == 0) {
                this.level().addParticle(ParticleTypes.END_ROD,
                        this.getX(), this.getY() + 1.8, this.getZ(), 0.0, 0.08, 0.0);
            }
        } else {
            this.level().addParticle(WHITE_SPARK, this.getX(), this.getY() + 0.2, this.getZ(), 0.0, 0.01, 0.0);
            this.level().addParticle(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.2, this.getZ(), 0.0, 0.02, 0.0);
        }
    }

    private void hurtPlayersAlongSegment(ServerLevel sl, RemasteredValkyrieQueenEntity owner,
                                         Vec3 a, Vec3 b, double radius, float dmg, Set<Integer> alreadyHit) {
        AABB box = new AABB(a, b).inflate(radius);
        Vec3 ab = b.subtract(a);
        double abLenSq = Math.max(1.0e-5, ab.lengthSqr());
        Vec3 pushDir = ab.lengthSqr() > 1.0e-5 ? ab.normalize() : new Vec3(0.0, 0.0, 1.0);

        for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, owner::isValidHostileTarget)) {
            if (alreadyHit.contains(victim.getId())) {
                continue;
            }
            Vec3 pCenter = victim.getBoundingBox().getCenter();
            double t = Mth.clamp(pCenter.subtract(a).dot(ab) / abLenSq, 0.0, 1.0);
            Vec3 closest = a.add(ab.scale(t));
            if (closest.distanceToSqr(pCenter) <= radius * radius) {
                alreadyHit.add(victim.getId());
                victim.hurt(this.damageSources().mobAttack(owner), dmg);
                victim.push(pushDir.x * 0.85, 0.34, pushDir.z * 0.85);
                victim.hurtMarked = true;
                this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.45F, 1.15F);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pCenter.x, pCenter.y, pCenter.z, 14, 0.3, 0.3, 0.3, 0.18);
            }
        }
    }

    private void damagePlantedRadius(ServerLevel sl, RemasteredValkyrieQueenEntity owner, double radius, float dmg) {
        AABB box = this.getBoundingBox().inflate(radius, 3.0, radius);
        for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, owner::isValidHostileTarget)) {
            double horizSq = (victim.getX() - this.getX()) * (victim.getX() - this.getX())
                    + (victim.getZ() - this.getZ()) * (victim.getZ() - this.getZ());
            if (horizSq <= radius * radius && Math.abs(victim.getY() - this.getY()) <= 3.2) {
                victim.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().lightningBolt().typeHolder(), this, owner), dmg);
                Vec3 away = victim.position().subtract(this.position());
                Vec3 flat = new Vec3(away.x, 0.0, away.z);
                if (flat.lengthSqr() > 1.0e-4) {
                    flat = flat.normalize();
                    victim.push(flat.x * 0.55, 0.28, flat.z * 0.55);
                    victim.hurtMarked = true;
                }
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) this.ownerUuid = tag.getUUID("Owner");
        this.damage = tag.getFloat("Damage");
        this.ageTicks = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) tag.putUUID("Owner", this.ownerUuid);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Age", this.ageTicks);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0 * 96.0;
    }
}
