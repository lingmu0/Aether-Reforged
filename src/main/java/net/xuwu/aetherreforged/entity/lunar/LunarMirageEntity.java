package net.xuwu.aetherreforged.entity.lunar;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Translucent shimmering mirage illusion spawned by Astral Lunaris during Phase 2's Lunar Mirage skill.
 * Unlike the true boss (which keeps its glowing star crown & bright cyan eyes), striking a mirage
 * shatters it harmlessly into frost-starlight mist.
 */
public class LunarMirageEntity extends Entity {
    @Nullable
    private UUID ownerUuid;
    private int lifeTicks = 64;

    public LunarMirageEntity(EntityType<? extends LunarMirageEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public void configure(UUID ownerId, float yaw, int durationTicks) {
        this.ownerUuid = ownerId;
        this.lifeTicks = durationTicks;
        this.setYRot(yaw);
        this.yRotO = yaw;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide()) return false;
        level().playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.0F, 1.45F);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.6, getZ(), 24, 0.5, 1.1, 0.5, 0.1);
            // Small frost-star burst punishing hitting the wrong illusion
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(2.4),
                    ent -> ent.isAlive() && !ent.isSpectator() && !(ent instanceof AstralLunarisEntity))) {
                e.hurt(sl.damageSources().magic(), 5.0F);
            }
        }
        discard();
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide()) {
            if (--lifeTicks <= 0) {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.5, getZ(), 10, 0.4, 0.8, 0.4, 0.04);
                }
                discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        lifeTicks = tag.getInt("Life");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        tag.putInt("Life", lifeTicks);
    }
}
