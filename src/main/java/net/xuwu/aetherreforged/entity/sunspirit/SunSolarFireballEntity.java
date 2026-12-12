package net.xuwu.aetherreforged.entity.sunspirit;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;

public class SunSolarFireballEntity extends Projectile {
    private float damage = 8.0F;
    private int lifeTicks = 0;

    public SunSolarFireballEntity(EntityType<? extends SunSolarFireballEntity> type, Level level) {
        super(type, level);
    }

    public SunSolarFireballEntity(Level level, LivingEntity owner, float damage) {
        this(ModRegistries.SUN_SOLAR_FIREBALL.get(), level);
        this.setOwner(owner);
        this.damage = damage;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.lifeTicks > 110) {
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
    protected boolean canHitEntity(Entity target) {
        return BossTargets.projectileCanHit(getOwner(), target) && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        if (target == this.getOwner() || target instanceof RemasteredSunSpiritEntity) {
            return;
        }
        if (!this.level().isClientSide()) {
            LivingEntity attacker = this.getOwner() instanceof LivingEntity le ? le : null;
            target.hurt(this.damageSources().mobProjectile(this, attacker), this.damage);
            target.igniteForSeconds(4);
            explodeDiscard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide()) {
            explodeDiscard();
        }
    }

    private void explodeDiscard() {
        this.playSound(SoundEvents.FIRECHARGE_USE, 1.0F, 0.9F);
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position(), position(), .72F, 10, 0xEEFF8A1C);
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putInt("Life", this.lifeTicks);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.lifeTicks = tag.getInt("Life");
    }
}
