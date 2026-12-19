package net.xuwu.aetherreforged.entity.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.network.ModNetworking;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Interactive floating Astral Prism Pillar (星棱柱) anchored at the 4 corners of the Lunar Expanse arena.
 * Refracts Astral Lunaris's Prismatic Beams and channels Total Eclipse; shattering 2 charging prisms
 * interrupts Total Eclipse and shatters the boss into a long vulnerable stagger!
 */
public class AstralPrismEntity extends Entity {
    private static final EntityDataAccessor<Boolean> DATA_CHARGING =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SHATTERED =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_HP =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_SLOT =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CATALYST =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> DATA_GUARDIAN_RELAY =
            SynchedEntityData.defineId(AstralPrismEntity.class, EntityDataSerializers.BOOLEAN);

    public static final float MAX_PRISM_HP = 24.0F;
    public static final float MAX_CATALYST_HP = 18.0F;

    @Nullable
    private UUID bossUuid;
    private BlockPos anchorPos = BlockPos.ZERO;
    private int respawnTicks = 0;
    private boolean temporary = false;
    private int maxLifetimeTicks = 0;
    private int hurtCooldown = 0;

    public AstralPrismEntity(EntityType<? extends AstralPrismEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public void configure(BlockPos anchor, int slotIndex, UUID bossId) {
        this.anchorPos = anchor.immutable();
        this.bossUuid = bossId;
        this.entityData.set(DATA_OWNER, Optional.ofNullable(bossId));
        this.entityData.set(DATA_SLOT, slotIndex);
        this.entityData.set(DATA_CATALYST, false);
        this.entityData.set(DATA_HP, MAX_PRISM_HP);
        this.entityData.set(DATA_CHARGING, false);
        this.entityData.set(DATA_SHATTERED, false);
    }

    public void setCatalystMode(boolean catalyst) {
        this.entityData.set(DATA_CATALYST, catalyst);
        if (catalyst) {
            this.entityData.set(DATA_HP, MAX_CATALYST_HP);
            this.entityData.set(DATA_CHARGING, true);
        }
    }

    public boolean isCatalyst() {
        return entityData.get(DATA_CATALYST);
    }

    public void setTemporary(boolean temporary, int maxLifetimeTicks) {
        this.temporary = temporary;
        this.maxLifetimeTicks = maxLifetimeTicks;
    }

    void setGuardianRelay(int lifetime) {
        entityData.set(DATA_GUARDIAN_RELAY, true);
        setTemporary(true, lifetime);
        // Catalyst mode already enables charging. Calling setCharging again would give it 24 HP.
        setCatalystMode(true);
    }

    public boolean ownedBy(UUID owner) {
        if (owner == null) return false;
        if (owner.equals(bossUuid)) return true;
        return entityData.get(DATA_OWNER).map(owner::equals).orElse(false);
    }

    public boolean isTemporary() {
        return temporary;
    }

    public boolean isGuardianRelay() {
        return entityData.get(DATA_GUARDIAN_RELAY);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_CHARGING, false);
        this.entityData.define(DATA_SHATTERED, false);
        this.entityData.define(DATA_HP, MAX_PRISM_HP);
        this.entityData.define(DATA_SLOT, 0);
        this.entityData.define(DATA_CATALYST, false);
        this.entityData.define(DATA_OWNER, Optional.empty());
        this.entityData.define(DATA_GUARDIAN_RELAY, false);
    }

    public boolean isCharging() {
        return entityData.get(DATA_CHARGING);
    }

    public void setCharging(boolean charging) {
        entityData.set(DATA_CHARGING, charging);
        if (charging && !isShattered()) {
            entityData.set(DATA_HP, MAX_PRISM_HP);
        }
    }

    public boolean isShattered() {
        return entityData.get(DATA_SHATTERED);
    }

    public float getPrismHealthRatio() {
        float maxHp = isCatalyst() ? MAX_CATALYST_HP : MAX_PRISM_HP;
        return Math.max(0.0F, Math.min(1.0F, entityData.get(DATA_HP) / maxHp));
    }

    public int getSlotIndex() {
        return entityData.get(DATA_SLOT);
    }

    public void restoreIntact() {
        entityData.set(DATA_SHATTERED, false);
        entityData.set(DATA_CHARGING, false);
        entityData.set(DATA_HP, MAX_PRISM_HP);
        respawnTicks = 0;
    }

    @Override
    public boolean isPickable() {
        return !isShattered();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || isShattered() || hurtCooldown > 0) {
            return false;
        }
        // Ignore self/boss AoEs so Astral Lunaris never shatters her own mirrors or catalysts!
        Entity attacker = source.getEntity();
        if (attacker instanceof AstralLunarisEntity
                || attacker instanceof StarGuardian
                || (bossUuid != null && attacker != null && bossUuid.equals(attacker.getUUID()))) {
            return false;
        }
        if (!isCharging()) {
            // Deflect casual hits cleanly when dormant with a crystalline chime
            level().playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.9F, 1.5F);
            return false;
        }
        hurtCooldown = 4;
        float nextHp = entityData.get(DATA_HP) - Math.max(4.0F, amount);
        level().playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.1F, 1.25F);
        if (level() instanceof ServerLevel sl) {
            if (isGuardianRelay()) {
                Vec3 at = position().add(0, 1.8, 0);
                if (nextHp > 0) ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.GUARD_SHARDS,
                        at, at, 1.6F, 8, 0xFFFFD878);
            } else {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.8, getZ(), 10, 0.4, 0.7, 0.4, 0.06);
            }
        }
        if (nextHp <= 0.0F) {
            shatterNow();
        } else {
            entityData.set(DATA_HP, nextHp);
        }
        return true;
    }

    public void shatterNow() {
        if (isShattered()) return;
        entityData.set(DATA_HP, 0.0F);
        entityData.set(DATA_CHARGING, false);
        entityData.set(DATA_SHATTERED, true);
        respawnTicks = 240; // Reforms cleanly after 12s
        level().playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.4F, 0.85F);
        level().playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.4F, 1.15F);
        if (level() instanceof ServerLevel sl) {
            if (!isGuardianRelay()) {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.6, getZ(), 32, 0.6, 1.2, 0.6, 0.14);
                sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1.4, getZ(), 2, 0.2, 0.3, 0.2, 0.0);
            }
            ModNetworking.broadcastTelegraph(sl, isGuardianRelay() ? ModNetworking.TelegraphKind.GUARD_SHARDS
                            : ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 1.5, 0), position().add(0, 1.5, 0), 2.8F, 16, 0xFFC29EFF);
            if (bossUuid != null && sl.getEntity(bossUuid) instanceof AstralLunarisEntity boss && boss.isAlive()) {
                if (isCatalyst()) {
                    boss.onCatalystShattered(this);
                } else {
                    boss.onPrismShattered(this);
                }
            }
        }
        if (temporary) {
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide()) {
            if (hurtCooldown > 0) {
                hurtCooldown--;
            }
            if (temporary && maxLifetimeTicks > 0 && tickCount >= maxLifetimeTicks) {
                if (!isGuardianRelay() && level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.8, getZ(), 14, 0.4, 0.8, 0.4, 0.06);
                }
                discard();
                return;
            }
            if (!anchorPos.equals(BlockPos.ZERO)) {
                // Anchor entity cleanly on the Mirror Sea floor so ground rings never float & melee hitboxes stay accurate
                setPos(anchorPos.getX() + 0.5, anchorPos.getY(), anchorPos.getZ() + 0.5);
            }
            if (isShattered()) {
                if (temporary) {
                    discard();
                } else if (respawnTicks > 0 && --respawnTicks == 0) {
                    restoreIntact();
                }
            } else if (!isGuardianRelay() && isCharging() && level() instanceof ServerLevel sl && tickCount % 4 == 0) {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.5, getZ(), 2, 0.45, 0.8, 0.45, 0.03);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Boss")) {
            bossUuid = tag.getUUID("Boss");
            entityData.set(DATA_OWNER, Optional.of(bossUuid));
        }
        anchorPos = BlockPos.of(tag.getLong("Anchor"));
        entityData.set(DATA_SLOT, tag.getInt("Slot"));
        entityData.set(DATA_CATALYST, tag.getBoolean("Catalyst"));
        entityData.set(DATA_CHARGING, tag.getBoolean("Charging"));
        entityData.set(DATA_SHATTERED, tag.getBoolean("Shattered"));
        entityData.set(DATA_HP, tag.contains("HP") ? tag.getFloat("HP") : MAX_PRISM_HP);
        respawnTicks = tag.getInt("Respawn");
        temporary = tag.getBoolean("Temporary");
        entityData.set(DATA_GUARDIAN_RELAY, tag.getBoolean("GuardianRelay"));
        maxLifetimeTicks = tag.getInt("MaxLife");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (bossUuid != null) tag.putUUID("Boss", bossUuid);
        tag.putLong("Anchor", anchorPos.asLong());
        tag.putInt("Slot", getSlotIndex());
        tag.putBoolean("Catalyst", isCatalyst());
        tag.putBoolean("Charging", isCharging());
        tag.putBoolean("Shattered", isShattered());
        tag.putFloat("HP", entityData.get(DATA_HP));
        tag.putInt("Respawn", respawnTicks);
        tag.putBoolean("Temporary", temporary);
        if (isGuardianRelay()) tag.putBoolean("GuardianRelay", true);
        tag.putInt("MaxLife", isGuardianRelay() ? Math.max(1, maxLifetimeTicks - tickCount) : maxLifetimeTicks);
    }
}
