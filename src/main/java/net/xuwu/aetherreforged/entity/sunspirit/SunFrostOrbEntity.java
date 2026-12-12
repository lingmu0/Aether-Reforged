package net.xuwu.aetherreforged.entity.sunspirit;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.minecraft.sounds.SoundEvents;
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

/**
 * Upgraded responsive Frost Core orb hurled by the Remastered Sun Spirit.
 * Features a generous parry hitbox and forgiving auto-aim deflection straight back at the Sun Spirit.
 */
public class SunFrostOrbEntity extends Projectile {
    private static final EntityDataAccessor<Boolean> DATA_DEFLECTED =
            SynchedEntityData.defineId(SunFrostOrbEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_VOLLEY =
            SynchedEntityData.defineId(SunFrostOrbEntity.class, EntityDataSerializers.BOOLEAN);

    private float damage = 7.0F;
    private int lifeTicks = 0;

    public SunFrostOrbEntity(EntityType<? extends SunFrostOrbEntity> type, Level level) {
        super(type, level);
    }

    public SunFrostOrbEntity(Level level, LivingEntity owner, float damage, boolean volleyShot) {
        this(ModRegistries.SUN_FROST_ORB.get(), level);
        this.setOwner(owner);
        this.damage = damage;
        this.entityData.set(DATA_VOLLEY, volleyShot);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DEFLECTED, false);
        builder.define(DATA_VOLLEY, false);
    }

    public boolean isDeflected() {
        return this.entityData.get(DATA_DEFLECTED);
    }

    public boolean isVolleyShot() {
        return this.entityData.get(DATA_VOLLEY);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public float getPickRadius() {
        return 0.85F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide() || this.isDeflected()) {
            return false;
        }
        if (source.getEntity() instanceof Player player) {
            this.entityData.set(DATA_DEFLECTED, true);
            this.lifeTicks = 0;
            Entity owner = this.getOwner();
            Vec3 bossCenter = owner != null
                    ? owner.getBoundingBox().getCenter()
                    : this.position().add(player.getLookAngle().scale(14.0));
            Vec3 deflected = CombatGeometry.computeDeflectionVelocity(
                    this.position(), bossCenter, player.getLookAngle(), 1.35, 0.78);
            this.setDeltaMovement(deflected);
            this.hurtMarked = true;
            this.playSound(SoundEvents.GLASS_BREAK, 1.3F, 1.45F);
            this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5F, 1.25F);
            if (this.level() instanceof ServerLevel sl) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position(), position(), .72F, 10, 0xEE68DEFF);
            }
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.lifeTicks > 140) {
            this.discard();
            return;
        }
        if (!this.level().isClientSide()) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                this.onHit(hit);
            }
        }
        Vec3 vel = this.getDeltaMovement();
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (this.isDeflected()) {
            return entity == this.getOwner() || entity instanceof RemasteredSunSpiritEntity;
        }
        return entity != this.getOwner() && BossTargets.projectileCanHit(getOwner(), entity) && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.level().isClientSide()) {
            return;
        }
        Entity target = result.getEntity();
        if (this.isDeflected() && target instanceof RemasteredSunSpiritEntity spirit) {
            spirit.onFrostCoreHit(this.isVolleyShot());
            shatterDiscard();
            return;
        }
        if (!this.isDeflected() && target != this.getOwner()) {
            LivingEntity attacker = this.getOwner() instanceof LivingEntity le ? le : null;
            target.hurt(this.damageSources().mobProjectile(this, attacker), this.damage);
            target.setTicksFrozen(Math.min(200, target.getTicksFrozen() + 70));
            shatterDiscard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide()) {
            shatterDiscard();
        }
    }

    private void shatterDiscard() {
        this.playSound(SoundEvents.GLASS_BREAK, 1.0F, 1.1F);
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position(), position(), .72F, 10, 0xEE68DEFF);
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putBoolean("Deflected", this.isDeflected());
        tag.putBoolean("Volley", this.isVolleyShot());
        tag.putInt("Life", this.lifeTicks);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.entityData.set(DATA_DEFLECTED, tag.getBoolean("Deflected"));
        this.entityData.set(DATA_VOLLEY, tag.getBoolean("Volley"));
        this.lifeTicks = tag.getInt("Life");
    }
}
