package net.xuwu.aetherreforged.entity.slider;

import net.xuwu.aetherreforged.combat.BossTargets;
import com.aetherteam.aether.block.AetherBlocks;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

public class SliderStonePlateEntity extends Projectile {
    private static final EntityDataAccessor<Boolean> DATA_CRITICAL =
            SynchedEntityData.defineId(SliderStonePlateEntity.class, EntityDataSerializers.BOOLEAN);
    private float damage = 7.0F;
    private int lifeTicks = 0;

    public SliderStonePlateEntity(EntityType<? extends SliderStonePlateEntity> type, Level level) {
        super(type, level);
    }

    public SliderStonePlateEntity(Level level, LivingEntity owner, float damage, boolean critical) {
        this(ModRegistries.SLIDER_STONE_PLATE.get(), level);
        this.setOwner(owner);
        this.damage = damage;
        this.setCritical(critical);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CRITICAL, false);
    }

    public boolean isCritical() {
        return this.entityData.get(DATA_CRITICAL);
    }

    public void setCritical(boolean critical) {
        this.entityData.set(DATA_CRITICAL, critical);
    }

    @Override
    public void tick() {
        super.tick();
        this.lifeTicks++;
        if (this.lifeTicks > 100) {
            this.discard();
            return;
        }
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult.getType() != HitResult.Type.MISS) {
            this.onHit(hitResult);
        }
        Vec3 motion = this.getDeltaMovement();
        this.setPos(this.getX() + motion.x, this.getY() + motion.y, this.getZ() + motion.z);
        this.setYRot(this.getYRot() + 28.0F);
        if (this.level().isClientSide()) {
            this.level().addParticle(
                    this.isCritical() ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK,
                    this.getX(), this.getY() + 0.25, this.getZ(), 0.0, 0.02, 0.0
            );
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return BossTargets.projectileCanHit(getOwner(), target) && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        if (target == owner || target instanceof RemasteredSliderEntity) {
            return;
        }
        if (!this.level().isClientSide()) {
            LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
            target.hurt(this.damageSources().mobProjectile(this, attacker), this.damage);
            shatterEffects();
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!this.level().isClientSide()) {
            shatterEffects();
            this.discard();
        }
    }

    private void shatterEffects() {
        this.playSound(SoundEvents.STONE_BREAK, 1.0F, 0.8F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, AetherBlocks.CARVED_STONE.get().defaultBlockState()),
                    this.getX(), this.getY(), this.getZ(), 12, 0.35, 0.35, 0.35, 0.12);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
        tag.putBoolean("Critical", this.isCritical());
        tag.putInt("Life", this.lifeTicks);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) this.damage = tag.getFloat("Damage");
        this.setCritical(tag.getBoolean("Critical"));
        this.lifeTicks = tag.getInt("Life");
    }
}
