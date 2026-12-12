package net.xuwu.aetherreforged.entity.sunspirit;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;

import java.util.List;

/**
 * Interactive Frost Sundial Crystal mounted atop the 4 pillars of the Solar Citadel.
 * Recharges periodically; striking it when charged releases a frost wave straight into the Sun Spirit
 * to actively break Solar Aegis without waiting solely on projectile RNG!
 */
public class FrostSundialCrystalEntity extends Entity {
    private static final EntityDataAccessor<Boolean> DATA_CHARGED =
            SynchedEntityData.defineId(FrostSundialCrystalEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int RECHARGE_TICKS = 220;

    private int cooldownTicks = 0;

    public FrostSundialCrystalEntity(EntityType<? extends FrostSundialCrystalEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CHARGED, true);
    }

    public boolean isCharged() {
        return this.entityData.get(DATA_CHARGED);
    }

    public void accelerateRecharge(int bonusTicks) {
        if (!this.isCharged()) {
            this.cooldownTicks = Math.max(0, this.cooldownTicks - bonusTicks);
            if (this.cooldownTicks == 0) {
                this.entityData.set(DATA_CHARGED, true);
            }
        }
    }

    @Override
    public boolean isPickable() {
        return this.isCharged();
    }

    @Override
    public float getPickRadius() {
        return 0.6F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!AetherReforgedConfig.SUN_SPIRIT_ACTIVE_FROST_PILLARS.get() || !this.isCharged() || this.level().isClientSide()) {
            return false;
        }
        if (source.getEntity() instanceof Player && this.level() instanceof ServerLevel sl) {
            List<RemasteredSunSpiritEntity> spirits = sl.getEntitiesOfClass(
                    RemasteredSunSpiritEntity.class, new AABB(this.position(), this.position()).inflate(32.0),
                    s -> s.isAlive() && s.isBossFight());
            if (spirits.isEmpty()) {
                return false;
            }
            this.entityData.set(DATA_CHARGED, false);
            this.cooldownTicks = RECHARGE_TICKS;
            this.playSound(SoundEvents.GLASS_BREAK, 1.5F, 1.35F);
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 1.15F);

            RemasteredSunSpiritEntity spirit = spirits.get(0);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LASER_BEAM,
                    this.position().add(0, 0.8, 0), spirit.getBoundingBox().getCenter(), 0.35F, 12, 0xEE7CE8FF);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.8, this.getZ(), 30, 0.6, 0.6, 0.6, 0.18);
            spirit.onFrostPillarSurge();
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            if (!this.isCharged()) {
                this.cooldownTicks--;
                if (this.cooldownTicks <= 0) {
                    this.entityData.set(DATA_CHARGED, true);
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.5F);
                }
            } else if (this.tickCount % 6 == 0 && this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.9, this.getZ(), 2, 0.35, 0.4, 0.35, 0.02);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_CHARGED, tag.getBoolean("Charged"));
        this.cooldownTicks = tag.getInt("Cooldown");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Charged", this.isCharged());
        tag.putInt("Cooldown", this.cooldownTicks);
    }
}
