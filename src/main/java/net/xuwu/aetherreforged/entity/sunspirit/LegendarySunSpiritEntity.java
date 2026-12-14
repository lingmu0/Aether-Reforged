package net.xuwu.aetherreforged.entity.sunspirit;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.world.entity.LivingEntity;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.item.AetherItems;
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
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animation.AnimatableManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarFreeze;

/**
 * Pure native Java port of BossRush Boss 2 — Legendary Sun Spirit (传奇烈阳巨灵).
 * Houses inside the dedicated aether_reforged:solar_sanctum volcanic caldera dimension:
 * - Phase 1 (传奇烈阳侍卫): 9-card non-repeating ability deck (Abilities 14..19) + Blue Solar Shield (3000)
 * - Dramatic skippable Phase 1 -> Phase 2 cutscene with smooth music silence transition
 * - Phase 2 (传奇烈阳巨灵): 13-card ability deck (Abilities 14..28) + Ultimate Ability 29 (rising lava,
 *   temporary Solar Updraft Flight, orbiting molten beams, stonewall barrages, and vertical fire pillars!)
 */
public class LegendarySunSpiritEntity extends RemasteredBossEntity<LegendarySunSpiritEntity> {
    public static final int MUSIC_SILENT = 0;
    public static final int MUSIC_PHASE1 = 1;
    public static final int MUSIC_PHASE2 = 2;
    public static final String TAG_UPDRAFT_FLIGHT = "aether_reforged_updraft_flight";
    public static final String TAG_PREV_MAYFLY = "aether_reforged_prev_mayfly";

    private static final float SHIELD_MAX = 3000.0F;
    public static final float APERTURE_Y = 1.8F;
    private static final double HOVER_Y = 72.0;
    private static final double FLOOR_Y = 57.0;
    // The sanctum template uses fixed Y coordinates. A summoned spirit fights on its local floor.
    private int arenaYOffset;

    double arenaY(double templateY) { return templateY + arenaYOffset; }


    private final SolarParticleBudget particleBudget = new SolarParticleBudget();

    void sendFx(ServerLevel level, ParticleOptions particle, double x, double y, double z,
                int count, double dx, double dy, double dz, double speed) {
        int allowed = particleBudget.claim(level.getGameTime(), count);
        if (allowed > 0) level.sendParticles(particle, x, y, z, allowed, dx, dy, dz, speed);
    }

    private static final DustParticleOptions DUST_ORANGE = new DustParticleOptions(new Vector3f(0.90F, 0.48F, 0.18F), 3.0F);
    private static final DustParticleOptions DUST_YELLOW = new DustParticleOptions(new Vector3f(1.0F, 0.95F, 0.15F), 2.5F);

    public static final int FREEZE_TICK = 10;
    public static final int EYE_TICK = 50;
    public static final int ICE_COVER_TICK = 72;
    public static final int FRACTURE_TICK = 80;
    public static final int FADE_TICK = 120;
    private static final EntityDataAccessor<Long> DATA_FINALE_START =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> DATA_FROZEN =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_HIDDEN =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_VISUAL_YAW =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_VISUAL_PITCH =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_MUSIC_STATE =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<BlockPos>> DATA_ARENA_ORIGIN =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Boolean> DATA_AWAKENED =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_LASER_ACTIVE =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.BOOLEAN);

    private enum Lifecycle {
        DORMANT, AWAKEN_INTRO, ACTIVE_PHASE1, PHASE_TRANSITION, ACTIVE_PHASE2, DEFEATED
    }


    private Lifecycle lifecycle = Lifecycle.DORMANT;
    private int arenaOriginX;
    private int arenaOriginZ;
    private boolean hasArenaOrigin;

    private float solarShield = SHIELD_MAX;
    private int frozenTimer;
    private int introTick;
    private int transitionTick;
    private boolean rewardsDropped;
    private SolarFreeze freeze;
    private static final EntityDataAccessor<Integer> DATA_FROST_RADIUS =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Long> DATA_FOCUS_RELEASE =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.LONG);

    void focusIn(int ticks) {
        entityData.set(DATA_FOCUS_RELEASE, level().getGameTime() + ticks);
    }

    public float focusAge(float partial) {
        if (isDeadOrDying() || isFrozenVulnerable() || !isBossFight()) return 20;
        return Mth.clamp((level().getGameTime() - entityData.get(DATA_FOCUS_RELEASE)) + 10 + partial, 0, 20);
    }

    public int frostRadius() { return entityData.get(DATA_FROST_RADIUS); }

    private UUID altarRecipient;
    private static final EntityDataAccessor<Long> DATA_FRACTURE_RESUME =
            SynchedEntityData.defineId(LegendarySunSpiritEntity.class, EntityDataSerializers.LONG);

    // Ability deck & active ability timers (14..29)
    private final List<Integer> abilityDeck = new ArrayList<>();
    private boolean pendingUltimate;
    private int cardRestTicks;
    private int currentCard;
    private int cardTick;
    private int cardDuration;

    // Specific active-ability state
    private boolean altarActive;
    private boolean altarBarriersPlaced;
    private boolean pendingClearAltarBarriers;
    private boolean ultimateInvuln;
    private float altarTargetYaw;
    private float tabletOrbitAngle;
    private int tabletCycleTick;
    private float tabletSpinSpeed;
    private boolean tabletFireThisTick;
    private long lastShieldChipTick = Long.MIN_VALUE;
    private double phaseOneMaxHealth = -1.0;
    private final List<Vec3> recentConeSpots = new ArrayList<>();
    private double ab16Yaw;
    private double ab19OriginYaw;
    private Vec3 ab19StartPos = Vec3.ZERO;
    private int ab29OutOfBoundsAccum;
    private final Map<UUID, Boolean> grantedUpdraftFlight = new HashMap<>();

    private int lastRayTick = -2;
    private long cachedVictimsTick = Long.MIN_VALUE;
    private List<LivingEntity> cachedVictims = List.of();

    // Client interpolation
    private final SolarArmillary armillary = new SolarArmillary();
    private boolean clientInit;
    private float oClientYaw, cClientYaw, oClientPitch, cClientPitch;
    private float frozenYaw, frozenPitch;

    public LegendarySunSpiritEntity(EntityType<? extends LegendarySunSpiritEntity> type, Level level) {
        super(type, level, BossEvent.BossBarColor.YELLOW);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setSecondaryMax(SHIELD_MAX);
        this.setSecondaryValue(SHIELD_MAX);
    }

    @Override
    public void applyConfigHealthScaling(int playerCount) {
        super.applyConfigHealthScaling(playerCount);
        AttributeInstance attr = this.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) {
            this.phaseOneMaxHealth = attr.getBaseValue();
            if (this.lifecycle == Lifecycle.ACTIVE_PHASE2) {
                double p2Max = this.phaseOneMaxHealth * 1.25;
                float ratio = this.getMaxHealth() > 0 ? this.getHealth() / this.getMaxHealth() : 1.0F;
                attr.setBaseValue(p2Max);
                this.setHealth((float) Math.max(1.0, p2Max * ratio));
            }
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 800.0)
                .add(Attributes.ATTACK_DAMAGE, 12.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.FOLLOW_RANGE, 80.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_FROZEN, false);
        this.entityData.define(DATA_HIDDEN, false);
        this.entityData.define(DATA_VISUAL_YAW, 0.0F);
        this.entityData.define(DATA_VISUAL_PITCH, 0.0F);
        this.entityData.define(DATA_MUSIC_STATE, MUSIC_SILENT);
        this.entityData.define(DATA_ARENA_ORIGIN, Optional.empty());
        this.entityData.define(DATA_AWAKENED, false);
        this.entityData.define(DATA_FINALE_START, -1L);
        this.entityData.define(DATA_FRACTURE_RESUME, -1L);
        this.entityData.define(DATA_FROST_RADIUS, 0);
        this.entityData.define(DATA_FOCUS_RELEASE, -20L);
        this.entityData.define(DATA_LASER_ACTIVE, false);
    }

    public boolean isFrozenVulnerable() { return this.entityData.get(DATA_FROZEN); }
    public void setFrozenVulnerable(boolean f) { this.entityData.set(DATA_FROZEN, f); }
    public boolean isHiddenVisual() { return this.entityData.get(DATA_HIDDEN); }
    public void setHiddenVisual(boolean h) { this.entityData.set(DATA_HIDDEN, h); }
    public float getVisualYaw() { return this.entityData.get(DATA_VISUAL_YAW); }
    public void setVisualYaw(float y) { this.entityData.set(DATA_VISUAL_YAW, y); }
    public float getVisualPitch() { return this.entityData.get(DATA_VISUAL_PITCH); }
    public void setVisualPitch(float p) { this.entityData.set(DATA_VISUAL_PITCH, p); }
    public int getMusicState() { return this.entityData.get(DATA_MUSIC_STATE); }
    public void setMusicState(int m) { this.entityData.set(DATA_MUSIC_STATE, m); }

    public Optional<BlockPos> getVisualArenaOrigin() { return this.entityData.get(DATA_ARENA_ORIGIN); }
    public SolarArmillary armillary() { return armillary; }
    public boolean isAwakened() { return this.entityData.get(DATA_AWAKENED); }
    public boolean isLaserActive() { return this.entityData.get(DATA_LASER_ACTIVE); }

    void markActiveRay() {
        lastRayTick = tickCount;
    }

    float getAltarTargetYaw() { return this.altarTargetYaw; }
    void setAltarTargetYaw(float yaw) { this.altarTargetYaw = yaw; }
    float getTabletOrbitAngle() { return this.tabletOrbitAngle; }
    boolean isTabletFireTick() { return this.tabletFireThisTick; }

    private void syncSolarVisuals() {
        boolean phaseTwo = lifecycle == Lifecycle.ACTIVE_PHASE2;
        boolean combat = phaseTwo || lifecycle == Lifecycle.ACTIVE_PHASE1;
        this.entityData.set(DATA_AWAKENED, phaseTwo || lifecycle == Lifecycle.PHASE_TRANSITION && transitionTick >= 90);
        // Also cover delayed constructs that outlive a card, regardless of entity tick order.
        this.entityData.set(DATA_LASER_ACTIVE, combat && !isFrozenVulnerable()
                && (SolarArmillary.isRayCard(currentCard, phaseTwo) || tickCount - lastRayTick <= 1));
    }

    public float getLerpedVisualYaw(float pt) {
        return clientInit ? Mth.rotLerp(pt, oClientYaw, cClientYaw) : getVisualYaw();
    }

    public float getLerpedVisualPitch(float pt) {
        return clientInit ? Mth.lerp(pt, oClientPitch, cClientPitch) : getVisualPitch();
    }

    // The stunned core continues to roll. Hold the rings in world space until they thaw.
    public float ringYaw(float pt) {
        return Mth.rotLerp(armillary.frost(pt), getLerpedVisualYaw(pt), frozenYaw);
    }

    public float ringPitch(float pt) {
        return Mth.lerp(armillary.frost(pt), getLerpedVisualPitch(pt), frozenPitch);
    }

    public void setArenaOrigin(int x, int z) {
        this.arenaOriginX = x;
        this.arenaOriginZ = z;
        this.hasArenaOrigin = true;
        this.entityData.set(DATA_ARENA_ORIGIN, Optional.of(new BlockPos(x, 0, z)));
    }

    public int getArenaOriginX() {
        ensureOrigin();
        return arenaOriginX;
    }

    public int getArenaOriginZ() {
        ensureOrigin();
        return arenaOriginZ;
    }

    private void ensureOrigin() {
        if (!hasArenaOrigin) {
            if (!SolarSanctumManager.isInSolarSanctum(level())) {
                arenaYOffset = Mth.floor(getY()) - (int) FLOOR_Y;
            }
            setArenaOrigin(Mth.floor(this.getX()), Mth.floor(this.getZ()));
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (this.tickCount <= 1 || this.distanceToSqr(x, y, z) > 100.0) {
            super.lerpTo(x, y, z, yRot, xRot, 1, teleport);
        } else {
            super.lerpTo(x, y, z, yRot, xRot, 2, teleport);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (!clientInit || armillary.frost(1) == 0) {
                frozenYaw = getVisualYaw();
                frozenPitch = getVisualPitch();
            }
            armillary.tick(isAwakened(), isLaserActive(), isFrozenVulnerable());
            if (!clientInit) {
                clientInit = true;
                oClientYaw = cClientYaw = getVisualYaw();
                oClientPitch = cClientPitch = getVisualPitch();
            } else {
                oClientYaw = cClientYaw; cClientYaw = getVisualYaw();
                oClientPitch = cClientPitch; cClientPitch = getVisualPitch();
            }
        }
    }

    @Override
    protected void registerCombatActions() {}

    @Override
    public ModNetworking.BossTheme getBossTheme() { return ModNetworking.BossTheme.GOLD; }

    @Override
    public String getSecondaryBarLabelKey() {
        return ultimateInvuln ? "hud.aether_reforged.solar_shield_invuln" : "hud.aether_reforged.solar_shield";
    }

    @Override
    public float getBaseSecondaryBarMax() { return SHIELD_MAX; }

    @Override
    public float getPhaseTwoThreshold() { return 0.0F; } // Phase 2 triggers upon depleting Phase 1 HP!

    @Override
    protected Component generateDefaultBossName() {
        return Component.translatable("entity.aether_reforged.legendary_sun_spirit.phase1");
    }

    @Override
    protected void onEnterPhaseTwo() {}

    @Override
    protected void onSecondaryBarDepleted() {}

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.lifecycle == Lifecycle.DORMANT) {
            if (!this.level().isClientSide()) {
                awakenBoss(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    private void awakenBoss(@javax.annotation.Nullable Player trigger) {
        ensureOrigin();
        this.lifecycle = Lifecycle.AWAKEN_INTRO;
        this.introTick = 0;
        this.setPhase(1);
        this.setBossName(Component.translatable("entity.aether_reforged.legendary_sun_spirit.phase1"));
        this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
        this.solarShield = SHIELD_MAX;
        this.setSecondaryMax(SHIELD_MAX);
        this.setSecondaryValue(SHIELD_MAX);
        this.setFrozenVulnerable(false);
        this.startBossEncounter(trigger);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.0F, 0.9F);
            sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 60, 1.5, 1.5, 1.5, 0.15);
            for (ServerPlayer p : getNearbyArenaPlayers(sl)) {
                p.sendSystemMessage(Component.translatable("message.aether_reforged.legendary_sun_awaken"));
            }
        }
    }

    /**
     * Called when a player deflects an Iceball (1000 shield, 70 dmg) or triggers an Ice Spear (1500 shield, 100 dmg)!
     */
    public void onDeflectedIceHit(float shieldDamage, float hpDamage) {
        if (this.lifecycle != Lifecycle.ACTIVE_PHASE1 && this.lifecycle != Lifecycle.ACTIVE_PHASE2) {
            return;
        }
        if (this.ultimateInvuln) {
            return;
        }
        if (this.solarShield > 0.0F) {
            this.solarShield = Math.max(0.0F, this.solarShield - shieldDamage);
            this.setSecondaryValue(this.solarShield);
            if (this.solarShield <= 0.0F) {
                triggerShieldShatter();
            }
        }
        if (this.isFrozenVulnerable() || this.solarShield <= 0.0F) {
            applyBossDamage(this.damageSources().freeze(), hpDamage);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (this.lifecycle == Lifecycle.DORMANT) {
            if (source.getEntity() instanceof Player p && !this.level().isClientSide()) {
                awakenBoss(p);
            }
            return false;
        }
        if (this.lifecycle == Lifecycle.AWAKEN_INTRO || this.lifecycle == Lifecycle.PHASE_TRANSITION
                || this.lifecycle == Lifecycle.DEFEATED) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return false;
        }
        if (this.ultimateInvuln) {
            if (source.getEntity() instanceof Player p) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_shield_invuln"), true);
            }
            return false;
        }

        amount = protectedDamage(source, amount, net.xuwu.aetherreforged.core.AetherReforgedConfig.SUN);
        if (amount <= 0 && !(source.getDirectEntity() instanceof Snowball)) return false;
        // While Blue Solar Shield is up: attacks chip the Solar Shield (cold/snowballs deal 3x shield damage!)
        if (this.solarShield > 0.0F && !this.isFrozenVulnerable()) {
            boolean isFrost = source.is(DamageTypeTags.IS_FREEZING)
                    || source.getDirectEntity() instanceof Snowball;
            long now = this.level().getGameTime();
            int shieldCooldown = isFrost ? 5 : 10;
            if (now - this.lastShieldChipTick < shieldCooldown) {
                return false;
            }
            this.lastShieldChipTick = now;
            float shieldDmg = isFrost
                    ? Math.max(180.0F, Math.min(400.0F, amount * 24.0F))
                    : Math.max(25.0F, Math.min(130.0F, amount * 9.0F));
            this.solarShield = Math.max(0.0F, this.solarShield - shieldDmg);
            this.setSecondaryValue(this.solarShield);
            this.playSound(SoundEvents.GLASS_HIT, 1.0F, isFrost ? 1.5F : 0.9F);
            if (this.level() instanceof ServerLevel sl) {
                sendFx(sl, isFrost ? ParticleTypes.SNOWFLAKE : ParticleTypes.CRIT,
                        getX(), getY() + 1.8, getZ(), 10, 1.0, 1.0, 1.0, 0.08);
            }
            if (this.solarShield <= 0.0F) {
                triggerShieldShatter();
            }
            return false;
        }

        // Frozen & Vulnerable -> takes full damage!
        return applyBossDamage(source, amount);
    }

    private boolean applyBossDamage(DamageSource source, float amount) {
        // Intercept Phase 1 lethal hit -> enter Phase 2 cutscene!
        if (this.lifecycle == Lifecycle.ACTIVE_PHASE1 && this.getHealth() - amount <= 1.0F) {
            this.setHealth(1.0F);
            beginPhaseTwoCutscene();
            return true;
        }
        return super.hurt(source, amount);
    }

    private void triggerShieldShatter() {
        if (this.isFrozenVulnerable()) return;
        this.setFrozenVulnerable(true);
        this.frozenTimer = 1;
        this.currentCard = 0;
        this.cardTick = 0;
        this.cardDuration = 0;
        this.setHiddenVisual(false);
        resetActiveConstructs();
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.2F, 0.8F);
            sendFx(sl, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                    getX(), getY() + 1.5, getZ(), 50, 1.4, 1.4, 1.4, 0.18);
            for (ServerPlayer p : getNearbyArenaPlayers(sl)) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_shield_shattered"), true);
            }
        }
    }

    private void beginPhaseTwoCutscene() {
        this.lifecycle = Lifecycle.PHASE_TRANSITION;
        this.transitionTick = 0;
        this.setFrozenVulnerable(false);
        this.setHiddenVisual(false);
        this.frozenTimer = 0;
        this.currentCard = 0;
        this.cardTick = 0;
        this.solarShield = 0.0F;
        this.setMusicState(MUSIC_SILENT); // Smoothly stop Phase 1 music during cutscene!
        resetActiveConstructs();
        syncSolarVisuals();
    }

    // =========================================================================
    // Main Server Boss Tick
    // =========================================================================

    @Override
    protected boolean usesCustomBossHud() { return true; }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide() && this.lifecycle == Lifecycle.DORMANT && this.isAlive()) {
            return;
        }
        super.aiStep();
    }

    @Override
    protected void serverBossTick() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        ensureOrigin();
        if (this.pendingClearAltarBarriers) {
            this.pendingClearAltarBarriers = false;
            this.altarBarriersPlaced = true;
            clearAltarBarriers();
        }
        if (this.getSecondaryMax() < SHIELD_MAX) {
            this.setSecondaryMax(SHIELD_MAX);
            this.setSecondaryValue(this.solarShield);
        }
        if (this.phaseOneMaxHealth <= 0.0) {
            double base = this.getAttributeBaseValue(Attributes.MAX_HEALTH);
            this.phaseOneMaxHealth = (this.lifecycle == Lifecycle.ACTIVE_PHASE2) ? base / 1.25 : base;
        }

        switch (this.lifecycle) {
            case DORMANT -> tickDormant(sl);
            case AWAKEN_INTRO -> tickAwakenIntro(sl);
            case ACTIVE_PHASE1, ACTIVE_PHASE2 -> tickActiveCombat(sl);
            case PHASE_TRANSITION -> tickPhaseTransition(sl);
            case DEFEATED -> {}
        }

        updateBossBars();
        syncActionStateToClients();
        syncSolarVisuals();
    }

    private void updateBossBars() {
        boolean fightVisible = (lifecycle == Lifecycle.AWAKEN_INTRO || lifecycle == Lifecycle.ACTIVE_PHASE1
                || lifecycle == Lifecycle.PHASE_TRANSITION || lifecycle == Lifecycle.ACTIVE_PHASE2);
        this.bossEvent.setVisible(fightVisible);
        if (fightVisible) {
            this.bossEvent.setProgress(Mth.clamp(this.getHealth() / Math.max(1.0F, this.getMaxHealth()), 0.0F, 1.0F));
            this.bossEvent.setName(this.getBossName());
        }

        if (fightVisible) {
            setSecondaryValue(isFrozenVulnerable() ? 0 : solarShield);
            syncBossHud();
        }
    }

    private void tickDormant(ServerLevel sl) {
        double homeX = arenaOriginX + 0.5;
        double homeY = arenaY(58.0);
        double homeZ = arenaOriginZ + 0.5;
        if (this.position().distanceToSqr(homeX, homeY, homeZ) > 1.0E-4) {
            this.setPos(homeX, homeY, homeZ);
        }
        if (this.getDeltaMovement().lengthSqr() > 0.0) {
            this.setDeltaMovement(Vec3.ZERO);
        }
        this.setMusicState(MUSIC_SILENT);
        if (hasAssignedOpponent() && combatBounds().intersects(getTarget().getBoundingBox())) {
            awakenBoss(null);
            return;
        }
        if (this.tickCount % 5 == 0) {
            Player near = sl.getNearestPlayer(homeX, homeY, homeZ, 6.5,
                    e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator());
            if (near != null) {
                awakenBoss(near);
            }
        }
    }

    private void tickAwakenIntro(ServerLevel sl) {
        this.introTick++;
        double targetY = Mth.lerp(Math.min(1.0, introTick / 40.0), arenaY(58.0), arenaY(HOVER_Y));
        this.setPos(arenaOriginX + 0.5, targetY, arenaOriginZ + 0.5);
        this.setVisualYaw(getVisualYaw() + 9.0F);
        this.setVisualPitch(0.0F);
        if (introTick % 3 == 0) {
            sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 10, 1.0, 1.0, 1.0, 0.08);
        }
        if (introTick >= 40) {
            this.lifecycle = Lifecycle.ACTIVE_PHASE1;
            this.setMusicState(MUSIC_PHASE1);
            refillDeck(1);
            this.cardRestTicks = 25;
        }
    }

    private void tickPhaseTransition(ServerLevel sl) {
        List<ServerPlayer> players = getNearbyArenaPlayers(sl);
        if (players.isEmpty() && BossTargets.acquire(this, combatBounds()) == null) {
            resetEncounterToDormant();
            return;
        }
        this.transitionTick++;

        // Smooth glide to center sky (originX, 74, originZ) during ticks 1..85
        if (transitionTick <= 85) {
            Vec3 dest = new Vec3(arenaOriginX + 0.5, arenaY(74.0), arenaOriginZ + 0.5);
            Vec3 next = this.position().lerp(dest, 0.12);
            this.setPos(next.x, next.y, next.z);
            this.setVisualYaw(getVisualYaw() + 14.0F);
            this.setVisualPitch(0.0F);
            if (transitionTick % 2 == 0) {
                sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 16, 1.4, 1.4, 1.4, 0.12);
            }
        } else {
            this.setVisualYaw(getVisualYaw() + 4.0F);
            if (transitionTick % 5 == 0) {
                sendFx(sl, DUST_ORANGE, getX(), getY() + 1.5, getZ(), 12, 1.8, 1.8, 1.8, 0.0);
            }
        }

        if (transitionTick == 90) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
            if (bolt != null) {
                bolt.moveTo(getX(), getY(), getZ());
                bolt.setVisualOnly(true);
                sl.addFreshEntity(bolt);
            }
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.5F, 0.85F);
        }

        if (transitionTick >= 100 && transitionTick < 370) {
            boolean anySneaking = false;
            for (ServerPlayer p : players) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_skip_cutscene"), true);
                if (p.isShiftKeyDown()) anySneaking = true;
            }
            if (anySneaking) {
                this.transitionTick = 370;
            }
        }

        if (transitionTick == 110) broadcastDialogue(players, "message.aether_reforged.sun_p2_line1");
        if (transitionTick == 165) broadcastDialogue(players, "message.aether_reforged.sun_p2_line2");
        if (transitionTick == 220) broadcastDialogue(players, "message.aether_reforged.sun_p2_line3");
        if (transitionTick == 275) broadcastDialogue(players, "message.aether_reforged.sun_p2_line4");
        if (transitionTick == 330) broadcastDialogue(players, "message.aether_reforged.sun_p2_line5");

        if (transitionTick >= 385) {
            // Enter Phase 2 ("传奇烈阳巨灵") and start Phase 2 music AFTER cutscene ends!
            this.lifecycle = Lifecycle.ACTIVE_PHASE2;
            this.setPhase(2);
            this.setBossName(Component.translatable("entity.aether_reforged.legendary_sun_spirit.phase2"));
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
            AttributeInstance maxHpAttr = this.getAttribute(Attributes.MAX_HEALTH);
            if (maxHpAttr != null) {
                if (this.phaseOneMaxHealth <= 0.0) {
                    this.phaseOneMaxHealth = maxHpAttr.getBaseValue();
                }
                double p2Max = this.phaseOneMaxHealth * 1.25;
                maxHpAttr.setBaseValue(p2Max);
                this.setHealth((float) p2Max);
            } else {
                this.setHealth(this.getMaxHealth());
            }
            this.solarShield = SHIELD_MAX;
            this.setSecondaryMax(SHIELD_MAX);
            this.setSecondaryValue(SHIELD_MAX);
            this.setMusicState(MUSIC_PHASE2);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.9F);
            sendFx(sl, ParticleTypes.EXPLOSION, getX(), getY() + 1.5, getZ(), 2, 1.0, 1.0, 1.0, 0.0);
            refillDeck(2);
            this.cardRestTicks = 30;
        }
    }

    private void broadcastDialogue(List<ServerPlayer> players, String langKey) {
        Component msg = Component.translatable(langKey);
        for (ServerPlayer p : players) {
            p.sendSystemMessage(msg);
        }
    }

    @Override
    public void reset() {
        super.reset();
        resetEncounterToDormant();
    }

    private void resetEncounterToDormant() {
        resetActiveConstructs();
        this.lifecycle = Lifecycle.DORMANT;
        this.setBossFight(false);
        this.setPhase(1);
        this.setBossName(Component.translatable("entity.aether_reforged.legendary_sun_spirit.phase1"));
        this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
        this.setMusicState(MUSIC_SILENT);
        this.setFrozenVulnerable(false);
        this.setHiddenVisual(false);
        this.frozenTimer = 0;
        this.introTick = 0;
        this.transitionTick = 0;
        this.currentCard = 0;
        this.cardTick = 0;
        this.cardDuration = 0;
        this.cardRestTicks = 0;
        this.abilityDeck.clear();
        this.pendingUltimate = false;
        this.recentConeSpots.clear();
        this.tabletOrbitAngle = 0.0F;
        this.tabletCycleTick = 0;
        this.tabletSpinSpeed = 0.0F;
        this.tabletFireThisTick = false;
        this.altarTargetYaw = 0.0F;
        this.ab29OutOfBoundsAccum = 0;
        this.setVisualPitch(0.0F);
        this.solarShield = SHIELD_MAX;
        this.setSecondaryMax(SHIELD_MAX);
        this.setSecondaryValue(SHIELD_MAX);
        if (this.phaseOneMaxHealth > 0.0) {
            AttributeInstance maxHpAttr = this.getAttribute(Attributes.MAX_HEALTH);
            if (maxHpAttr != null) {
                maxHpAttr.setBaseValue(this.phaseOneMaxHealth);
            }
        }
        this.setHealth(this.getMaxHealth());
        this.setTarget(null);
    }

    private void tickActiveCombat(ServerLevel sl) {
        List<ServerPlayer> players = getNearbyArenaPlayers(sl);
        LivingEntity primary = BossTargets.acquire(this, combatBounds());
        if (primary == null) {
            resetEncounterToDormant();
            return;
        }

        // Edge-of-arena lava warning matching BossRush (distance 20..24 from center)
        if (this.tickCount % 20 == 0 && !this.ultimateInvuln) {
            for (ServerPlayer p : players) {
                double dist = Math.hypot(p.getX() - (arenaOriginX + 0.5), p.getZ() - (arenaOriginZ + 0.5));
                if (dist >= 20.5 && dist <= 25.0 && p.getY() < arenaY(64.0)) {
                    p.displayClientMessage(Component.translatable("message.aether_reforged.sun_edge_warning"), true);
                }
            }
        }

        // Frozen / Shield-Shattered Vulnerability Window (220 ticks)
        if (this.isFrozenVulnerable()) {
            this.frozenTimer++;
            double targetY = Math.max(arenaY(58.0), this.getY() - 0.85);
            this.setPos(getX(), targetY, getZ());
            if (frozenTimer <= 10) {
                setVisualPitch(Mth.clamp(getVisualPitch() - 9.0F, -90.0F, 90.0F));
            } else if (frozenTimer <= 210) {
                setVisualYaw(getVisualYaw() + 3.0F);
            } else {
                setVisualPitch(Mth.approach(getVisualPitch(), 0.0F, 9.0F));
            }
            if (frozenTimer >= 220) {
                this.setFrozenVulnerable(false);
                this.frozenTimer = 0;
                this.solarShield = SHIELD_MAX;
                this.setSecondaryValue(SHIELD_MAX);
                this.cardRestTicks = 25;
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.0F, 1.0F);
                sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 50, 1.5, 1.5, 1.5, 0.14);
            }
            return;
        }

        // Normal Combat Deck Orchestration
        if (this.currentCard == 0) {
            // Smooth hover back to standard altitude & track player
            glideTo(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5, 0.08);
            faceTarget(primary);
            if (this.cardRestTicks > 0) {
                this.cardRestTicks--;
                return;
            }
            drawNextCard();
        } else {
            this.cardTick++;
            runActiveCard(sl, primary, players);
            if (this.cardTick >= this.cardDuration) {
                finishCurrentCard();
            }
        }
    }

    private void refillDeck(int phase) {
        this.abilityDeck.clear();
        if (phase == 1) {
            // 9-card Phase 1 deck (BossRush cards 16..24)
            for (int c = 16; c <= 24; c++) abilityDeck.add(c);
        } else {
            // 13-card Phase 2 deck (BossRush cards 16..28), then guaranteed Ultimate 29!
            for (int c = 16; c <= 28; c++) abilityDeck.add(c);
            this.pendingUltimate = true;
        }
        Collections.shuffle(this.abilityDeck, this.combatRandom);
    }

    private void drawNextCard() {
        if (this.abilityDeck.isEmpty()) {
            if (this.lifecycle == Lifecycle.ACTIVE_PHASE2 && this.pendingUltimate) {
                this.pendingUltimate = false;
                startCard(29, 860);
                return;
            }
            refillDeck(this.lifecycle == Lifecycle.ACTIVE_PHASE2 ? 2 : 1);
        }
        int card = this.abilityDeck.remove(0);
        boolean p2 = (lifecycle == Lifecycle.ACTIVE_PHASE2);
        int dur = switch (card) {
            case 16, 17 -> (p2 && card == 17) ? 310 : 190;
            case 18 -> 145;
            case 19 -> p2 ? 580 : 145;
            case 20 -> 335;
            case 21 -> 275;
            case 22 -> p2 ? 380 : 275;
            case 23 -> p2 ? 315 : 240;
            case 24 -> 445;
            case 25 -> 435;
            case 26 -> 480;
            case 27 -> 440;
            case 28 -> SolarAltar.CARD_END;
            default -> 200;
        };
        startCard(card, dur);
    }

    private void startCard(int card, int duration) {
        this.currentCard = card;
        this.cardTick = 0;
        this.cardDuration = duration;
        this.recentConeSpots.clear();
        this.altarTargetYaw = 0.0F;
        this.tabletOrbitAngle = 0.0F;
        this.tabletCycleTick = 0;
        this.tabletSpinSpeed = 0.0F;
        this.tabletFireThisTick = false;
    }

    private void finishCurrentCard() {
        if (this.altarBarriersPlaced) {
            clearAltarBarriers();
        }
        if (this.ultimateInvuln) {
            this.ultimateInvuln = false;
            restoreAllUpdraftFlight(true);
        }
        this.altarActive = false;
        this.setHiddenVisual(false);
        this.currentCard = 0;
        this.cardTick = 0;
        this.cardDuration = 0;
        this.cardRestTicks = (this.lifecycle == Lifecycle.ACTIVE_PHASE2) ? 24 : 34;
    }

    // =========================================================================
    // All 17 BossRush Boss 2 Abilities (Native Java Execution)
    // =========================================================================

    private void runActiveCard(ServerLevel sl, LivingEntity target, List<ServerPlayer> players) {
        boolean p2 = (this.lifecycle == Lifecycle.ACTIVE_PHASE2);
        switch (this.currentCard) {
            case 16 -> runAbility14Fireball(sl, target);
            case 17 -> {
                if (p2) runAbility27SunArrows(sl, target);
                else runAbility14Fireball(sl, target);
            }
            case 18 -> runAbility15CloneFireRay(sl, target);
            case 19 -> {
                if (p2) runAbility28FireGhosts(sl, target);
                else runAbility15CloneFireRay(sl, target);
            }
            case 20 -> runAbility16SpinningTop(sl, target);
            case 21 -> runAbility17MotionRay(sl, target);
            case 22 -> {
                if (p2) runAbility26DiffuseFireballs(sl, target);
                else runAbility17MotionRay(sl, target);
            }
            case 23 -> {
                if (p2) {
                    runAbility25StoneCones(sl);
                    if (cardTick >= 40) {
                        runAbility18PredictiveRay(sl, target, cardTick - 35);
                    }
                } else {
                    runAbility18PredictiveRay(sl, target, cardTick);
                }
            }
            case 24 -> runAbility19ShadowRays(sl, target);
            case 25 -> {
                // Sun Altar + Orbiting Tablets (20) + Altar Cross Yellow Rays (21)
                runAltarLifecycle(sl, 430, false);
                runAbility20Tablets(sl);
                runAbility21AltarRays(sl, 70, 360);
            }
            case 26 -> {
                // Sun Altar + Cross Rays (21) + 4 Rising Stone Pillars & Blue Rays (23)
                runAltarLifecycle(sl, 475, false);
                runAbility21AltarRays(sl, 70, 380);
                runAbility23StonePillars(sl);
            }
            case 27 -> {
                // Sun Altar + Cross Rays (21) + Tablets (20) + Altar Fireball Hazard Circles (22)
                runAltarLifecycle(sl, 435, false);
                runAbility20Tablets(sl);
                runAbility21AltarRays(sl, 70, 360);
                runAbility22AltarFireballs(sl);
            }
            case 28 -> {
                // Sun Altar + Rotating Twin Solar Barrier Wall (24)
                runAltarLifecycle(sl, SolarAltar.CARD_END - SolarAltar.ALTAR_SPAWN, true);
                runAbility24Barrier(sl);
            }
            case 29 -> runAbility29Ultimate(sl, target, players);
            default -> {}
        }
    }

    // --- Ability 14: 8 Orbiting Fireballs + 1 Deflectable Iceball ---
    private void runAbility14Fireball(ServerLevel sl, LivingEntity target) {
        if (cardTick == 1) focusIn(4);
        glideTo(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5, 0.1);
        faceTarget(target);
        if (cardTick == 5) {
            Vec3 fwd = forwardVecFromYawPitch(getVisualYaw(), getVisualPitch());
            Vec3 right = fwd.cross(new Vec3(0, 1, 0)).normalize();
            if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
            Vec3 up = right.cross(fwd).normalize();
            double[][] offsets = {
                    {0, 4}, {0, -4}, {4, 0}, {-4, 0},
                    {2.828, 2.828}, {2.828, -2.828}, {-2.828, -2.828}, {-2.828, 2.828}
            };
            int iceIdx = sl.random.nextInt(8);
            for (int i = 0; i < 8; i++) {
                Vec3 p = this.position().add(0, 1.5, 0)
                        .add(right.scale(offsets[i][0])).add(up.scale(offsets[i][1]));
                SunConstructEntity.Kind kind = (i == iceIdx) ? SunConstructEntity.Kind.ICEBALL : SunConstructEntity.Kind.FIREBALL;
                SunConstructEntity orb = SunConstructEntity.spawn(sl, this, kind, p.x, p.y, p.z,
                        0.0F, 0.0F, 0.0F, getVisualYaw(), getVisualPitch(), 240);
                // Stagger launch times identically to BossRush (+10 ticks per orb)
                orb.withSubMode(0).withAge((7 - i) * 10);
            }
        }
    }

    // --- Ability 15: Teleport Overhead + 4 Orbiting Solar Clones + 5 Spinning Fire Rays ---
    private void runAbility15CloneFireRay(ServerLevel sl, LivingEntity target) {
        if (cardTick == 5) {
            ab19StartPos = new Vec3(target.getX(), arenaY(FLOOR_Y), target.getZ());
            ab19OriginYaw = sl.random.nextInt(90);
            // Flash disappear beam at current boss spot
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY, getX(), arenaY(FLOOR_Y), getZ(),
                    0.0F, 150.0F, 0.0F, 0.0F, 0.0F, 11).withSubMode(0);
        }
        if (cardTick == 10) {
            setHiddenVisual(true);
        }
        if (cardTick == 15) {
            // Reappear beam above target + 4 clone summon beams at radius 6
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY, ab19StartPos.x, arenaY(FLOOR_Y), ab19StartPos.z,
                    0.0F, 150.0F, 0.0F, 0.0F, 0.0F, 11).withSubMode(0);
            for (int i = 0; i < 4; i++) {
                double ang = Math.toRadians(ab19OriginYaw + i * 90.0);
                double cx = ab19StartPos.x + Math.cos(ang) * 6.0;
                double cz = ab19StartPos.z + Math.sin(ang) * 6.0;
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY, cx, arenaY(FLOOR_Y), cz,
                        0.0F, 150.0F, 0.0F, 0.0F, 0.0F, 11).withSubMode(0);
            }
        }
        if (cardTick == 20) {
            setHiddenVisual(false);
            setPos(ab19StartPos.x, arenaY(HOVER_Y), ab19StartPos.z);
            setVisualPitch(90.0F);
            for (int i = 0; i < 4; i++) {
                float deg = (float) (ab19OriginYaw + i * 90.0);
                double ang = Math.toRadians(deg);
                double cx = ab19StartPos.x + Math.cos(ang) * 6.0;
                double cz = ab19StartPos.z + Math.sin(ang) * 6.0;
                SunConstructEntity clone = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.SHADOW_CLONE,
                        cx, arenaY(HOVER_Y), cz, 3.0F, 3.0F, 3.0F, 0.0F, 90.0F, 95);
                clone.withSubMode(0).withAnchor(ab19StartPos.x, arenaY(HOVER_Y), ab19StartPos.z).withOrbit(deg, 6.0F);
            }
        }
        if (cardTick >= 35 && cardTick <= 55 && cardTick % 5 == 0) {
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.3F, 1.1F);
            sendFx(sl, DUST_YELLOW, getX(), getY(), getZ(), 6, 0.4, 0.4, 0.4, 0.0);
        }
        if (cardTick == 55) {
            // Center pillar + 4 orbiting pillars firing down to floor!
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY, ab19StartPos.x, arenaY(FLOOR_Y), ab19StartPos.z,
                    0.0F, 15.0F, 0.0F, 0.0F, 0.0F, 61).withSubMode(1);
            for (int i = 0; i < 4; i++) {
                float deg = (float) (ab19OriginYaw + i * 90.0);
                double ang = Math.toRadians(deg);
                double cx = ab19StartPos.x + Math.cos(ang) * 6.0;
                double cz = ab19StartPos.z + Math.sin(ang) * 6.0;
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY, cx, arenaY(FLOOR_Y), cz,
                        0.0F, 15.0F, 0.0F, 0.0F, 0.0F, 61)
                        .withSubMode(1).withAnchor(ab19StartPos.x, arenaY(FLOOR_Y), ab19StartPos.z).withOrbit(deg, 6.0F);
            }
        }
    }

    // --- Ability 16: Spinning Top Fireball Barrage + Deflectable Iceball ---
    private void runAbility16SpinningTop(ServerLevel sl, LivingEntity target) {
        if (cardTick <= 25) {
            setVisualPitch(Mth.lerp(cardTick / 25.0F, 0.0F, 90.0F));
        } else if (cardTick <= 265) {
            setVisualYaw(getVisualYaw() + 18.0F);
            // Drop smoothly to ground & pursue player slowly!
            double y = Math.max(arenaY(58.0), getY() - 0.65);
            double x = getX(), z = getZ();
            if (cardTick >= 60) {
                Vec3 toP = new Vec3(target.getX() - x, 0, target.getZ() - z);
                if (toP.lengthSqr() > 0.25) {
                    Vec3 step = toP.normalize().scale(0.11);
                    x += step.x;
                    z += step.z;
                }
                double cx = arenaOriginX + 0.5;
                double cz = arenaOriginZ + 0.5;
                double rdx = x - cx;
                double rdz = z - cz;
                double rDist = Math.hypot(rdx, rdz);
                if (rDist > 20.5) {
                    x = cx + (rdx / rDist) * 20.5;
                    z = cz + (rdz / rDist) * 20.5;
                }
                sendFx(sl, ParticleTypes.FLAME, x, y + 1.2, z, 6, 0.35, 0.35, 0.35, 0.16);
                // Rapid radial fireballs!
                if (cardTick >= 65 && sl.random.nextBoolean()) {
                    float yaw = (sl.random.nextInt(15) == 0)
                            ? (float) Math.toDegrees(Math.atan2(-(target.getX() - x), target.getZ() - z))
                            : sl.random.nextFloat() * 360.0F - 180.0F;
                    double rad = Math.toRadians(yaw);
                    SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIREBALL,
                            x - Math.sin(rad) * 3.5, y + 0.5, z + Math.cos(rad) * 3.5,
                            0.0F, 0.0F, 0.0F, yaw, 0.0F, 95).withSubMode(1);
                }
            }
            setPos(x, y, z);
            // Contact knockback/damage
            if (cardTick >= 35 && cardTick % 8 == 0) {
                for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.1),
                        entity -> BossTargets.canHit(this, entity) && distanceToSqr(entity) <= 9.5)) {
                    victim.hurt(sl.damageSources().mobAttack(this), scaledDamage(5.0F));
                }
            }
            // Spawn deflectable Iceball at tick 200!
            if (cardTick == 200) {
                float yaw = (float) Math.toDegrees(Math.atan2(-(target.getX() - x), target.getZ() - z));
                double rad = Math.toRadians(yaw);
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.ICEBALL,
                        x - Math.sin(rad) * 4.0, y + 0.6, z + Math.cos(rad) * 4.0,
                        0.0F, 0.0F, 0.0F, yaw, 0.0F, 70).withSubMode(1);
            }
        } else {
            // Decelerate & rise back up
            setVisualYaw(getVisualYaw() + Math.max(2.0F, (315 - cardTick) * 0.3F));
            setVisualPitch(Mth.approach(getVisualPitch(), 0.0F, 4.5F));
            glideTo(getX(), arenaY(HOVER_Y), getZ(), 0.1);
        }
    }

    // --- Ability 17: 5 Random-Teleport Motion Rays + 18-Way Fire Waves ---
    private void runAbility17MotionRay(ServerLevel sl, LivingEntity target) {
        if (cardTick == 5 || cardTick == 55 || cardTick == 105 || cardTick == 155 || cardTick == 205) {
            double bx = arenaOriginX + (sl.random.nextInt(47) - 23);
            double bz = arenaOriginZ + (sl.random.nextInt(47) - 23);
            double tx = arenaOriginX + (sl.random.nextInt(31) - 15);
            double tz = arenaOriginZ + (sl.random.nextInt(31) - 15);
            setPos(bx, arenaY(HOVER_Y), bz);
            // A teleport can change facing by 180 degrees. Snap both aperture and ray to the same point.
            var aim = CombatGeometry.aimRay(position().add(0, APERTURE_Y, 0), new Vec3(tx, arenaY(FLOOR_Y), tz));
            setVisualYaw(aim.yaw());
            setVisualPitch(aim.pitch());
            setYRot(aim.yaw());
            sl.playSound(null, bx, arenaY(HOVER_Y), bz, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.6F, 1.1F);
            SunConstructEntity ray = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY,
                    bx, arenaY(HOVER_Y) + APERTURE_Y, bz, 0.0F, aim.length(), 0.0F, aim.yaw(), aim.pitch(), 52);
            ray.setForwardRay(true);
            ray.withSubMode(2).withTarget(tx, arenaY(FLOOR_Y), tz);
        }
    }

    // --- Ability 18: 6 Predictive Snipe Fire Rays ---
    private void runAbility18PredictiveRay(ServerLevel sl, LivingEntity target, int rayTick) {
        if (rayTick % 3 == 0) {
            sendFx(sl, DUST_YELLOW, getX(), getY() + 1.0, getZ(), 4, 0.3, 0.3, 0.3, 0.0);
        }
        // Drift erratically while firing exact 6 predictive laser beams (ticks 20, 50, 80, 110, 140, 170)
        if (rayTick >= 20 && rayTick <= 205) {
            if (rayTick <= 170 && (rayTick - 20) % 30 == 0) {
                ab16Yaw = Math.toDegrees(Math.atan2(-(target.getX() - getX()), target.getZ() - getZ()))
                        + (sl.random.nextInt(161) - 80);
                SunConstructEntity ray = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY,
                        getX(), getY() + APERTURE_Y, getZ(), 0.0F, 0.0F, 0.0F, getVisualYaw(), getVisualPitch(), 32);
                ray.setForwardRay(true);
                ray.withSubMode(3).withTarget(target.getX(), arenaY(FLOOR_Y), target.getZ());
            }
            double rad = Math.toRadians(ab16Yaw);
            double nx = Mth.clamp(getX() - Math.sin(rad) * 0.2, arenaOriginX - 24.0, arenaOriginX + 24.0);
            double nz = Mth.clamp(getZ() + Math.cos(rad) * 0.2, arenaOriginZ - 24.0, arenaOriginZ + 24.0);
            setPos(nx, arenaY(HOVER_Y), nz);
            // The live ray owns the aperture during tracking, lock and discharge.
        }
    }

    // --- Ability 19: 4 Shadow Clones Sweeping Rays + Boss Center Sweep & Side Flames ---
    private void runAbility19ShadowRays(ServerLevel sl, LivingEntity target) {
        if (cardTick == 250) focusIn(10);
        if (cardTick == 5) {
            sendFx(sl, DUST_ORANGE, getX(), getY(), getZ(), 40, 2.0, 2.0, 2.0, 0.0);
            float yaw = (float) Math.toDegrees(Math.atan2(-(target.getX() - arenaOriginX), target.getZ() - arenaOriginZ));
            ab19OriginYaw = yaw;
            double rad = Math.toRadians(yaw);
            // Teleport 42 blocks behind center facing across the arena!
            ab19StartPos = new Vec3(arenaOriginX + Math.sin(rad) * 42.0, arenaY(HOVER_Y), arenaOriginZ - Math.cos(rad) * 42.0);
            setPos(ab19StartPos.x, ab19StartPos.y, ab19StartPos.z);
            setVisualYaw(yaw);
            setVisualPitch(30.0F);
            sendFx(sl, DUST_ORANGE, getX(), getY(), getZ(), 40, 2.0, 2.0, 2.0, 0.0);
        }
        if (cardTick == 65) {
            double rad = Math.toRadians(ab19OriginYaw);
            double rx = Math.cos(rad);
            double rz = Math.sin(rad);
            double[] offsets = {6.0, 12.0, -6.0, -12.0};
            for (int i = 0; i < 4; i++) {
                double off = offsets[i];
                SunConstructEntity clone = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.SHADOW_CLONE,
                        ab19StartPos.x + rx * off, arenaY(HOVER_Y), ab19StartPos.z + rz * off,
                        3.0F, 0.0F, 3.0F, (float) ab19OriginYaw, 30.0F, 180);
                clone.withSubMode(1).withVariant(i < 2 ? 1 : 2);
            }
        }
        if (cardTick == 260) {
            SunConstructEntity ray = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIRE_RAY,
                    getX(), getY() + APERTURE_Y, getZ(), 0.0F, 50.0F, 0.0F, (float) ab19OriginYaw, 30.0F, 152);
            ray.setForwardRay(true);
            ray.withSubMode(4).withVariant(3);
        }
        if (cardTick >= 280 && cardTick <= 425) {
            double rad = Math.toRadians(ab19OriginYaw);
            setPos(getX() - Math.sin(rad) * 0.6, arenaY(HOVER_Y), getZ() + Math.cos(rad) * 0.6);
            setVisualYaw((float) ab19OriginYaw);
            setVisualPitch(30.0F);
        }
        if (cardTick == 432) {
            sendFx(sl, DUST_ORANGE, getX(), getY(), getZ(), 35, 2.0, 2.0, 2.0, 0.0);
            setPos(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5);
            sendFx(sl, DUST_ORANGE, getX(), getY(), getZ(), 35, 2.0, 2.0, 2.0, 0.0);
        }
    }

    // --- Shared Sun Altar (20) Lifecycle ---
    private void runAltarLifecycle(ServerLevel sl, int life, boolean spinningBarrier) {
        if (cardTick == SolarAltar.ALTAR_SPAWN) {
            altarActive = true;
            SunConstructEntity altar = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.SUN_ALTAR,
                    arenaOriginX + 0.5, arenaY(50.0), arenaOriginZ + 0.5, 4.0F, 4.0F, 4.0F, 0.0F, 0.0F, life);
            altar.withSubMode(0).withVariant(spinningBarrier ? 1 : 0);
        }
        if (cardTick == SolarAltar.ALTAR_SPAWN + SolarAltar.TRAVEL) {
            placeAltarBarriers(sl);
        }
        int clearTick = spinningBarrier
                ? SolarAltar.RETRACT
                : Math.max(SolarAltar.ALTAR_SPAWN + SolarAltar.TRAVEL + 1, SolarAltar.ALTAR_SPAWN + life - SolarAltar.TRAVEL);
        if (cardTick == clearTick) {
            clearAltarBarriers();
        }
        if (altarBarriersPlaced) {
            evictStuckEntitiesFromAltar(sl);
        }
        if (altarActive) {
            glideTo(arenaOriginX + 0.5, arenaY(68.0), arenaOriginZ + 0.5, 0.12);
            LivingEntity p = getTarget();
            if (p != null) faceTarget(p);
        }
    }

    private void placeAltarBarriers(ServerLevel sl) {
        altarBarriersPlaced = true;
        for (int y = 57; y <= 62; y++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= 3) {
                        BlockPos bp = new BlockPos(arenaOriginX + dx, y + arenaYOffset, arenaOriginZ + dz);
                        if (sl.getBlockState(bp).isAir()) {
                            sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
        evictStuckEntitiesFromAltar(sl);
    }

    private void evictStuckEntitiesFromAltar(ServerLevel sl) {
        AABB barrierZone = new AABB(
                arenaOriginX - 2.5, arenaY(56.5), arenaOriginZ - 2.5,
                arenaOriginX + 3.5, arenaY(63.5), arenaOriginZ + 3.5);
        for (LivingEntity entity : sl.getEntitiesOfClass(LivingEntity.class, barrierZone,
                e -> e != this && e.isAlive() && !e.isSpectator())) {
            BlockPos feet = entity.blockPosition();
            if (sl.getBlockState(feet).is(Blocks.BARRIER) || sl.getBlockState(feet.above()).is(Blocks.BARRIER)) {
                double safeX = arenaOriginX + 0.5;
                double safeY = arenaY(57.05);
                double safeZ = arenaOriginZ + 16.5;
                if (entity instanceof ServerPlayer sp) {
                    sp.teleportTo(sl, safeX, safeY, safeZ, 180.0F, 0.0F);
                } else {
                    entity.teleportTo(safeX, safeY, safeZ);
                }
            }
        }
    }

    private void clearAltarBarriers() {
        if (!altarBarriersPlaced || !(this.level() instanceof ServerLevel sl)) return;
        altarBarriersPlaced = false;
        for (int y = 57; y <= 62; y++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos bp = new BlockPos(arenaOriginX + dx, y + arenaYOffset, arenaOriginZ + dz);
                    if (sl.getBlockState(bp).is(Blocks.BARRIER)) {
                        sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    // --- Ability 20: 4 Orbiting Sun Stone Tablets Firing Energy Balls ---
    private void runAbility20Tablets(ServerLevel sl) {
        this.tabletFireThisTick = false;
        if (cardTick == 10) {
            this.tabletOrbitAngle = 0.0F;
            this.tabletCycleTick = 0;
            this.tabletSpinSpeed = 0.0F;
            for (int i = 0; i < 4; i++) {
                float deg = i * 90.0F;
                double rad = Math.toRadians(deg);
                SunConstructEntity tab = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.SUN_TABLET,
                        arenaOriginX + 0.5 + Math.cos(rad) * 26.0, arenaY(47.0), arenaOriginZ + 0.5 + Math.sin(rad) * 26.0,
                        2.0F, 2.0F, 2.0F, 0.0F, 0.0F, 415);
                tab.withVariant(i).withAnchor(arenaOriginX + 0.5, arenaY(57.0), arenaOriginZ + 0.5).withOrbit(deg, 26.0F);
            }
        } else if (cardTick >= 70 && cardTick < 405) {
            this.tabletCycleTick = (this.tabletCycleTick % 25) + 1;
            if (this.tabletCycleTick == 1) {
                this.tabletSpinSpeed = sl.random.nextInt(15) - 7;
            } else if (this.tabletCycleTick <= 15) {
                this.tabletOrbitAngle += this.tabletSpinSpeed * 0.45F;
            }
            if (cardTick >= 110 && (this.tabletCycleTick == 20 || this.tabletCycleTick == 24)) {
                this.tabletFireThisTick = true;
            }
        }
    }

    // --- Ability 21: Altar Cross Warning Lines -> 4 Yellow Solar Rays ---
    private void runAbility21AltarRays(ServerLevel sl, int startTick, int endTick) {
        if (cardTick >= startTick && cardTick <= endTick && (cardTick - startTick) % 32 == 0) {
            float yaw = sl.random.nextFloat() * 360.0F - 180.0F;
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.WARNING_LINE,
                    arenaOriginX + 0.5, arenaY(FLOOR_Y), arenaOriginZ + 0.5, 1.0F, SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_REACH, yaw, 0.0F, 26).withVariant(1);
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.WARNING_LINE,
                    arenaOriginX + 0.5, arenaY(FLOOR_Y), arenaOriginZ + 0.5, 1.0F, SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_REACH, yaw + 90.0F, 0.0F, 26).withVariant(0);
        }
    }

    // --- Ability 22: 4 Altar Fireballs Spawning Persistent Hazard Circles ---
    private void runAbility22AltarFireballs(ServerLevel sl) {
        if (cardTick == 250) {
            for (int i = 0; i < 4; i++) {
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.ALTAR_FIREBALL,
                        arenaOriginX + 0.5, arenaY(58.7), arenaOriginZ + 0.5,
                        0.7F, 0.7F, 0.7F, 45.0F + i * 90.0F, 0.0F, 102).withSubMode(0);
            }
        }
    }

    // --- Ability 23: 4 Rising Stone Pillars Firing Sweeping Blue Laser Rays ---
    private void runAbility23StonePillars(ServerLevel sl) {
        if (cardTick == 15) {
            List<Vec3> chosen = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                double px = arenaOriginX + 10.0, pz = arenaOriginZ + 10.0;
                for (int tries = 0; tries < 25; tries++) {
                    double cx = arenaOriginX + (sl.random.nextInt(29) - 14);
                    double cz = arenaOriginZ + (sl.random.nextInt(29) - 14);
                    if (Math.hypot(cx - arenaOriginX, cz - arenaOriginZ) < 6.0) continue;
                    boolean tooClose = false;
                    for (Vec3 prev : chosen) {
                        if (Math.hypot(cx - prev.x, cz - prev.z) < 5.0) { tooClose = true; break; }
                    }
                    if (!tooClose) { px = cx; pz = cz; break; }
                }
                chosen.add(new Vec3(px, arenaY(57.0), pz));
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.MAGICAL_CIRCLE_23,
                        px, arenaY(57.05), pz, 2.0F, 2.0F, 2.0F, 0.0F, 0.0F, 102).withSubMode(0);
            }
        }
    }

    // --- Ability 24: one continuous rotating wall anchored at the arena floor ---
    private void runAbility24Barrier(ServerLevel sl) {
        if (cardTick == SolarAltar.WALL_SPAWN) {
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.BARRIER_24,
                    arenaOriginX + 0.5, arenaY(FLOOR_Y), arenaOriginZ + 0.5, 1.0F, 0.0F, SolarAltar.BLUE_REACH,
                    0.0F, 0.0F, SolarAltar.WALL_LIFE);
        }
    }

    // --- Ability 25: Falling Colossal Dripstone Cones ---
    private void runAbility25StoneCones(ServerLevel sl) {
        if (cardTick >= 15 && cardTick <= 260 && (cardTick - 15) % 80 == 0) {
            double cx = arenaOriginX + (sl.random.nextDouble() * 26.0 - 13.0);
            double cz = arenaOriginZ + (sl.random.nextDouble() * 26.0 - 13.0);
            for (int tries = 0; tries < 25; tries++) {
                double candX = arenaOriginX + (sl.random.nextDouble() * 26.0 - 13.0);
                double candZ = arenaOriginZ + (sl.random.nextDouble() * 26.0 - 13.0);
                boolean tooClose = false;
                for (Vec3 prev : recentConeSpots) {
                    if (Math.hypot(candX - prev.x, candZ - prev.z) < 8.0) {
                        tooClose = true;
                        break;
                    }
                }
                if (!tooClose) {
                    cx = candX;
                    cz = candZ;
                    break;
                }
            }
            recentConeSpots.add(new Vec3(cx, arenaY(57.05), cz));
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.MAGICAL_CIRCLE_25,
                    cx, arenaY(57.05), cz, 0.0F, 8.0F, 0.0F, 0.0F, 0.0F, 72);
        }
    }

    // --- Ability 26: Diffuse Fireball Sky Shower + Deflectable Iceball ---
    private void runAbility26DiffuseFireballs(ServerLevel sl, LivingEntity target) {
        if (cardTick == 71 || cardTick == 91 || cardTick == 111) focusIn(10);
        if (cardTick <= 35) {
            glideTo(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5, 0.14);
        } else if (cardTick <= 89) {
            setVisualPitch(Mth.approach(getVisualPitch(), -90.0F, 3.0F));
        } else if (cardTick <= 120) {
            setVisualYaw(getVisualYaw() + 6.0F);
            sendFx(sl, ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 8, 0.2, 0.2, 0.2, 0.25);
            for (int k = 0; k < 2; k++) {
                float yaw = sl.random.nextFloat() * 360.0F - 180.0F;
                boolean steep = sl.random.nextInt(3) == 0;
                float pitch = steep ? -(60.0F + sl.random.nextFloat() * 30.0F) : -(45.0F + sl.random.nextFloat() * 15.0F);
                int var = sl.random.nextInt(5) == 0 ? 1 : 0;
                SunConstructEntity fb = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIREBALL,
                        getX(), getY() + 1.5, getZ(), 1.0F, 1.0F, 1.0F, yaw, pitch, 240);
                fb.withSubMode(2).withVariant(var).withSpeed(steep ? 0.42F : 0.65F);
                if (var == 0) {
                    fb.withFireCooldown(Math.max(41, 185 - cardTick));
                }
            }
            if (cardTick == 100) {
                float yaw = sl.random.nextFloat() * 360.0F - 180.0F;
                float pitch = -(48.0F + sl.random.nextFloat() * 20.0F);
                SunConstructEntity ice = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.ICEBALL,
                        getX(), getY() + 1.5, getZ(), 1.1F, 1.1F, 1.1F, yaw, pitch, 260);
                ice.withSubMode(2);
            }
        } else if (cardTick >= 150) {
            setVisualPitch(Mth.approach(getVisualPitch(), 0.0F, 3.0F));
            faceTarget(target);
        }
    }

    // --- Ability 27: Sun Spear Rain + 8-Way Laser Chains + Counter Ice Spear ---
    private void runAbility27SunArrows(ServerLevel sl, LivingEntity target) {
        glideTo(arenaOriginX + 0.5, arenaY(71.0), arenaOriginZ - 23.0, 0.08);
        faceTarget(target);
        if (cardTick >= 10 && cardTick <= 190 && (cardTick - 10) % 44 == 0) {
            double sx = arenaOriginX + (sl.random.nextInt(41) - 20);
            double sy = arenaY(76.0) + sl.random.nextInt(22);
            double sz = arenaOriginZ - 54.0;
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.SUN_ARROW,
                    sx, sy, sz, 0.0F, 0.0F, 0.0F, 0.0F, 30.0F, 220);
        }
        if (cardTick == 180) {
            double sx = arenaOriginX + (sl.random.nextInt(31) - 15);
            double sy = arenaY(82.0) + sl.random.nextInt(12);
            double sz = arenaOriginZ - 54.0;
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.ICE_ARROW,
                    sx, sy, sz, 0.0F, 0.0F, 0.0F, 0.0F, 30.0F, 240);
        }
    }

    // --- Ability 28: Fire Ghost Swarm Rising from Arena Rim ---
    private void runAbility28FireGhosts(ServerLevel sl, LivingEntity target) {
        glideTo(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5, 0.1);
        faceTarget(target);
        if (cardTick == 5) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
            if (bolt != null) {
                bolt.moveTo(getX(), getY(), getZ());
                bolt.setVisualOnly(true);
                sl.addFreshEntity(bolt);
            }
            for (ServerPlayer p : getNearbyArenaPlayers(sl)) {
                p.removeEffect(MobEffects.NIGHT_VISION);
            }
        }
        if (cardTick >= 20 && cardTick <= 500 && (cardTick - 20) % 12 == 0) {
            double ang = sl.random.nextDouble() * Math.PI * 2.0;
            double gx = arenaOriginX + 0.5 + Math.cos(ang) * 26.5;
            double gz = arenaOriginZ + 0.5 + Math.sin(ang) * 26.5;
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.FIREGHOST,
                    gx, arenaY(50.0), gz, 1.5F, 1.5F, 1.5F, 0.0F, 0.0F, 220);
        }
    }

    // --- Ability 29 Ultimate (final_ability): Rising Lava + Solar Updraft Flight + Lava Rays + Stonewalls + Y-Rays! ---
    private void runAbility29Ultimate(ServerLevel sl, LivingEntity target, List<ServerPlayer> players) {
        if (cardTick == 5) {
            this.ultimateInvuln = true;
            for (ServerPlayer p : players) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_ultimate_begin"), true);
            }
        }
        if (cardTick <= 740) {
            glideTo(arenaOriginX + 0.5, arenaY(96.0), arenaOriginZ - 49.0, 0.09);
            setVisualYaw(0.0F);
            setVisualPitch(0.0F);
        } else {
            glideTo(arenaOriginX + 0.5, arenaY(HOVER_Y), arenaOriginZ + 0.5, 0.1);
            faceTarget(target);
        }

        if (cardTick == 80) {
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.MAGICAL_CIRCLE_29,
                    arenaOriginX + 0.5, arenaY(96.0), arenaOriginZ - 49.0, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 722);
        }
        if (cardTick == 90) {
            // Rising Lava Lake + Grant smooth temporary Solar Updraft Flight to all arena players!
            SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.LAVA_LAKE,
                    arenaOriginX + 0.5, arenaY(50.0), arenaOriginZ + 0.5, 20.0F, 16.0F, 20.0F, 0.0F, 0.0F, 712);
            for (ServerPlayer p : players) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.sun_lava_rising"), true);
                grantUpdraftFlight(p);
            }
        }

        // Maintain updraft flight & out-of-bounds lava bomb deterrent during 100..790
        if (cardTick >= 100 && cardTick < 795) {
            for (ServerPlayer p : players) {
                if (!grantedUpdraftFlight.containsKey(p.getUUID())) {
                    grantUpdraftFlight(p);
                }
            }
            for (LivingEntity p : getCachedArenaVictims(sl)) {
                if (!BossTargets.engaged(this, p)) continue;
                double dist = Math.hypot(p.getX() - (arenaOriginX + 0.5), p.getZ() - (arenaOriginZ + 0.5));
                if (dist > 25.0 || p.getY() > arenaY(115.0)) {
                    ab29OutOfBoundsAccum++;
                    if (ab29OutOfBoundsAccum >= 18) {
                        ab29OutOfBoundsAccum = 0;
                        SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.ALTAR_FIREBALL,
                                arenaOriginX + (sl.random.nextInt(31) - 15), arenaY(86.0) + sl.random.nextInt(14), arenaOriginZ - 65.0,
                                2.0F, 2.0F, 2.0F, 0.0F, 0.0F, 200).withSubMode(1).withLockedVictim(p.getUUID());
                    }
                }
            }
        }

        // Active Ultimate Barrage (ticks 140..735)
        if (cardTick >= 140 && cardTick <= 735) {
            // 1. Orbiting 4-Beam Lava Rays (re-summon every 295 ticks)
            if (cardTick == 140 || cardTick == 435) {
                double cx = Mth.clamp(target.getX(), arenaOriginX - 18.0, arenaOriginX + 18.0);
                double cy = Mth.clamp(target.getY(), arenaY(69.0), arenaY(105.0));
                double[][] corners = {{-10, -10}, {-10, 10}, {10, 10}, {10, -10}};
                int[] startPhases = {60, 40, 20, 0};
                int collapseShift = sl.random.nextInt(80);
                for (int i = 0; i < 4; i++) {
                    SunConstructEntity ray = SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.LAVA_RAY,
                            cx + corners[i][0], cy + corners[i][1], arenaOriginZ + 0.5,
                            140.0F, 0.0F, 0.0F, 0.0F, 0.0F, 290);
                    ray.withCycleTick(startPhases[i]).withFireCooldown(collapseShift);
                }
            }
            // 2. Rapid Horizontal Stonewall-29 Barrage every 11 ticks
            if ((cardTick - 140) % 11 == 0) {
                boolean aimed = sl.random.nextInt(7) == 0;
                double sx = aimed ? target.getX() : arenaOriginX + (sl.random.nextInt(45) - 22);
                double sy = aimed ? target.getY() : arenaY(62.0) + sl.random.nextInt(50);
                double sz = arenaOriginZ - 66.0;
                sl.sendParticles(ParticleTypes.FLASH, sx, sy, sz, 1, 0, 0, 0, 0);
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.STONEWALL_29,
                        sx, sy, sz, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 240).withVariant(sl.random.nextInt(3));
            }
            // 3. Vertical Y-Ray Fire Pillars every 168 ticks
            if ((cardTick - 140) % 168 == 0) {
                double yx = arenaOriginX + (sl.random.nextInt(37) - 18);
                double yz = arenaOriginZ + (sl.random.nextInt(37) - 18);
                SunConstructEntity.spawn(sl, this, SunConstructEntity.Kind.Y_RAY_WARNING,
                        yx, arenaY(FLOOR_Y), yz, 7.0F, 100.0F, 7.0F, 0.0F, 0.0F, 42);
            }
        }

        if (cardTick == 800) {
            restoreAllUpdraftFlight(true);
        }
        if (cardTick == 840) {
            this.ultimateInvuln = false;
        }
    }

    private void grantUpdraftFlight(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        CompoundTag pd = player.getPersistentData();
        if (!grantedUpdraftFlight.containsKey(player.getUUID())) {
            boolean prevMayFly = pd.getBoolean(TAG_UPDRAFT_FLIGHT)
                    ? pd.getBoolean(TAG_PREV_MAYFLY)
                    : player.getAbilities().mayfly;
            grantedUpdraftFlight.put(player.getUUID(), prevMayFly);
            pd.putBoolean(TAG_UPDRAFT_FLIGHT, true);
            pd.putBoolean(TAG_PREV_MAYFLY, prevMayFly);
        }
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.setDeltaMovement(player.getDeltaMovement().x, Math.max(0.55, player.getDeltaMovement().y), player.getDeltaMovement().z);
        player.hurtMarked = true;
    }

    public static void restoreUpdraftFlightIfTagged(ServerPlayer player, boolean giveSlowFalling) {
        CompoundTag pd = player.getPersistentData();
        if (!pd.getBoolean(TAG_UPDRAFT_FLIGHT)) {
            return;
        }
        boolean prevMayFly = pd.getBoolean(TAG_PREV_MAYFLY);
        pd.remove(TAG_UPDRAFT_FLIGHT);
        pd.remove(TAG_PREV_MAYFLY);
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = prevMayFly;
            if (!prevMayFly) {
                player.getAbilities().flying = false;
            }
            player.onUpdateAbilities();
            if (giveSlowFalling) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, false, false));
            }
        }
    }

    private void restoreAllUpdraftFlight(boolean giveSlowFalling) {
        if (grantedUpdraftFlight.isEmpty() || !(this.level() instanceof ServerLevel sl)) return;
        for (var entry : grantedUpdraftFlight.entrySet()) {
            ServerPlayer p = sl.getServer().getPlayerList().getPlayer(entry.getKey());
            if (p != null) {
                CompoundTag pd = p.getPersistentData();
                boolean prevMayFly = pd.getBoolean(TAG_UPDRAFT_FLIGHT) ? pd.getBoolean(TAG_PREV_MAYFLY) : entry.getValue();
                pd.remove(TAG_UPDRAFT_FLIGHT);
                pd.remove(TAG_PREV_MAYFLY);
                if (!p.isCreative() && !p.isSpectator()) {
                    p.getAbilities().mayfly = prevMayFly;
                    if (!prevMayFly) {
                        p.getAbilities().flying = false;
                    }
                    p.onUpdateAbilities();
                    if (giveSlowFalling) {
                        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, false, false));
                    }
                }
            }
        }
        grantedUpdraftFlight.clear();
    }

    private void resetActiveConstructs() {
        lastRayTick = -2;
        clearAltarBarriers();
        restoreAllUpdraftFlight(true);
        this.ultimateInvuln = false;
        this.altarActive = false;
        if (this.level() instanceof ServerLevel sl) {
            AABB box = new AABB(arenaOriginX - 110, arenaY(20), arenaOriginZ - 110, arenaOriginX + 110, arenaY(160), arenaOriginZ + 110);
            for (SunConstructEntity c : sl.getEntitiesOfClass(SunConstructEntity.class, box)) {
                if (this.getUUID().equals(c.getOwnerBossUuid())) {
                    c.discard();
                }
            }
        }
    }

    // =========================================================================
    // Movement, Targeting, Death & Cleanup Helpers
    // =========================================================================

    private void glideTo(double tx, double ty, double tz, double factor) {
        setPos(Mth.lerp(factor, getX(), tx), Mth.lerp(factor, getY(), ty), Mth.lerp(factor, getZ(), tz));
    }

    private void faceTarget(LivingEntity p) {
        aimBossAt(p.getX(), p.getY() + 1.0, p.getZ());
    }

    private void aimBossAt(double tx, double ty, double tz) {
        double dx = tx - getX();
        double dy = ty - (getY() + APERTURE_Y);
        double dz = tz - getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.max(1.0E-5, horiz)));
        setVisualYaw(Mth.approachDegrees(getVisualYaw(), yaw, 18.0F));
        setVisualPitch(Mth.approach(getVisualPitch(), pitch, 14.0F));
        this.setYRot(getVisualYaw());
    }

    private static Vec3 forwardVecFromYawPitch(float yaw, float pitch) {
        double yr = Math.toRadians(yaw);
        double pr = Math.toRadians(pitch);
        double cp = Math.cos(pr);
        return new Vec3(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp);
    }

    private AABB combatBounds() {
        return new AABB(arenaOriginX - 80, arenaY(40), arenaOriginZ - 80, arenaOriginX + 80, arenaY(140), arenaOriginZ + 80);
    }

    List<ServerPlayer> getNearbyArenaPlayers(ServerLevel sl) {
        List<ServerPlayer> players = sl.players();
        if (players.isEmpty()) {
            return List.of();
        }
        AABB bounds = combatBounds();
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer p : players) {
            if (p.isAlive() && !p.isSpectator() && bounds.intersects(p.getBoundingBox())) {
                result.add(p);
            }
        }
        return result;
    }

    List<LivingEntity> getCachedArenaVictims(ServerLevel sl) {
        long now = sl.getGameTime();
        if (this.cachedVictimsTick != now) {
            this.cachedVictimsTick = now;
            this.cachedVictims = sl.getEntitiesOfClass(LivingEntity.class, combatBounds(),
                    victim -> BossTargets.canHit(this, victim));
        }
        return this.cachedVictims;
    }

    @Override
    protected void onDropBossRewards(DamageSource source) {
        if (this.rewardsDropped) return;
        this.rewardsDropped = true;
        this.lifecycle = Lifecycle.DEFEATED;
        if (hasArenaOrigin && level() instanceof ServerLevel sl && SolarSanctumManager.isInSolarSanctum(sl))
            SolarSanctumManager.onFinaleStarted(sl, arenaOriginX, arenaOriginZ);
        this.entityData.set(DATA_FINALE_START, this.level().getGameTime());
        setHiddenVisual(false);
        setFrozenVulnerable(true);
        syncSolarVisuals();
        this.setMusicState(MUSIC_SILENT);
        resetActiveConstructs();

        if (source.getEntity() instanceof ServerPlayer killer) altarRecipient = killer.getUUID();
        else if (getKillCredit() instanceof ServerPlayer credited) altarRecipient = credited.getUUID();
    }

    private void finishDefeat(ServerLevel sl) {
        this.spawnAtLocation(new ItemStack(AetherItems.GOLD_DUNGEON_KEY.get()));
        this.spawnAtLocation(new ItemStack(ModRegistries.SOLAR_EMBER.get(), 2 + random.nextInt(3)));
        var nearby = getNearbyArenaPlayers(sl);
        ServerPlayer player = altarRecipient == null ? null : sl.getServer().getPlayerList().getPlayer(altarRecipient);
        if (player == null || !player.isAlive()) player = nearby.stream()
                .min(java.util.Comparator.comparingDouble(p -> distanceToSqr(p))).orElse(null);
        ItemStack altar = new ItemStack(com.aetherteam.aether.block.AetherBlocks.SUN_ALTAR.get());
        if (player == null) spawnAtLocation(altar);
        else if (!player.getInventory().add(altar)) player.drop(altar, false);
        for (ServerPlayer p : nearby) p.sendSystemMessage(Component.translatable("message.aether_reforged.legendary_sun_defeated"));
        if (hasArenaOrigin && SolarSanctumManager.isInSolarSanctum(sl))
            SolarSanctumManager.onLegendaryBossDefeated(sl, arenaOriginX, arenaOriginZ);
    }

    public float finaleAge(float partial) {
        long start = entityData.get(DATA_FINALE_START);
        long resume = entityData.get(DATA_FRACTURE_RESUME);
        if (resume >= 0) return ICE_COVER_TICK + Math.max(0, level().getGameTime() - resume) + partial;
        return Math.min(ICE_COVER_TICK, Math.max(0, start < 0 ? deathTime : level().getGameTime() - start) + partial);
    }

    @Override
    protected void tickDeath() {
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        deathTime++;
        if (!(level() instanceof ServerLevel server)) return;
        if (deathTime <= ICE_COVER_TICK && hasArenaOrigin && SolarSanctumManager.isInSolarSanctum(server)) {
            if (freeze == null) freeze = new SolarFreeze(server, arenaOriginX, arenaOriginZ);
            freeze.prepare();
            if (deathTime == ICE_COVER_TICK && !freeze.advance()) {
                entityData.set(DATA_FROST_RADIUS, freeze.radius());
                deathTime--;
                if (tickCount % 18 == 0) playSound(SoundEvents.GLASS_BREAK, 1.2F, .82F);
                return;
            }
        }
        if (deathTime == ICE_COVER_TICK) entityData.set(DATA_FRACTURE_RESUME, server.getGameTime());
        if (deathTime == 1 || deathTime == EYE_TICK) {
            playSound(SoundEvents.GLASS_BREAK, 2.2F, deathTime == 1 ? 1.25F : 0.62F);
            playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.8F, 0.65F);
        }
        if (deathTime == FRACTURE_TICK) {
            playSound(SoundEvents.GLASS_BREAK, 4.0F, 0.52F);
            playSound(SoundEvents.GENERIC_EXPLODE, 2.1F, 0.68F);
            ModNetworking.broadcastCameraShake(server, position(), 0.72F, 12);
        }
        if (deathTime >= FADE_TICK) {
            finishDefeat(server);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void onRemovedFromWorld() {
        if (freeze != null) { freeze.release(); freeze = null; }
        super.onRemovedFromWorld();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (freeze != null) { freeze.release(); freeze = null; }
        if (!this.level().isClientSide()) {
            resetActiveConstructs();
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (altarRecipient != null) tag.putUUID("AltarRecipient", altarRecipient);
        tag.putBoolean("HasOrigin", hasArenaOrigin);
        tag.putInt("ArenaYOffset", arenaYOffset);
        tag.putInt("OriginX", arenaOriginX);
        tag.putInt("OriginZ", arenaOriginZ);
        tag.putFloat("SolarShield", solarShield);
        tag.putDouble("PhaseOneMaxHealth", phaseOneMaxHealth);
        tag.putBoolean("AltarBarriersPlaced", altarBarriersPlaced);
        tag.putString("Lifecycle", lifecycle.name());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.hasArenaOrigin = tag.getBoolean("HasOrigin");
        this.arenaYOffset = tag.getInt("ArenaYOffset");
        this.arenaOriginX = tag.getInt("OriginX");
        this.arenaOriginZ = tag.getInt("OriginZ");
        if (hasArenaOrigin) setArenaOrigin(arenaOriginX, arenaOriginZ);
        if (tag.hasUUID("AltarRecipient")) altarRecipient = tag.getUUID("AltarRecipient");
        if (deathTime > 0) {
            rewardsDropped = true;
            entityData.set(DATA_FINALE_START, level().getGameTime() - deathTime);
            if (deathTime >= ICE_COVER_TICK) entityData.set(DATA_FRACTURE_RESUME, level().getGameTime() - deathTime + ICE_COVER_TICK);
        }
        if (tag.contains("SolarShield")) {
            this.solarShield = tag.getFloat("SolarShield");
        }
        if (tag.contains("PhaseOneMaxHealth")) {
            this.phaseOneMaxHealth = tag.getDouble("PhaseOneMaxHealth");
        }
        if (tag.getBoolean("AltarBarriersPlaced")) {
            this.pendingClearAltarBarriers = true;
        }
        if (tag.contains("Lifecycle")) {
            try {
                this.lifecycle = Lifecycle.valueOf(tag.getString("Lifecycle"));
            } catch (IllegalArgumentException ignored) {
                this.lifecycle = Lifecycle.DORMANT;
            }
        }
        this.setSecondaryMax(SHIELD_MAX);
        this.setSecondaryValue(this.solarShield);
        if (lifecycle == Lifecycle.ACTIVE_PHASE1 || lifecycle == Lifecycle.ACTIVE_PHASE2
                || lifecycle == Lifecycle.PHASE_TRANSITION || lifecycle == Lifecycle.AWAKEN_INTRO) {
            boolean p2 = lifecycle == Lifecycle.ACTIVE_PHASE2;
            setPhase(p2 ? 2 : 1);
            this.bossEvent.setColor(p2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
            setBossName(Component.translatable(p2
                    ? "entity.aether_reforged.legendary_sun_spirit.phase2"
                    : "entity.aether_reforged.legendary_sun_spirit.phase1"));
            setBossFight(true);
        }
        this.setMusicState(switch (this.lifecycle) {
            case ACTIVE_PHASE1 -> MUSIC_PHASE1;
            case ACTIVE_PHASE2 -> MUSIC_PHASE2;
            default -> MUSIC_SILENT;
        });
        syncSolarVisuals();
    }

    @Override
    public boolean isPositionInArena(BlockPos pos) {
        ensureOrigin();
        return Math.abs(pos.getX() - arenaOriginX) <= 105 && Math.abs(pos.getZ() - arenaOriginZ) <= 105;
    }

    @Override
    public BlockState convertBlock(BlockState state) { return null; }

    private static final java.util.function.Supplier<Music> CUSTOM_MUSIC_P1 =
            com.google.common.base.Suppliers.memoize(() -> new Music(ModRegistries.MUSIC_SUN_PHASE1.getHolder().orElseThrow(), 0, 0, true));
    private static final java.util.function.Supplier<Music> CUSTOM_MUSIC_P2 =
            com.google.common.base.Suppliers.memoize(() -> new Music(ModRegistries.MUSIC_SUN_PHASE2.getHolder().orElseThrow(), 0, 0, true));
    private static final java.util.function.Supplier<Music> VANILLA_MUSIC =
            com.google.common.base.Suppliers.memoize(() -> new Music(AetherSoundEvents.MUSIC_BOSS_SUN_SPIRIT.getHolder().orElseThrow(), 0, 0, true));

    @Nullable
    @Override
    public Music getBossMusic() {
        int ms = this.getMusicState();
        if (ms == MUSIC_SILENT) {
            return null;
        }
        if (AetherReforgedConfig.useVanillaBossMusic()) {
            return VANILLA_MUSIC.get();
        }
        return ms == MUSIC_PHASE2 ? CUSTOM_MUSIC_P2.get() : CUSTOM_MUSIC_P1.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return AetherSoundEvents.ENTITY_SUN_SPIRIT_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return AetherSoundEvents.ENTITY_SUN_SPIRIT_DEATH.get();
    }

    @Override
    public boolean fireImmune() { return true; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
}
