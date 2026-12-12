package net.xuwu.aetherreforged.entity.valkyrie;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;

/**
 * Sky-falling celestial light spear summoned during Valkyrie Queen Phase II ("Spears of Heaven").
 * Telegraphs a cross sigil on the floor, then plunges down and triggers a cross lightning burst.
 */
public class ValkyrieHeavenSpearEntity extends Projectile {
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(ValkyrieHeavenSpearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_THROWN =
            SynchedEntityData.defineId(ValkyrieHeavenSpearEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int DELAY_TICKS = 22;

    private float damage = 9.0F;

    public ValkyrieHeavenSpearEntity(EntityType<? extends ValkyrieHeavenSpearEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ValkyrieHeavenSpearEntity(Level level, LivingEntity owner, Vec3 groundPos, float damage) {
        this(ModRegistries.VALKYRIE_HEAVEN_SPEAR.get(), level);
        this.setOwner(owner);
        this.damage = damage;
        this.setPos(groundPos);
    }

    public static ValkyrieHeavenSpearEntity thrown(Level level, ValkyrieGuardEntity owner, Vec3 origin, Vec3 velocity, float damage) {
        var spear = new ValkyrieHeavenSpearEntity(level, owner, origin, damage);
        spear.entityData.set(DATA_THROWN, true);
        spear.setDeltaMovement(velocity);
        return spear;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_AGE, 0).define(DATA_THROWN, false);
    }

    public int getAge() {
        return this.entityData.get(DATA_AGE);
    }

    public boolean isThrown() {
        return this.entityData.get(DATA_THROWN);
    }

    @Override
    public void tick() {
        if (this.isThrown()) {
            super.tick();
            this.tickJavelin();
            return;
        }
        this.baseTick();
        int age = this.getAge();
        if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
            if (age == 0) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.CROSS_SIGIL,
                        this.position(), this.position(), 3.6F, DELAY_TICKS + 4, 0xCC74E4FF);
                this.playSound(SoundEvents.TRIDENT_THUNDER.value(), 0.75F, 1.55F);
            }
            if (age == DELAY_TICKS) {
                // Impact!
                this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2F, 1.45F);
                ModNetworking.broadcastCameraShake(sl, this.position(), 0.55F, 8);
                // Vertical spear beam flash
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LASER_BEAM,
                        this.position().add(0, 14, 0), this.position(), 0.35F, 8, 0xEEB8F4FF);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.0, this.getZ(), 28, 1.6, 0.8, 1.6, 0.25);

                AABB box = new AABB(this.getX() - 3.6, this.getY() - 0.5, this.getZ() - 3.6,
                        this.getX() + 3.6, this.getY() + 4.0, this.getZ() + 3.6);
                var owner = this.getOwner() instanceof LivingEntity living ? living : null;
                for (LivingEntity p : sl.getEntitiesOfClass(LivingEntity.class, box, victim -> BossTargets.canHit(owner, victim))) {
                    double dx = Math.abs(p.getX() - this.getX());
                    double dz = Math.abs(p.getZ() - this.getZ());
                    boolean inCross = (dx <= 1.2 && dz <= 3.6) || (dz <= 1.2 && dx <= 3.6);
                    if (inCross) {
                        p.hurt(owner != null ? this.damageSources().mobAttack(owner) : this.damageSources().lightningBolt(), this.damage);
                    }
                }
            }
            if (age >= DELAY_TICKS + 8) {
                this.discard();
                return;
            }
            this.entityData.set(DATA_AGE, age + 1);
        }
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        this.setDeltaMovement(packet.getXa(), packet.getYa(), packet.getZa());
    }

    private void tickJavelin() {
        Vec3 velocity = this.getDeltaMovement();
        if (this.level() instanceof ServerLevel level) {
            if (this.getAge() >= 20 || !(this.getOwner() instanceof ValkyrieGuardEntity guard)
                    || !guard.hasLiveCombatProjectiles(level)) {
                this.discard();
                return;
            }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, guard::canHitWithProjectile);
            if (hit.getType() != HitResult.Type.MISS) {
                if (hit instanceof EntityHitResult entityHit) {
                    entityHit.getEntity().hurt(this.damageSources().mobProjectile(this, guard), this.damage);
                }
                Vec3 at = hit.getLocation();
                ValkyrieGuardEntity.GuardEffect.WHITE_BITS.send(level, at, Vec3.ZERO, .67F, 7);
                this.playSound(SoundEvents.TRIDENT_HIT, 0.9F, 1.45F);
                this.discard();
                return;
            }
            this.entityData.set(DATA_AGE, this.getAge() + 1);
        }
        this.setPos(this.position().add(velocity));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.entityData.set(DATA_AGE, tag.getInt("Age"));
        this.entityData.set(DATA_THROWN, tag.getBoolean("Thrown"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Age", this.getAge());
        tag.putBoolean("Thrown", this.isThrown());
    }
}
