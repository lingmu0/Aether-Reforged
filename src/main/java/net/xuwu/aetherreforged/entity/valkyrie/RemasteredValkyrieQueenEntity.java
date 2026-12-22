package net.xuwu.aetherreforged.entity.valkyrie;

import net.xuwu.aetherreforged.combat.BossTargets;
import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.item.AetherItems;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import net.xuwu.aetherreforged.worldgen.structure.ThroneRoof;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.BossActionController;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.RawAnimation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Remastered Valkyrie Queen — Sovereign of the Silver Acropolis.
 * Complete 7-skill combat kit:
 * 1. lance_charge   — Coiled charge with yellow-white spear-tip glow, then rapid thrust leaving translucent afterimages.
 * 2. excalibur_ult  — Phase II (<=50% HP) aerial Saber-Excalibur radiant pillar charge -> full-arena cleave (interruptible by emptying Posture Bar).
 * 3. aetherial_dive — No warning ring; locks onto player's foot position, plunges with uprooted floor debris & 3D ring-by-ring lifted block earthquake wave.
 * 4. lance_combo    — Crisp 3-hit melee lance combo (slash -> sweep -> thrust).
 * 5. thunder_orbs   — Recolored yellow-white parryable orbs with lowered selection weight.
 * 6. honor_guard    — Frontal/side hits trigger devastating golden counter-cleave (honor_counter); ONLY flanking behind breaks her guard.
 * 7. wing_barrage   — Ascends, spreads both wing pairs, fires multi-wave volleys of radiant golden-white feather blades.
 */
public class RemasteredValkyrieQueenEntity extends RemasteredBossEntity<RemasteredValkyrieQueenEntity> {
    public static final int LANCE_CHARGE_WINDUP = 22;
    public static final int EXCALIBUR_WINDUP = 140;
    public static final int EXCALIBUR_GLOW_TICK = 18;
    public static final int EXCALIBUR_BEAM_START_TICK = 36;
    public static final ResourceKey<DamageType> EXCALIBUR_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(AetherReforged.MOD_ID, "valkyrie_excalibur"));
    public static final int AETHERIAL_DIVE_WINDUP = 30;
    public static final int SPEAR_BOOMERANG_WINDUP = 20;
    public static final int ASCENSION_UPPERCUT_WINDUP = 14;
    public static final int TWIN_SERAPH_WINDUP = LANCE_CHARGE_WINDUP;
    public static final int FLASH_DEPARTURE_TICKS = 6;
    public static final int FLASH_ARRIVAL_TICKS = 8;
    public static final int DEATH_FADE_START = 14;
    public static final int DEATH_TICKS = 55;
    private static final int FLASH_COOLDOWN_TICKS = 90;
    private static final int FLASH_STUCK_TICKS = 40;
    private static final double FLASH_LONG_RANGE = 19.0;
    private static final double[] FLASH_SEARCH_RADII = {5.5, 6.7, 4.3};
    private static final RawAnimation DEATH_ANIMATION = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation THRONE_IDLE = RawAnimation.begin().thenLoop("throne_idle");
    private static final RawAnimation THRONE_RISE = RawAnimation.begin().thenPlayAndHold("throne_rise");
    private static final int GAUNTLET_PAUSE = 20;
    private static final int THRONE_RISE_TICKS = 12;

    private enum GauntletState {
        PRE_GAUNTLET, GAUNTLET_ACTIVE, GAUNTLET_CLEARED
    }

    private static final EntityDataAccessor<Boolean> DATA_LANCE_THROWN =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_UPPERCUT_WHIFFED =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<CompoundTag> DATA_FLASH_STEP =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> DATA_DIVE_PITCH =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> DATA_GAUNTLET_ROOM =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> DATA_THRONE =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_THRONE_RISE =
            SynchedEntityData.defineId(RemasteredValkyrieQueenEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions GOLD_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.34F), 1.15F);
    private static final DustParticleOptions WHITE_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.99F, 0.88F), 0.95F);

    // Complete 11-skill combat repertoire (original 7 + Boomerang Lance, Ascension Uppercut, Cross Sanctum, Twin Seraph Cross)
    private static final BossAction ACTION_LANCE_CHARGE = new BossAction(
            "lance_charge", "lance_charge", LANCE_CHARGE_WINDUP, 12, 14, 78, 4.5, 22.0, 1, true, 26);
    private static final BossAction ACTION_EXCALIBUR_ULT = new BossAction(
            "excalibur_ult", "excalibur_ult", EXCALIBUR_WINDUP, 18, 24, 420, 0.0, 34.0, 2, true, 20);
    private static final BossAction ACTION_AETHERIAL_DIVE = new BossAction(
            "aetherial_dive", "aetherial_dive", AETHERIAL_DIVE_WINDUP, 16, 20, 120, 5.5, 26.0, 1, false, 24);
    private static final BossAction ACTION_LANCE_COMBO = new BossAction(
            "lance_combo", "lance_combo", 10, 22, 14, 40, 0.0, 7.5, 1, true, 30);
    private static final BossAction ACTION_THUNDER_ORBS = new BossAction(
            "thunder_orbs", "cast_orbs", 16, 14, 12, 150, 6.0, 26.0, 1, true, 10);
    private static final BossAction ACTION_HONOR_GUARD = new BossAction(
            "honor_guard", "honor_guard", 4, 32, 10, 125, 0.0, 8.0, 1, true, 18);
    private static final BossAction ACTION_WING_BARRAGE = new BossAction(
            "wing_barrage", "wing_barrage", 18, 72, 16, 130, 4.5, 28.0, 1, true, 22);
    private static final BossAction ACTION_SPEAR_BOOMERANG = new BossAction(
            "spear_boomerang", "spear_boomerang", SPEAR_BOOMERANG_WINDUP, 58, 14, 165, 5.0, 26.0, 1, true, 22);
    private static final BossAction ACTION_ASCENSION_UPPERCUT = new BossAction(
            "ascension_uppercut", "ascension_uppercut", ASCENSION_UPPERCUT_WINDUP, 36, 18, 135, 0.0, 6.5, 1, true, 24);
    private static final BossAction ACTION_CROSS_SANCTUM = new BossAction(
            "cross_sanctum", "cross_sanctum", 18, 74, 16, 210, 0.0, 22.0, 1, true, 20);
    private static final BossAction ACTION_TWIN_SERAPH_CROSS = new BossAction(
            "twin_seraph_cross", "lance_charge", TWIN_SERAPH_WINDUP, 12, 14, 135, 4.0, 26.0, 2, true, 28);

    // Internal triggered counterattack — NEVER registered in the random selection pool!
    private static final BossAction ACTION_HONOR_COUNTER = new BossAction(
            "honor_counter", "honor_counter", 3, 10, 10, 0, 0.0, 8.0, 1, false, 0);

    private static Map<Block, Function<BlockState, BlockState>> dungeonBlockConversions;

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copyBlockProperties(BlockState source, BlockState target) {
        BlockState result = target;
        for (net.minecraft.world.level.block.state.properties.Property prop : source.getProperties()) {
            if (result.hasProperty(prop)) {
                result = result.setValue(prop, source.getValue(prop));
            }
        }
        return result;
    }

    private static Map<Block, Function<BlockState, BlockState>> getDungeonBlockConversions() {
        if (dungeonBlockConversions == null) {
            dungeonBlockConversions = Map.ofEntries(
                    Map.entry(AetherBlocks.LOCKED_ANGELIC_STONE.get(), s -> AetherBlocks.ANGELIC_STONE.get().defaultBlockState()),
                    Map.entry(AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get(), s -> AetherBlocks.LIGHT_ANGELIC_STONE.get().defaultBlockState()),
                    Map.entry(ModRegistries.LOCKED_QUICKSOIL_GLASS.get(), s -> AetherBlocks.QUICKSOIL_GLASS.get().defaultBlockState()),
                    Map.entry(ModRegistries.LOCKED_PILLAR.get(), s -> copyBlockProperties(s, AetherBlocks.PILLAR.get().defaultBlockState())),
                    Map.entry(ModRegistries.LOCKED_PILLAR_TOP.get(), s -> copyBlockProperties(s, AetherBlocks.PILLAR_TOP.get().defaultBlockState())),
                    Map.entry(ModRegistries.LOCKED_ANGELIC_STAIRS.get(), s -> copyBlockProperties(s, AetherBlocks.ANGELIC_STAIRS.get().defaultBlockState())),
                    Map.entry(ModRegistries.LOCKED_ANGELIC_SLAB.get(), s -> copyBlockProperties(s, AetherBlocks.ANGELIC_SLAB.get().defaultBlockState())),
                    Map.entry(ModRegistries.LOCKED_ANGELIC_WALL.get(), s -> copyBlockProperties(s, AetherBlocks.ANGELIC_WALL.get().defaultBlockState())),
                    Map.entry(AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
                    Map.entry(AetherBlocks.BOSS_DOORWAY_LIGHT_ANGELIC_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
                    Map.entry(AetherBlocks.TREASURE_DOORWAY_ANGELIC_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
                    Map.entry(AetherBlocks.TREASURE_DOORWAY_LIGHT_ANGELIC_STONE.get(), s -> Blocks.AIR.defaultBlockState())
            );
        }
        return dungeonBlockConversions;
    }

    public record Afterimage(double x, double y, double z, float yBodyRot, int age, int maxAge) {
        public Afterimage aged() {
            return new Afterimage(x, y, z, yBodyRot, age + 1, maxAge);
        }

        public float alpha(float partialTick) {
            float t = Mth.clamp((age + partialTick) / Math.max(1.0F, maxAge), 0.0F, 1.0F);
            return 0.56F * (1.0F - t);
        }
    }

    public record FlashStep(Vec3 departure, float departureYaw, @Nullable Vec3 arrival, float arrivalYaw) {}

    private Vec3 chargeDirection = new Vec3(0.0, 0.0, 1.0);
    private boolean hoveringOverGap;
    private Vec3 diveStartPos = Vec3.ZERO;
    private Vec3 diveTargetPos = Vec3.ZERO;
    private Vec3 diveWaveOrigin = Vec3.ZERO;
    private boolean diveWaveActive = false;
    private int diveWaveAge = 0;
    private boolean pendingExcaliburCast = false;
    private int featherScatterCooldown = 0;
    private final Set<Integer> hitTargetsThisBeat = new HashSet<>();

    // Posture bar cooldown state
    private int postureHitCooldownTicks = 0;
    private int postureBreakImmunityTicks = 0;
    private int postureRegenDelayTicks = 0;

    // New skill runtime state (Boomerang Lance, Ascension Uppercut, Cross Sanctum, Twin Seraph Cross)
    private UUID activeBoomerangLanceUuid;
    private Vec3 boomerangPlantPos = Vec3.ZERO;
    private Vec3 boomerangThrowOrigin = Vec3.ZERO;
    private double boomerangFlankSign = 1.0;
    private boolean uppercutConnected = false;
    private UUID uppercutVictimUuid;
    private final List<UUID> uppercutLaunchedVictims = new ArrayList<>();
    private Vec3 sanctumCenter = Vec3.ZERO;
    private double sanctumAngle1 = 0.0;
    private double sanctumAngle2 = 0.0;
    private Vec3 twinCrossPoint = Vec3.ZERO;

    // Client-side translucent afterimage trail (whimravager PillagerWarlordRenderer style)
    private final List<Afterimage> afterimages = new ArrayList<>();
    @Nullable
    private FlashStep flashStep;
    @Nullable
    private Vec3 plannedFlashDest;
    private boolean plannedFlashNeedsFloor;
    private int flashStepStartTick;
    private int nextFlashStepTick;
    private int blockedPursuitTicks;
    private int pursuitTargetId = -1;
    private double lastPursuitDistance = Double.POSITIVE_INFINITY;
    private float lastExcaliburClearProgress = -1.0F;
    private double lastExcaliburX;
    private double lastExcaliburY;
    private double lastExcaliburZ;
    @Nullable
    private LivingEntity tickTarget;
    private final BossActionController.ActionCallbacks combatCallbacks = new BossActionController.ActionCallbacks() {
        @Override
        public void onStaggerTick(int remainingTicks) {
            setNoGravity(false);
            setDeltaMovement(0.0, getDeltaMovement().y, 0.0);
        }

        @Override
        public void onStaggerComplete() {
            refillSecondaryBar();
            postureBreakImmunityTicks = AetherReforgedConfig.QUEEN_POSTURE.breakImmunityTicks();
            postureHitCooldownTicks = 0;
            postureRegenDelayTicks = 0;
            if (pendingExcaliburCast) {
                launchExcaliburUltimate();
            }
        }

        @Override
        public void onActionWindup(BossAction action, int stageTick) {
            if (tickTarget != null) {
                handleWindup(action, stageTick, tickTarget);
            }
        }

        @Override
        public void onActionActive(BossAction action, int stageTick) {
            if (tickTarget != null) {
                handleActive(action, stageTick, tickTarget);
            }
        }

        @Override
        public void onActionRecovery(BossAction action, int stageTick) {
            handleRecovery(action, stageTick);
        }
    };
    private GauntletState gauntletState = GauntletState.PRE_GAUNTLET;
    private int gauntletPair;
    private boolean gauntletPairReleased;
    private int gauntletPause;
    private int gauntletEmptyTicks;
    private int defeatedGuardSlots;
    @Nullable
    private UUID gauntletChallenger;
    private Vec3 throneArenaCenter = Vec3.ZERO;
    private float throneYaw;

    public RemasteredValkyrieQueenEntity(EntityType<? extends RemasteredValkyrieQueenEntity> type, Level level) {
        super(type, level, BossEvent.BossBarColor.WHITE);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_LANCE_THROWN, false);
        this.entityData.define(DATA_UPPERCUT_WHIFFED, false);
        this.entityData.define(DATA_FLASH_STEP, new CompoundTag());
        this.entityData.define(DATA_DIVE_PITCH, 30.0F);
        this.entityData.define(DATA_GAUNTLET_ROOM, new CompoundTag());
        this.entityData.define(DATA_THRONE, false);
        this.entityData.define(DATA_THRONE_RISE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!this.level().isClientSide() || !DATA_FLASH_STEP.equals(key)) {
            return;
        }
        CompoundTag data = this.entityData.get(DATA_FLASH_STEP);
        if (data.isEmpty()) {
            this.flashStep = null;
            return;
        }
        Vec3 departure = readFlashPosition(data, "From");
        Vec3 arrival = data.contains("ToX") ? readFlashPosition(data, "To") : null;
        this.flashStep = new FlashStep(departure, data.getFloat("FromYaw"), arrival, data.getFloat("ToYaw"));
        this.flashStepStartTick = this.tickCount;
        this.afterimages.clear();
        if (arrival != null) {
            // Vanilla interpolates even teleport packets over three ticks. Snap before drawing the arrival.
            float yaw = this.flashStep.arrivalYaw();
            this.moveTo(arrival.x, arrival.y, arrival.z, yaw, 0.0F);
            this.lerpSteps = 0;
            this.lerpHeadSteps = 0;
            this.yBodyRotO = this.yBodyRot = yaw;
            this.yHeadRotO = this.yHeadRot = yaw;
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static Vec3 readFlashPosition(CompoundTag tag, String prefix) {
        return new Vec3(tag.getDouble(prefix + "X"), tag.getDouble(prefix + "Y"), tag.getDouble(prefix + "Z"));
    }

    private static void writeFlashPosition(CompoundTag tag, String prefix, Vec3 pos, float yaw) {
        tag.putDouble(prefix + "X", pos.x);
        tag.putDouble(prefix + "Y", pos.y);
        tag.putDouble(prefix + "Z", pos.z);
        tag.putFloat(prefix + "Yaw", yaw);
    }

    private void setFlashStep(@Nullable FlashStep step) {
        this.flashStep = step;
        this.flashStepStartTick = this.tickCount;
        CompoundTag data = new CompoundTag();
        if (step != null) {
            writeFlashPosition(data, "From", step.departure(), step.departureYaw());
            if (step.arrival() != null) {
                writeFlashPosition(data, "To", step.arrival(), step.arrivalYaw());
            }
        }
        this.entityData.set(DATA_FLASH_STEP, data);
    }

    @Nullable
    public FlashStep getFlashStep() {
        return this.isAlive() ? this.flashStep : null;
    }

    public float getFlashStepAge(float partialTick) {
        return this.tickCount - this.flashStepStartTick + partialTick;
    }

    public boolean isExecutingTwinSeraphCross() {
        return this.actionController.getCurrentAction() == ACTION_TWIN_SERAPH_CROSS;
    }

    public boolean isLanceThrown() {
        return this.entityData.get(DATA_LANCE_THROWN);
    }

    public void setLanceThrown(boolean thrown) {
        this.entityData.set(DATA_LANCE_THROWN, thrown);
    }

    public boolean isUppercutWhiffed() {
        return this.entityData.get(DATA_UPPERCUT_WHIFFED);
    }

    public void setUppercutWhiffed(boolean whiffed) {
        this.entityData.set(DATA_UPPERCUT_WHIFFED, whiffed);
    }

    public void onBoomerangLanceCaught() {
        this.setLanceThrown(false);
        this.activeBoomerangLanceUuid = null;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 560.0)
                .add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
                .add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void registerCombatActions() {
        actionController.register(ACTION_LANCE_CHARGE);
        actionController.register(ACTION_EXCALIBUR_ULT);
        actionController.register(ACTION_AETHERIAL_DIVE);
        actionController.register(ACTION_LANCE_COMBO);
        actionController.register(ACTION_THUNDER_ORBS);
        actionController.register(ACTION_HONOR_GUARD);
        actionController.register(ACTION_WING_BARRAGE);
        actionController.register(ACTION_SPEAR_BOOMERANG);
        actionController.register(ACTION_ASCENSION_UPPERCUT);
        actionController.register(ACTION_CROSS_SANCTUM);
        actionController.register(ACTION_TWIN_SERAPH_CROSS);
    }

    @Override
    protected boolean usesCustomBossHud() {
        return true;
    }

    @Override
    public ModNetworking.BossTheme getBossTheme() {
        return ModNetworking.BossTheme.SILVER;
    }

    @Override
    public String getSecondaryBarLabelKey() {
        return "hud.aether_reforged.valkyrie_posture";
    }

    @Override
    public float getBaseSecondaryBarMax() {
        return AetherReforgedConfig.QUEEN_POSTURE.maxPosture();
    }

    @Override
    public void refillSecondaryBar() {
        float targetMax = getBaseSecondaryBarMax();
        if (Math.abs(this.getSecondaryMax() - targetMax) > 0.001F) {
            this.setSecondaryMax(targetMax);
        }
        super.refillSecondaryBar();
    }

    @Override
    public float getPhaseTwoThreshold() {
        return 0.50F;
    }

    @Override
    protected Component generateDefaultBossName() {
        return Component.translatable("entity.aether_reforged.remastered_valkyrie_queen.bossbar");
    }

    @Override
    protected void beginPhaseTwo() {
        this.setPhase(2);
        this.onEnterPhaseTwo();
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastCameraShake(sl, this.position(), 1.05F, 22);
        }
        // Immediately unleash Saber Excalibur ultimate when crossing 50% HP (no invulnerable transition
        // lock so players can immediately deplete her Posture Bar to interrupt the charge!).
        if (this.isStaggered()) {
            this.pendingExcaliburCast = true;
        } else {
            launchExcaliburUltimate();
        }
    }

    private void launchExcaliburUltimate() {
        this.pendingExcaliburCast = false;
        this.diveWaveActive = false;
        this.lastExcaliburClearProgress = -1.0F;
        this.setLanceThrown(false);
        this.setUppercutWhiffed(false);
        this.postureBreakImmunityTicks = 0; // Always allow interrupting Excalibur!
        this.postureHitCooldownTicks = 0;
        this.hitTargetsThisBeat.clear();
        this.refillSecondaryBar();
        this.actionController.putCooldown(ACTION_EXCALIBUR_ULT.id(), 0);
        this.actionController.startAction(ACTION_EXCALIBUR_ULT);
    }

    @Override
    protected void onEnterPhaseTwo() {
        this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2.1F, 1.12F);
        this.playSound(SoundEvents.BELL_RESONATE, 2.0F, 1.30F);
        this.playSound(AetherSoundEvents.BLOCK_AETHER_PORTAL_TRIGGER.get(), 1.3F, 1.10F);
        this.bossEvent.setColor(BossEvent.BossBarColor.YELLOW);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 2.2, this.getZ(), 48, 1.6, 2.0, 1.6, 0.12);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 2.2, this.getZ(), 36, 1.4, 1.8, 1.4, 0.18);
        }
    }

    @Override
    protected void onSecondaryBarDepleted() {
        BossAction interrupted = this.actionController.getCurrentAction();
        boolean interruptedExcalibur = interrupted != null && interrupted.id().equals(ACTION_EXCALIBUR_ULT.id());
        if (this.actionController.triggerStagger(AetherReforgedConfig.QUEEN_POSTURE.staggerTicks(), true)) {
            this.diveWaveActive = false;
            this.setLanceThrown(false);
            this.setUppercutWhiffed(false);
            this.activeBoomerangLanceUuid = null;
            this.postureHitCooldownTicks = 0;
            this.postureRegenDelayTicks = 0;
            if (interruptedExcalibur) {
                this.actionController.putCooldown(ACTION_EXCALIBUR_ULT.id(), 360);
                this.playSound(SoundEvents.BEACON_DEACTIVATE, 2.2F, 0.80F);
                this.playSound(SoundEvents.GLASS_BREAK, 1.6F, 1.15F);
            }
            this.playSound(SoundEvents.SHIELD_BREAK, 1.9F, 0.82F);
            this.playSound(SoundEvents.BELL_BLOCK, 1.85F, 0.64F);
            this.playSound(AetherSoundEvents.ENTITY_VALKYRIE_QUEEN_HURT.get(), 1.4F, 0.92F);
            this.setNoGravity(false);
            this.setDeltaMovement(0.0, -0.35, 0.0);
            if (this.level() instanceof ServerLevel sl) {
                ModNetworking.broadcastCameraShake(sl, this.position(), interruptedExcalibur ? 1.15F : 0.75F, 14);
                sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 2.0, this.getZ(), 36, 1.2, 1.4, 1.2, 0.16);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 2.0, this.getZ(), 28, 1.0, 1.3, 1.0, 0.15);
            }
        }
    }

    public void onDeflectedThunderOrbHit(float dmg) {
        this.hurt(this.damageSources().lightningBolt(), dmg);
        this.postureRegenDelayTicks = AetherReforgedConfig.QUEEN_POSTURE.regenDelayTicks();
        // Mechanic parry always chunks posture even during post-stagger immunity!
        this.reduceSecondaryBar(this.getSecondaryMax() * AetherReforgedConfig.QUEEN_POSTURE.mechanicChunkFraction());
        this.playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 1.4F, 1.2F);
    }

    @Override
    protected void onDropBossRewards(DamageSource source) {
        this.spawnAtLocation(new ItemStack(AetherItems.SILVER_DUNGEON_KEY.get()));
        this.spawnAtLocation(new ItemStack(ModRegistries.VALKYRIE_PLUME.get(), 1 + this.random.nextInt(2)));
        unlockExpandedBasilicaShell();
    }

    /**
     * Unlocks the extended Basilica peristyle, cathedral roof, and celestial cupola above roomBounds()
     * so all locked glass and stone become mineable once the Valkyrie Queen is defeated.
     */
    private void unlockExpandedBasilicaShell() {
        if (!(this.level() instanceof ServerLevel sl) || this.getDungeon() == null) {
            return;
        }
        AABB bounds = this.getDungeon().roomBounds();
        int minX = Mth.floor(bounds.minX) - 5;
        int maxX = Mth.ceil(bounds.maxX) + 5;
        int minY = Math.max(sl.getMinBuildHeight(), Mth.floor(bounds.minY));
        int maxY = Math.min(sl.getMaxBuildHeight() - 1, Mth.ceil(bounds.maxY) + 18);
        int minZ = Mth.floor(bounds.minZ) - 5;
        int maxZ = Mth.ceil(bounds.maxZ) + 5;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    if (!sl.hasChunkAt(cursor)) continue;
                    BlockState state = sl.getBlockState(cursor);
                    BlockState converted = convertBlock(state);
                    if (converted != null && !converted.equals(state)) {
                        sl.setBlock(cursor, converted, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    public void configureThrone(Vec3 seat, float yaw, AABB bounds, Vec3 arenaCenter) {
        this.entityData.set(DATA_THRONE, true);
        this.throneYaw = yaw;
        this.throneArenaCenter = arenaCenter;
        this.setDungeon(new BossRoomTracker<>(this, seat, bounds, new ArrayList<>()));
        this.setPos(throneSeat(seat));
    }

    // Keep the saved room anchor unchanged so existing thrones get the same correction.
    private Vec3 throneSeat(Vec3 anchor) {
        Direction back = Direction.fromYRot(this.throneYaw).getOpposite();
        return anchor.add(back.getStepX(), 1.0, back.getStepZ());
    }

    @Override
    public Vec3 getArenaCenter() {
        return this.entityData.get(DATA_THRONE) && this.getDungeon() != null
                ? this.throneArenaCenter : super.getArenaCenter();
    }

    @Override
    public boolean isPushable() {
        return (!this.entityData.get(DATA_THRONE) || this.isBossFight()) && super.isPushable();
    }

    public boolean isGauntletPairEngaged(int pair) {
        return this.gauntletState == GauntletState.GAUNTLET_ACTIVE && this.gauntletPairReleased
                && this.gauntletPair == pair;
    }

    public void recordGuardDefeated(int slot) {
        if (slot >= 0 && slot < ValkyrieGuardEntity.ARENA_GUARD_COUNT) {
            this.defeatedGuardSlots |= 1 << slot;
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GuardGauntlet", this.gauntletState.ordinal());
        tag.putInt("GuardGauntletPair", this.gauntletPair);
        tag.putBoolean("GuardGauntletPairReleased", this.gauntletPairReleased);
        tag.putInt("GuardGauntletPause", this.gauntletPause);
        tag.putInt("GuardDefeatedSlots", this.defeatedGuardSlots);
        if (this.gauntletChallenger != null) {
            tag.putUUID("GuardGauntletChallenger", this.gauntletChallenger);
        }
        if (this.entityData.get(DATA_THRONE)) {
            tag.putBoolean("SilverThrone", true);
            tag.putFloat("SilverThroneYaw", this.throneYaw);
            tag.putDouble("SilverArenaX", this.throneArenaCenter.x);
            tag.putDouble("SilverArenaY", this.throneArenaCenter.y);
            tag.putDouble("SilverArenaZ", this.throneArenaCenter.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.gauntletState = GauntletState.values()[Mth.clamp(
                tag.getInt("GuardGauntlet"), 0, GauntletState.values().length - 1)];
        this.gauntletPair = Mth.clamp(tag.getInt("GuardGauntletPair"), 0, 2);
        this.gauntletPairReleased = tag.getBoolean("GuardGauntletPairReleased");
        this.gauntletPause = Mth.clamp(tag.getInt("GuardGauntletPause"), 0, GAUNTLET_PAUSE);
        this.defeatedGuardSlots = tag.getInt("GuardDefeatedSlots");
        this.gauntletChallenger = tag.hasUUID("GuardGauntletChallenger") ? tag.getUUID("GuardGauntletChallenger") : null;
        this.entityData.set(DATA_THRONE, tag.getBoolean("SilverThrone") && this.getDungeon() != null);
        this.throneYaw = tag.getFloat("SilverThroneYaw");
        this.throneArenaCenter = new Vec3(tag.getDouble("SilverArenaX"), tag.getDouble("SilverArenaY"), tag.getDouble("SilverArenaZ"));
    }

    @Override
    public void reset() {
        removeEffect(net.xuwu.aetherreforged.core.ModRegistries.VALKYRIE_GRACE.get());
        if (this.isDeadOrDying()) {
            return;
        }
        this.pendingExcaliburCast = false;
        this.diveWaveActive = false;
        this.setLanceThrown(false);
        this.setUppercutWhiffed(false);
        this.activeBoomerangLanceUuid = null;
        this.postureHitCooldownTicks = 0;
        this.postureBreakImmunityTicks = 0;
        this.postureRegenDelayTicks = 0;
        this.hitTargetsThisBeat.clear();
        this.entityData.set(DATA_THRONE_RISE, 0);
        clearFlashStep();
        this.nextFlashStepTick = 0;
        super.reset();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.isDeadOrDying() || this.isBossFight()) {
            return InteractionResult.PASS;
        }
        if (!(this.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        this.playSound(AetherSoundEvents.ENTITY_VALKYRIE_QUEEN_INTERACT.get(), 1.35F, 1.0F);
        if (this.gauntletState == GauntletState.GAUNTLET_ACTIVE) {
            player.displayClientMessage(Component.translatable("message.aether_reforged.valkyrie_gauntlet_active"), true);
            return InteractionResult.CONSUME;
        }
        if (this.gauntletState == GauntletState.PRE_GAUNTLET && this.entityData.get(DATA_THRONE)) {
            List<ValkyrieGuardEntity> guards = linkedGuards(level);
            if (!guards.isEmpty() || !this.areGuardChunksReady(level)) {
                this.gauntletState = GauntletState.GAUNTLET_ACTIVE;
                this.gauntletChallenger = player.getUUID();
                this.gauntletPairReleased = false;
                this.gauntletPause = 0;
                this.gauntletEmptyTicks = 0;
                this.closeRoom();
                this.announceGauntlet(level, Component.translatable("message.aether_reforged.valkyrie_gauntlet_begin"));
                this.tickGuardGauntlet(level);
                return InteractionResult.CONSUME;
            }
        }
        this.gauntletState = GauntletState.GAUNTLET_CLEARED;
        player.sendSystemMessage(Component.translatable("message.aether_reforged.valkyrie_duel_begin"));
        this.startBossEncounter(player);
        return InteractionResult.CONSUME;
    }

    @Override
    public void startBossEncounter(@Nullable Player triggerPlayer) {
        if (this.isBossFight()) {
            return;
        }
        if (this.entityData.get(DATA_THRONE)) {
            if (this.gauntletState != GauntletState.GAUNTLET_CLEARED) {
                return;
            }
            this.entityData.set(DATA_THRONE_RISE, THRONE_RISE_TICKS);
        }
        super.startBossEncounter(triggerPlayer);
    }

    private boolean canPursue(@Nullable LivingEntity target) {
        return BossTargets.canHit(this, target) && CombatGeometry.inQueenPursuitRange(
                getArenaBounds(), position(), target.position(), getAttributeValue(Attributes.FOLLOW_RANGE));
    }

    // Nitrogen resets the fight when the room empties or the boss steps out. Keep the
    // original room for doors/rewards and track its participants through the chase instead.
    @Override
    public void trackDungeon() {
        var room = getDungeon();
        if (room == null || !isBossFight()) return;
        var participants = room.dungeonPlayers();
        participants.removeIf(id -> {
            Player player = level().getPlayerByUUID(id);
            if (canPursue(player)) return false;
            onDungeonPlayerRemoved(player);
            return true;
        });
        for (Player player : level().players()) {
            if ((room.isPlayerWithinRoom(player) || player == getTarget())
                    && !room.isPlayerTracked(player) && canPursue(player)) {
                participants.add(player.getUUID());
                onDungeonPlayerAdded(player);
            }
        }
        if (participants.isEmpty() && !canPursue(getTarget())) reset();
    }

    @Override
    protected LivingEntity acquireTarget() {
        if (getDungeon() == null || !isBossFight()) return super.acquireTarget();
        if (canPursue(getTarget())) return getTarget();
        // Another challenger may still be fighting outside even if the first one died.
        Player nearest = null;
        for (var id : getDungeon().dungeonPlayers()) {
            Player player = level().getPlayerByUUID(id);
            if (canPursue(player) && (nearest == null || distanceToSqr(player) < distanceToSqr(nearest))) {
                nearest = player;
            }
        }
        if (nearest == null) return super.acquireTarget();
        setTarget(nearest);
        return canPursue(getTarget()) ? getTarget() : null;
    }

    private boolean pursuingOutsideRoom() {
        var room = getDungeon();
        return room != null && isBossFight() && (!room.isBossWithinRoom()
                || getTarget() != null && !room.isPlayerWithinRoom(getTarget()));
    }

    private List<ValkyrieGuardEntity> linkedGuards(ServerLevel level) {
        return level.getEntitiesOfClass(ValkyrieGuardEntity.class, this.getArenaBounds().inflate(1.0),
                guard -> guard.isAlive() && guard.isGuardOf(this.getUUID()));
    }

    private boolean areGuardChunksReady(ServerLevel level) {
        AABB bounds = this.getArenaBounds();
        ChunkPos from = new ChunkPos(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ));
        ChunkPos to = new ChunkPos(BlockPos.containing(bounds.maxX - 0.01, bounds.minY, bounds.maxZ - 0.01));
        return ChunkPos.rangeClosed(from, to).allMatch(chunk -> level.areEntitiesLoaded(chunk.toLong()));
    }

    private boolean isGauntletParticipant(Player player) {
        return player.isAlive() && !player.isSpectator() && this.getArenaBounds().contains(player.position());
    }

    private void announceGauntlet(ServerLevel level, Component message) {
        level.players().stream().filter(this::isGauntletParticipant).forEach(player -> player.sendSystemMessage(message));
    }

    // The room tracker is server-only. Sync the occupied room once, including the breaks between pairs.
    public boolean hearsGuardMusic(Player player) {
        CompoundTag room = entityData.get(DATA_GAUNTLET_ROOM);
        return !room.isEmpty() && !isBossFight() && isAlive()
                && player.getX() >= room.getDouble("x0") && player.getX() < room.getDouble("x1")
                && player.getY() >= room.getDouble("y0") && player.getY() < room.getDouble("y1")
                && player.getZ() >= room.getDouble("z0") && player.getZ() < room.getDouble("z1");
    }

    private void tickGuardGauntlet(ServerLevel level) {
        if (entityData.get(DATA_GAUNTLET_ROOM).isEmpty()) {
            AABB area = getArenaBounds();
            CompoundTag room = new CompoundTag();
            room.putDouble("x0", area.minX);
            room.putDouble("y0", area.minY);
            room.putDouble("z0", area.minZ);
            room.putDouble("x1", area.maxX);
            room.putDouble("y1", area.maxY);
            room.putDouble("z1", area.maxZ);
            entityData.set(DATA_GAUNTLET_ROOM, room);
        }
        List<ValkyrieGuardEntity> guards = linkedGuards(level);
        int allSlots = (1 << ValkyrieGuardEntity.ARENA_GUARD_COUNT) - 1;
        boolean ready = this.defeatedGuardSlots == allSlots || this.areGuardChunksReady(level);
        if (ready && guards.isEmpty()) {
            this.gauntletState = GauntletState.GAUNTLET_CLEARED;
            entityData.set(DATA_GAUNTLET_ROOM, new CompoundTag());
            this.gauntletPairReleased = false;
            this.gauntletChallenger = null;
            this.openRoom();
            this.playSound(SoundEvents.BELL_BLOCK, 1.3F, 1.3F);
            this.announceGauntlet(level, Component.translatable("message.aether_reforged.valkyrie_gauntlet_cleared"));
            return;
        }
        LivingEntity challenger = hasAssignedOpponent() ? getTarget() : level.players().stream().filter(this::isGauntletParticipant)
                .filter(player -> player.getUUID().equals(this.gauntletChallenger)).findFirst().orElse(null);
        if (challenger == null) {
            challenger = guards.stream().filter(guard -> isGauntletPairEngaged(guard.guardPair()))
                    .filter(BossTargets::hasMobTarget).map(ValkyrieGuardEntity::getTarget)
                    .filter(target -> getArenaBounds().intersects(target.getBoundingBox())).findFirst().orElse(null);
        }
        if (challenger == null) {
            challenger = level.players().stream().filter(this::isGauntletParticipant).findFirst().orElse(null);
        }
        if (challenger == null) {
            if (++this.gauntletEmptyTicks >= GAUNTLET_PAUSE) {
                this.gauntletState = GauntletState.PRE_GAUNTLET;
                entityData.set(DATA_GAUNTLET_ROOM, new CompoundTag());
                this.gauntletPairReleased = false;
                this.gauntletChallenger = null;
                guards.forEach(ValkyrieGuardEntity::returnToPerch);
                this.openRoom();
            }
            return;
        }
        this.gauntletChallenger = challenger.getUUID();
        this.gauntletEmptyTicks = 0;
        if (!ready) {
            return;
        }
        if (this.gauntletPairReleased) {
            var wave = guards.stream().filter(guard -> guard.guardPair() == this.gauntletPair).toList();
            if (wave.isEmpty()) {
                this.gauntletPairReleased = false;
                this.gauntletPause = GAUNTLET_PAUSE;
            } else {
                for (ValkyrieGuardEntity guard : wave) {
                    guard.callDown(challenger);
                }
            }
            return;
        }
        if (this.gauntletPause > 0 && --this.gauntletPause > 0) {
            return;
        }
        this.gauntletPair = guards.stream().mapToInt(ValkyrieGuardEntity::guardPair).min().orElseThrow();
        this.gauntletPairReleased = true;
        this.playSound(SoundEvents.BELL_BLOCK, 1.5F, 0.7F + this.gauntletPair * 0.12F);
        this.announceGauntlet(level, Component.translatable("message.aether_reforged.valkyrie_gauntlet_wave", this.gauntletPair + 1));
        for (ValkyrieGuardEntity guard : guards) {
            if (guard.guardPair() == this.gauntletPair) {
                guard.callDown(challenger);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            tickClientAfterimages();
        }
    }

    private void tickClientAfterimages() {
        if (!this.isAlive() || this.flashStep != null) {
            this.afterimages.clear();
            return;
        }
        for (int i = this.afterimages.size() - 1; i >= 0; i--) {
            Afterimage next = this.afterimages.get(i).aged();
            if (next.age >= next.maxAge) {
                this.afterimages.remove(i);
            } else {
                this.afterimages.set(i, next);
            }
        }
        if (!this.isBossFight()) {
            return;
        }
        String actionId = this.getActiveActionId();
        BossAction.ActionStage stage = this.getActiveActionStage();
        if (stage == BossAction.ActionStage.ACTIVE) {
            if ("lance_charge".equals(actionId) || "twin_seraph_cross".equals(actionId)) {
                this.afterimages.add(new Afterimage(this.getX(), this.getY(), this.getZ(), this.yBodyRot, 0, 8));
            } else if ("spear_boomerang".equals(actionId) && this.getActiveActionTick() >= SPEAR_BOOMERANG_WINDUP + 1
                    && this.getActiveActionTick() <= SPEAR_BOOMERANG_WINDUP + 36) {
                this.afterimages.add(new Afterimage(this.getX(), this.getY(), this.getZ(), this.yBodyRot, 0, 7));
            } else if ("ascension_uppercut".equals(actionId) && !this.isUppercutWhiffed()
                    && this.getActiveActionTick() < ASCENSION_UPPERCUT_WINDUP + 18) {
                this.afterimages.add(new Afterimage(this.getX(), this.getY(), this.getZ(), this.yBodyRot, 0, 7));
            } else if ("aetherial_dive".equals(actionId) && this.getActiveActionTick() < AETHERIAL_DIVE_WINDUP + 6) {
                this.afterimages.add(new Afterimage(this.getX(), this.getY(), this.getZ(), this.yBodyRot, 0, 7));
            } else if ("honor_counter".equals(actionId) && this.getActiveActionTick() < 9) {
                this.afterimages.add(new Afterimage(this.getX(), this.getY(), this.getZ(), this.yBodyRot, 0, 6));
            }
        }
    }

    public float getDivePitch() {
        return this.entityData.get(DATA_DIVE_PITCH);
    }

    public List<Afterimage> getAfterimages() {
        return this.afterimages;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isDeadOrDying()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (!this.isBossFight()) {
            // Allow Mob Battle / other mods to awaken her immediately when another non-player mob attacks her!
            if (!this.entityData.get(DATA_THRONE) && source.getEntity() instanceof LivingEntity attacker
                    && !(attacker instanceof Player) && BossTargets.canHit(this, attacker)) {
                this.setTarget(attacker);
                this.startBossEncounter(null);
            } else {
                if (source.getEntity() instanceof Player p && !this.level().isClientSide()) {
                    p.displayClientMessage(Component.translatable("message.aether_reforged.valkyrie_interact_first"), true);
                }
                return false;
            }
        }
        if (this.actionController.isInTransition()) {
            return false;
        }

        // Reject out-of-range hits before they can trigger counters or drain posture.
        if (net.xuwu.aetherreforged.core.AetherReforgedConfig.QUEEN.rangeEnabled.get()) {
            Vec3 origin = source.getEntity() != null ? source.getEntity().position() : source.getSourcePosition();
            if (origin != null && position().distanceTo(origin) >= 1.5 * net.xuwu.aetherreforged.core.AetherReforgedConfig.QUEEN.range.get()) return false;
        }

        // Skill 6 (Honor Guard): Frontal & side hits trigger a devastating golden counterattack;
        // ONLY flanking from behind (dot < -0.25) breaks her guard!
        BossAction current = this.actionController.getCurrentAction();
        if (current != null && current.id().equals(ACTION_HONOR_GUARD.id())
                && this.actionController.getCurrentStage() == BossAction.ActionStage.ACTIVE) {
            Vec3 attackerPos = null;
            if (source.getEntity() != null) {
                attackerPos = source.getEntity().position();
            } else if (source.getDirectEntity() != null) {
                attackerPos = source.getDirectEntity().position();
            } else if (source.getSourcePosition() != null) {
                attackerPos = source.getSourcePosition();
            }

            boolean fromBehind = false;
            if (attackerPos != null) {
                Vec3 toAttacker = new Vec3(attackerPos.x - this.getX(), 0.0, attackerPos.z - this.getZ());
                if (toAttacker.lengthSqr() > 1.0e-5) {
                    toAttacker = toAttacker.normalize();
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                    fromBehind = toAttacker.dot(forward) < -0.25;
                }
            }

            if (fromBehind) {
                // Flanked from behind -> Guard shattered! Bypasses posture hit CD!
                this.playSound(SoundEvents.SHIELD_BREAK, 1.85F, 0.92F);
                this.playSound(SoundEvents.GLASS_BREAK, 1.35F, 1.25F);
                this.playSound(SoundEvents.BELL_BLOCK, 1.45F, 0.72F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 1.9, this.getZ(), 26, 0.7, 0.9, 0.7, 0.14);
                    sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.9, this.getZ(), 18, 0.5, 0.6, 0.5, 0.15);
                }
                this.postureRegenDelayTicks = AetherReforgedConfig.QUEEN_POSTURE.regenDelayTicks();
                boolean staggered = this.reduceSecondaryBar(
                        this.getSecondaryMax() * AetherReforgedConfig.QUEEN_POSTURE.mechanicChunkFraction());
                if (!staggered) {
                    this.actionController.cancelCurrentAction(125);
                }
                return super.hurt(source, protectedDamage(source, amount * 1.25F, net.xuwu.aetherreforged.core.AetherReforgedConfig.QUEEN));
            } else {
                // Frontal or side strike parried -> Trigger powerful golden counterattack!
                this.playSound(SoundEvents.SHIELD_BLOCK, 1.75F, 1.22F);
                this.playSound(SoundEvents.ANVIL_PLACE, 1.05F, 1.72F);
                this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 1.55F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(WHITE_SPARK, this.getX(), this.getY() + 1.9, this.getZ(), 20, 0.6, 0.8, 0.6, 0.12);
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.9, this.getZ(), 14, 0.5, 0.6, 0.5, 0.15);
                }
                if (attackerPos != null) {
                    snapFacing(attackerPos);
                }
                if (source.getEntity() instanceof LivingEntity attacker && this.distanceTo(attacker) < 5.0F) {
                    Vec3 push = attacker.position().subtract(this.position());
                    Vec3 flat = new Vec3(push.x, 0.0, push.z);
                    if (flat.lengthSqr() > 1.0e-4) {
                        flat = flat.normalize();
                        attacker.push(flat.x * 0.55, 0.18, flat.z * 0.55);
                        attacker.hurtMarked = true;
                    }
                }
                this.hitTargetsThisBeat.clear();
                this.actionController.putCooldown(ACTION_HONOR_GUARD.id(), ACTION_HONOR_GUARD.cooldownTicks());
                this.actionController.startAction(ACTION_HONOR_COUNTER);
                return false;
            }
        }

        // Posture bar depletion with 3-tier cooldown system:
        // 1) Post-stagger immunity CD (8s, bypassed during Excalibur windup so ult is always interruptible!)
        // 2) Per-hit internal CD (0.5s normal / 0.3s Excalibur) + single-hit cap + ignore fire/DOT spam
        // 3) Out-of-pressure regen delay reset (5s before passive posture regeneration begins)
        boolean chargingExcalibur = current != null && current.id().equals(ACTION_EXCALIBUR_ULT.id())
                && this.actionController.getCurrentStage() == BossAction.ActionStage.WINDUP;
        boolean whiffExposed = current != null && current.id().equals(ACTION_ASCENSION_UPPERCUT.id())
                && this.isUppercutWhiffed();
        float mult = this.isStaggered()
                ? AetherReforgedConfig.QUEEN_POSTURE.staggerDamageMultiplier()
                : (whiffExposed ? 1.15F : 1.0F);
        amount = protectedDamage(source, amount * mult, AetherReforgedConfig.QUEEN);
        if (amount <= 0) return false;
        boolean isPassiveDot = source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.WITCH_RESISTANT_TO);
        if (!this.isStaggered() && !isPassiveDot) {
            boolean canDrain = (chargingExcalibur || this.postureBreakImmunityTicks <= 0)
                    && this.postureHitCooldownTicks <= 0;
            if (canDrain) {
                float factor = chargingExcalibur ? 1.30F : (whiffExposed ? 0.95F : 0.65F);
                float cap = chargingExcalibur
                        ? AetherReforgedConfig.QUEEN_POSTURE.excaliburHitCap()
                        : AetherReforgedConfig.QUEEN_POSTURE.normalHitCap();
                float drain = Math.min(cap, amount * factor);
                if (drain > 0.0F) {
                    this.postureHitCooldownTicks = chargingExcalibur
                            ? AetherReforgedConfig.QUEEN_POSTURE.excaliburHitCooldownTicks()
                            : AetherReforgedConfig.QUEEN_POSTURE.normalHitCooldownTicks();
                    this.postureRegenDelayTicks = AetherReforgedConfig.QUEEN_POSTURE.regenDelayTicks();
                    this.reduceSecondaryBar(drain);
                }
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide() && this.isAlive() && !this.isBossFight()
                && this.entityData.get(DATA_THRONE) && this.getDungeon() != null) {
            return;
        }
        super.aiStep();
    }

    @Override
    protected void serverBossTick() {
        if (this.isDeadOrDying()) {
            return;
        }
        if (hoveringOverGap) {
            this.setNoGravity(false);
            hoveringOverGap = false;
        }
        // An assigned mob challenger follows the dungeon's normal guard waves, even with no players inside.
        if (!isBossFight() && hasAssignedOpponent() && entityData.get(DATA_THRONE) && getDungeon() != null) {
            if (gauntletState == GauntletState.PRE_GAUNTLET) {
                gauntletState = GauntletState.GAUNTLET_ACTIVE;
                gauntletChallenger = getTarget().getUUID();
                gauntletPairReleased = false;
                gauntletPause = gauntletEmptyTicks = 0;
                closeRoom();
            } else if (gauntletState == GauntletState.GAUNTLET_CLEARED) {
                startBossEncounter(null);
            }
        }
        super.serverBossTick();
        if (!this.isBossFight()) {
            if (this.entityData.get(DATA_THRONE) && this.getDungeon() != null) {
                Vec3 seat = throneSeat(this.getDungeon().originCoordinates());
                if (!this.getNavigation().isDone()) {
                    this.getNavigation().stop();
                }
                if (this.getDeltaMovement().lengthSqr() > 0.0) {
                    this.setDeltaMovement(Vec3.ZERO);
                }
                if (!this.isNoGravity()) {
                    this.setNoGravity(true);
                }
                if (!hasAssignedOpponent() && getTarget() != null) this.setTarget(null);
                if (this.position().distanceToSqr(seat) > 1.0E-4) {
                    this.setPos(seat.x, seat.y, seat.z);
                }
                this.setYRot(this.throneYaw);
                this.yBodyRot = this.throneYaw;
                this.yHeadRot = this.throneYaw;
                if (this.gauntletState == GauntletState.GAUNTLET_ACTIVE && this.level() instanceof ServerLevel level) {
                    this.tickGuardGauntlet(level);
                }
                return;
            }
            // Standalone Queens can still be assigned combat targets by other mods.
            if (hasAssignedOpponent()) {
                this.startBossEncounter(null);
            } else {
                this.setNoGravity(false);
                this.diveWaveActive = false;
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                return;
            }
        }
        int rise = this.entityData.get(DATA_THRONE_RISE);
        if (rise > 0) {
            this.entityData.set(DATA_THRONE_RISE, rise - 1);
            if (rise == 1) {
                this.setNoGravity(false);
            }
            return;
        }
        LivingEntity target = acquireTarget();
        if (target == null) {
            clearFlashStep();
            this.hoveringOverGap = getPhase() >= 2 && !hasLandingSurface(getY());
            this.setNoGravity(hoveringOverGap);
            if (hoveringOverGap) {
                this.setDeltaMovement(Vec3.ZERO);
                this.resetFallDistance();
            }
            this.diveWaveActive = false;
            return;
        }

        if (this.postureHitCooldownTicks > 0) {
            this.postureHitCooldownTicks--;
        }
        if (this.postureBreakImmunityTicks > 0) {
            this.postureBreakImmunityTicks--;
        }
        if (!this.isStaggered()) {
            if (this.postureRegenDelayTicks > 0) {
                this.postureRegenDelayTicks--;
            } else if (this.getSecondaryValue() < this.getSecondaryMax()) {
                float regen = AetherReforgedConfig.QUEEN_POSTURE.regenPerTick();
                if (regen > 0.0F) {
                    this.setSecondaryValue(Math.min(this.getSecondaryMax(), this.getSecondaryValue() + regen));
                }
            }
        }

        if (this.level() instanceof ServerLevel server && tickFlashStep(server, target)) {
            return;
        }

        // Keep ticking expanding 3D earthquake block-wave hitbox synchronized with BlockShockwaveRenderer
        if (this.diveWaveActive && this.level() instanceof ServerLevel) {
            this.diveWaveAge++;
            double crestRadius = 1.5 + 0.68 * this.diveWaveAge;
            if (crestRadius > 12.2) {
                this.diveWaveActive = false;
            } else {
                for (LivingEntity victim : getHostileTargets()) {
                    if (!this.hitTargetsThisBeat.contains(victim.getId())
                            && CombatGeometry.isInsideShockwaveRing(this.diveWaveOrigin, victim.position(), crestRadius, 1.35, 1.15)) {
                        this.hitTargetsThisBeat.add(victim.getId());
                        victim.hurt(this.damageSources().mobAttack(this), scaledDamage(9.0F));
                        victim.push(0.0, 0.40, 0.0);
                        victim.hurtMarked = true;
                    }
                }
            }
        }

        if (!this.actionController.isBusy()) {
            this.setNoGravity(false);
            if (this.pendingExcaliburCast) {
                launchExcaliburUltimate();
            } else {
                double dist = this.distanceTo(target);
                facePositionSmooth(target.position(), 14.0F);
                Vec3 toTarget = target.position().subtract(this.position());
                Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
                if (horiz.lengthSqr() > 0.01) {
                    Vec3 dir = horiz.normalize();
                    if (dist > 5.2) {
                        Vec3 step = dir.scale(0.30);
                        this.setDeltaMovement(step.x, this.getDeltaMovement().y, step.z);
                    } else if (dist < 2.6) {
                        Vec3 back = dir.scale(-0.18);
                        this.setDeltaMovement(back.x, this.getDeltaMovement().y, back.z);
                    } else {
                        double strafeSign = ((this.tickCount / 60) % 2 == 0) ? 1.0 : -1.0;
                        Vec3 tangent = new Vec3(-dir.z * strafeSign, 0.0, dir.x * strafeSign).scale(0.16);
                        this.setDeltaMovement(tangent.x, this.getDeltaMovement().y, tangent.z);
                    }
                }
                // Below 50% HP (Phase II): solo lance_charge is completely replaced by Twin Seraph Cross-Slash!
                if (this.getPhase() >= 2 || this.getHealth() <= this.getMaxHealth() * 0.50F) {
                    this.actionController.putCooldown(ACTION_LANCE_CHARGE.id(), 40);
                }
                BossAction next = this.actionController.selectNextAction(this.getPhase(), dist, this.combatRandom);
                if (next != null) {
                    this.hitTargetsThisBeat.clear();
                    this.actionController.startAction(next);
                }
            }
        }

        BossAction motion = this.actionController.getCurrentAction();
        BossAction.ActionStage stage = this.actionController.getCurrentStage();
        int motionTick = this.actionController.getActionTick();
        this.tickTarget = target;
        try {
            this.actionController.tick(this.combatCallbacks);
        } finally {
            this.tickTarget = null;
        }
        // Yield only during the actual plunge or a connected uppercut. A miss still needs support.
        boolean diving = motion == ACTION_AETHERIAL_DIVE && motionTick < AETHERIAL_DIVE_WINDUP + 6;
        boolean launching = motion == ACTION_ASCENSION_UPPERCUT && stage == BossAction.ActionStage.ACTIVE
                && uppercutConnected && motionTick < ASCENSION_UPPERCUT_WINDUP + 17;
        if (getPhase() >= 2 && !diving && !launching && !hasLandingSurface(target.getY())) {
            hoveringOverGap = true;
            this.setNoGravity(true);
            this.resetFallDistance();
            Vec3 velocity = getDeltaMovement();
            double dy = CombatGeometry.lowHoverVelocity(getY(), target.getY());
            this.setDeltaMovement(velocity.x, dy, velocity.z);
        }
    }

    private boolean hasLandingSurface(double targetY) {
        // Probe the footprint, not a single block. A distant lower island is not a usable landing.
        AABB feet = getBoundingBox().deflate(0.06, 0, 0.06);
        double bottom = Math.max(getY() - 9.0, Math.min(getY() - 0.5, targetY - 1.25));
        AABB below = new AABB(feet.minX, bottom, feet.minZ, feet.maxX, feet.minY, feet.maxZ);
        return level().getBlockCollisions(this, below).iterator().hasNext();
    }

    private boolean tickFlashStep(ServerLevel level, LivingEntity target) {
        BossAction action = this.actionController.getCurrentAction();
        if (this.pendingExcaliburCast || this.actionController.isStaggered() || this.actionController.isInTransition()
                || (action != null && (!action.interruptible() || action == ACTION_EXCALIBUR_ULT
                || action == ACTION_CROSS_SANCTUM))) {
            clearFlashStep();
            return false;
        }

        if (this.flashStep != null) {
            FlashStep step = this.flashStep;
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (step.arrival() != null) {
                if (this.getFlashStepAge(0.0F) >= FLASH_ARRIVAL_TICKS) {
                    clearFlashStep();
                    return false;
                }
            } else if (this.getFlashStepAge(0.0F) >= FLASH_DEPARTURE_TICKS) {
                Vec3 destination = null;
                if (this.plannedFlashDest != null
                        && this.plannedFlashDest.distanceToSqr(target.position()) <= 100.0
                        && isSafeFlashStepDestination(level, this.plannedFlashDest, target, this.plannedFlashNeedsFloor, null)) {
                    destination = this.plannedFlashDest;
                } else {
                    destination = findFlashStepDestination(level, target);
                }
                this.plannedFlashDest = null;
                if (destination == null) {
                    clearFlashStep();
                    return false;
                }
                this.setNoGravity(false);
                this.teleportTo(destination.x, destination.y, destination.z);
                this.snapFacing(target.position());
                this.setXRot(0.0F);
                this.setOldPosAndRot();
                this.yBodyRotO = this.yBodyRot;
                this.yHeadRotO = this.yHeadRot;
                this.resetFallDistance();
                boolean grounded = level.getBlockCollisions(this,
                        getBoundingBox().deflate(0.03, 0, 0.03).move(0, -0.01, 0)).iterator().hasNext();
                this.setOnGround(grounded);
                this.setNoGravity(!grounded);
                setFlashStep(new FlashStep(step.departure(), step.departureYaw(), destination, this.yBodyRot));
                emitFlash(level, step.departure(), true);
                emitFlash(level, destination, true);
            }
            return true;
        }

        double distance = this.distanceTo(target);
        if (this.pursuitTargetId != target.getId()) {
            this.pursuitTargetId = target.getId();
            this.blockedPursuitTicks = 0;
            this.lastPursuitDistance = Double.POSITIVE_INFINITY;
        }
        boolean obstructed = distance > 2.8 && !this.getSensing().hasLineOfSight(target);
        boolean stalled = distance > 5.2 && !this.actionController.isBusy()
                && (this.horizontalCollision || this.lastPursuitDistance - distance < 0.065);
        this.lastPursuitDistance = distance;
        if (obstructed || stalled) {
            this.blockedPursuitTicks = Math.min(FLASH_STUCK_TICKS, this.blockedPursuitTicks + 1);
        } else if (!this.actionController.isBusy() || distance <= 5.2) {
            this.blockedPursuitTicks = 0;
        }
        if (this.tickCount < this.nextFlashStepTick
                || (distance <= FLASH_LONG_RANGE && this.blockedPursuitTicks < FLASH_STUCK_TICKS)) {
            return false;
        }
        Vec3 planned = findFlashStepDestination(level, target);
        if (planned == null) {
            this.nextFlashStepTick = this.tickCount + 20;
            return false;
        }
        this.plannedFlashDest = planned;

        this.nextFlashStepTick = this.tickCount + FLASH_COOLDOWN_TICKS;
        this.actionController.cancelCurrentAction(0);
        this.syncActionStateToClients();
        this.diveWaveActive = false;
        this.setLanceThrown(false);
        this.setUppercutWhiffed(false);
        if (this.activeBoomerangLanceUuid != null) {
            if (level.getEntity(this.activeBoomerangLanceUuid) instanceof ValkyrieBoomerangLanceEntity lance) {
                lance.discard();
            }
            this.activeBoomerangLanceUuid = null;
        }
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        setFlashStep(new FlashStep(this.position(), this.yBodyRot, null, 0.0F));
        emitFlash(level, this.position(), false);
        return true;
    }

    private void clearFlashStep() {
        if (this.flashStep != null) {
            this.setNoGravity(false);
            setFlashStep(null);
        }
        this.plannedFlashDest = null;
        this.blockedPursuitTicks = 0;
        this.pursuitTargetId = -1;
        this.lastPursuitDistance = Double.POSITIVE_INFINITY;
    }

    @Nullable
    private Vec3 findFlashStepDestination(ServerLevel level, LivingEntity target) {
        double angle = Math.atan2(this.getZ() - target.getZ(), this.getX() - target.getX()) + Math.PI / 4.0;
        int targetY = target.getBlockY();
        boolean phase2 = getPhase() >= 2;
        int minFloor = phase2 ? targetY - 1 : targetY - 4;
        double maxRadius = FLASH_SEARCH_RADII[FLASH_SEARCH_RADII.length - 1];
        AABB searchArea = target.getBoundingBox().inflate(maxRadius + 2.0, 8.0, maxRadius + 2.0);
        List<LivingEntity> blockers = level.getEntitiesOfClass(LivingEntity.class, searchArea,
                entity -> entity != this && entity.isAlive() && !entity.isSpectator());
        AABB arena = (this.getDungeon() != null && !pursuingOutsideRoom()) ? this.getArenaBounds() : null;
        double halfW = this.getBbWidth() * 0.5;
        double bbH = this.getBbHeight();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        Vec3 airFallback = null;
        for (double radius : FLASH_SEARCH_RADII) {
            for (int sector = 0; sector < 16; sector++) {
                double theta = angle + sector * Mth.TWO_PI / 16.0;
                double x = target.getX() + Math.cos(theta) * radius;
                double z = target.getZ() + Math.sin(theta) * radius;
                if (arena != null && (x - halfW < arena.minX || x + halfW > arena.maxX
                        || z - halfW < arena.minZ || z + halfW > arena.maxZ)) {
                    continue;
                }
                int bx = Mth.floor(x);
                int bz = Mth.floor(z);
                if (!level.hasChunk(bx >> 4, bz >> 4)) {
                    continue;
                }
                for (int y = targetY + 3; y >= minFloor; y--) {
                    if (arena != null && (y < arena.minY || y + bbH > arena.maxY)) continue;
                    probe.set(bx, y - 1, bz);
                    BlockState under = level.getBlockState(probe);
                    if (!under.isFaceSturdy(level, probe, Direction.UP) || !under.getFluidState().isEmpty()) continue;
                    probe.set(bx, y, bz);
                    if (level.getBlockState(probe).blocksMotion()) continue;
                    Vec3 feet = new Vec3(x, y, z);
                    if (isSafeFlashStepDestination(level, feet, target, true, blockers)) {
                        this.plannedFlashNeedsFloor = true;
                        return feet;
                    }
                }
                if (phase2 && airFallback == null) {
                    Vec3 hover = new Vec3(x, target.getY() + CombatGeometry.LOW_HOVER_HEIGHT, z);
                    if (isSafeFlashStepDestination(level, hover, target, false, blockers)) {
                        airFallback = hover;
                    }
                }
            }
        }
        if (airFallback != null) {
            this.plannedFlashNeedsFloor = false;
        }
        return airFallback;
    }

    private boolean isSafeFlashStepDestination(ServerLevel level, Vec3 feet, LivingEntity target, boolean needsFloor,
                                               @Nullable List<LivingEntity> blockers) {
        AABB body = this.getBoundingBox().move(feet.subtract(this.position()));
        if (this.getDungeon() != null && !pursuingOutsideRoom()) {
            AABB arena = this.getArenaBounds();
            if (body.minX < arena.minX || body.maxX > arena.maxX || body.minY < arena.minY
                    || body.maxY > arena.maxY || body.minZ < arena.minZ || body.maxZ > arena.maxZ) {
                return false;
            }
        }
        BlockPos floorMin = BlockPos.containing(body.minX + 0.03, feet.y - 0.01, body.minZ + 0.03);
        BlockPos floorMax = BlockPos.containing(body.maxX - 0.03, feet.y - 0.01, body.maxZ - 0.03);
        if (!level.getWorldBorder().isWithinBounds(body) || level.isOutsideBuildHeight(floorMin)
                || !level.hasChunksAt(floorMin, BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            return false;
        }
        if (needsFloor) {
            for (BlockPos floor : BlockPos.betweenClosed(floorMin, floorMax)) {
                BlockState state = level.getBlockState(floor);
                if (!state.isFaceSturdy(level, floor, Direction.UP) || !state.getFluidState().isEmpty()) {
                    return false;
                }
            }
        }
        if (blockers != null) {
            for (LivingEntity entity : blockers) {
                if (entity.getBoundingBox().intersects(body)) {
                    return false;
                }
            }
        } else if (!level.getEntitiesOfClass(LivingEntity.class, body, entity ->
                entity != this && entity.isAlive() && !entity.isSpectator()).isEmpty()) {
            return false;
        }
        if (!level.noCollision(this, body) || level.containsAnyLiquid(body)) {
            return false;
        }
        Vec3 eyes = feet.add(0, this.getEyeHeight(), 0);
        if (level.clip(new ClipContext(eyes, target.getEyePosition(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
            return false;
        }
        if (needsFloor) {
            for (BlockPos floor : BlockPos.betweenClosed(floorMin, floorMax)) {
                if (WalkNodeEvaluator.getBlockPathTypeStatic(level(), floor.above().mutable()) != BlockPathTypes.WALKABLE) {
                    return false;
                }
            }
        }
        return true;
    }

    private void emitFlash(ServerLevel level, Vec3 pos, boolean burst) {
        double y = pos.y + 1.65;
        level.sendParticles(WHITE_SPARK, pos.x, y, pos.z, burst ? 22 : 9, 0.26, 0.68, 0.26, 0.10);
        level.sendParticles(GOLD_SPARK, pos.x, y, pos.z, burst ? 24 : 11, 0.55, 0.8, 0.55, 0.12);
        if (burst) {
            level.sendParticles(ParticleTypes.FLASH, pos.x, y, pos.z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.END_ROD, pos.x, y, pos.z, 12, 0.35, 0.55, 0.35, 0.16);
        }
        level.playSound(null, pos.x, y, pos.z, SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(),
                burst ? 0.85F : 0.45F, burst ? 1.45F : 1.85F);
    }

    private void handleWindup(BossAction action, int stageTick, LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        switch (action.id()) {
            case "lance_charge" -> {
                this.setNoGravity(false);
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                // Track target cleanly up until tick 18 so player can dodge the locked thrust vector!
                if (stageTick < 18) {
                    facePositionSmooth(target.position(), 26.0F);
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    this.chargeDirection = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                }
                if (stageTick == 0) {
                    this.playSound(AetherSoundEvents.ITEM_ARMOR_EQUIP_VALKYRIE.get(), 1.4F, 1.15F);
                    this.playSound(SoundEvents.BEACON_ACTIVATE, 1.15F, 1.62F);
                    this.playSound(SoundEvents.TRIDENT_RETURN, 1.1F, 1.35F);
                } else if (stageTick == 10) {
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 1.65F);
                } else if (stageTick == 18) {
                    this.playSound(SoundEvents.TRIDENT_RETURN, 1.55F, 1.88F);
                    this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.35F, 1.92F);
                }
            }
            case "excalibur_ult" -> {
                // Grand 7.0s (140t) charge: floats aloft while smoothly turning to track target!
                this.setNoGravity(true);
                facePositionSmooth(target.position(), 14.0F);
                double floorY = getArenaFloorY(target);
                double desiredY = floorY + 1.85;
                double dy = Mth.clamp((desiredY - this.getY()) * 0.18, -0.22, 0.28);
                this.setDeltaMovement(0.0, dy, 0.0);
                playExcaliburChargeAccents(stageTick);
                if (stageTick == EXCALIBUR_BEAM_START_TICK) {
                    this.lastExcaliburClearProgress = -1.0F;
                }
                if (stageTick >= EXCALIBUR_BEAM_START_TICK && stageTick % 4 == 0) {
                    float bp = Mth.clamp((stageTick - EXCALIBUR_BEAM_START_TICK) / (float) (EXCALIBUR_WINDUP - EXCALIBUR_BEAM_START_TICK), 0.0F, 1.0F);
                    // Progressively vaporize breakable blocks touched by the colossal growing Excalibur pillar (zero drops!)
                    destroyExcaliburPillarBlocks(sl, bp);
                    double r = 2.0 + bp * 3.8;
                    double a = stageTick * 0.28;
                    sl.sendParticles(GOLD_SPARK,
                            this.getX() + Math.cos(a) * r,
                            this.getY() + 0.6 + (stageTick % 12) * 0.45,
                            this.getZ() + Math.sin(a) * r,
                            2, 0.2, 0.3, 0.2, 0.03);
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 4.4, this.getZ(),
                            3, 0.5 + bp * 1.4, 2.4, 0.5 + bp * 1.4, 0.05);
                } else if (stageTick == EXCALIBUR_WINDUP - 1) {
                    destroyExcaliburPillarBlocks(sl, 1.0F);
                }
            }
            case "aetherial_dive" -> {
                // NO warning circle! Leap aloft, hover longer (16t = 0.8s), lock onto player's foot position at tick 18, then plunge!
                this.setNoGravity(true);
                if (stageTick < 14) {
                    facePositionSmooth(target.position(), 24.0F);
                    double desiredY = getArenaFloorY(target) + 6.5;
                    double dy = Mth.clamp((desiredY - this.getY()) * 0.28, 0.0, 0.58);
                    this.setDeltaMovement(0.0, dy, 0.0);
                    if (stageTick == 0) {
                        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.55F, 1.35F);
                        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 1.15F);
                    }
                } else {
                    this.setDeltaMovement(Vec3.ZERO);
                    if (stageTick == 14) {
                        this.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.25F, 1.55F);
                    }
                    if (stageTick < 18) {
                        facePositionSmooth(target.position(), 22.0F);
                    } else if (stageTick == 18) {
                        double groundY = findFloorYBelow(target.position());
                        this.diveTargetPos = clampInsideArena(new Vec3(target.getX(), groundY, target.getZ()));
                        Vec3 drop = this.diveTargetPos.subtract(position());
                        float pitch = (float) Math.toDegrees(Math.atan2(-drop.y, drop.horizontalDistance()));
                        this.entityData.set(DATA_DIVE_PITCH, Mth.clamp(pitch, 8.0F, 80.0F));
                        snapFacing(this.diveTargetPos);
                        this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.65F, 1.25F);
                        this.playSound(SoundEvents.BELL_BLOCK, 1.3F, 1.75F);
                    }
                    if (stageTick % 2 == 0) {
                        sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.6, this.getZ(),
                                4, 0.45, 0.45, 0.45, 0.05);
                    }
                }
            }
            case "lance_combo" -> {
                facePosition(target.position());
                if (stageTick == 0) {
                    this.playSound(AetherSoundEvents.ITEM_ARMOR_EQUIP_VALKYRIE.get(), 1.15F, 1.25F);
                    this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.15F, 1.40F);
                }
            }
            case "thunder_orbs" -> {
                facePosition(target.position());
                this.setNoGravity(true);
                this.setDeltaMovement(0.0, stageTick < 10 ? 0.12 : 0.0, 0.0);
                if (stageTick == 0) {
                    this.playSound(SoundEvents.TRIDENT_THUNDER, 1.15F, 1.60F);
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 1.45F);
                }
            }
            case "honor_guard" -> {
                facePosition(target.position());
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                if (stageTick == 0) {
                    this.playSound(AetherSoundEvents.ITEM_ARMOR_EQUIP_VALKYRIE.get(), 1.55F, 1.05F);
                    this.playSound(SoundEvents.BELL_BLOCK, 1.45F, 1.45F);
                }
            }
            case "honor_counter" -> {
                facePosition(target.position());
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
            }
            case "wing_barrage" -> {
                this.setNoGravity(true);
                // Slowly rotate facing to track target smoothly during aerial spread-wing setup!
                facePositionSmooth(target.position(), 4.5F);
                double desiredY = getArenaFloorY(target) + 3.0;
                double dy = Mth.clamp((desiredY - this.getY()) * 0.22, -0.2, 0.34);
                this.setDeltaMovement(0.0, dy, 0.0);
                if (stageTick == 0) {
                    this.featherScatterCooldown = 0;
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.65F, 1.18F);
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.25F, 1.35F);
                }
                if (stageTick % 3 == 0) {
                    sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 2.4, this.getZ(),
                            6, 1.3, 0.6, 1.3, 0.05);
                }
            }
            case "spear_boomerang" -> {
                // Vault back aloft while coiling right shoulder for Olympic javelin lance throw!
                this.setNoGravity(true);
                facePositionSmooth(target.position(), 24.0F);
                double floorY = getArenaFloorY(target);
                double desiredY = floorY + 3.2;
                double dy = Mth.clamp((desiredY - this.getY()) * 0.24, -0.18, 0.42);
                Vec3 away = this.position().subtract(target.position());
                Vec3 backHoriz = new Vec3(away.x, 0.0, away.z);
                if (stageTick < 8 && backHoriz.lengthSqr() > 0.01) {
                    Vec3 step = backHoriz.normalize().scale(0.32);
                    Vec3 clamped = clampInsideArena(new Vec3(this.getX() + step.x, this.getY(), this.getZ() + step.z));
                    this.setDeltaMovement(clamped.x - this.getX(), dy, clamped.z - this.getZ());
                } else {
                    this.setDeltaMovement(0.0, dy, 0.0);
                }
                if (stageTick == 0) {
                    this.setLanceThrown(false);
                    this.activeBoomerangLanceUuid = null;
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5F, 1.25F);
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.35F, 1.20F);
                } else if (stageTick == 14) {
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.45F, 1.75F);
                    this.playSound(SoundEvents.TRIDENT_RETURN, 1.3F, 1.65F);
                }
                if (stageTick % 3 == 0) {
                    sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 2.8, this.getZ(), 5, 0.45, 0.45, 0.45, 0.04);
                }
            }
            case "ascension_uppercut" -> {
                // Razor-sharp 0.7s low crouch glint warning right before rising dragon uppercut!
                this.setNoGravity(false);
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                facePositionSmooth(target.position(), 28.0F);
                if (stageTick == 0) {
                    this.uppercutConnected = false;
                    this.uppercutVictimUuid = null;
                    this.setUppercutWhiffed(false);
                    this.playSound(AetherSoundEvents.ITEM_ARMOR_EQUIP_VALKYRIE.get(), 1.45F, 1.15F);
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 1.72F);
                } else if (stageTick == 10) {
                    this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.45F, 1.95F);
                    sl.sendParticles(WHITE_SPARK, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.5, 0.35, 0.5, 0.08);
                }
            }
            case "cross_sanctum" -> {
                // Regal hover & vertical lance-butt tap onto sacred ground!
                this.setNoGravity(true);
                facePositionSmooth(target.position(), 12.0F);
                double floorY = findFloorYBelow(this.position());
                double desiredY = floorY + 1.5;
                double dy = Mth.clamp((desiredY - this.getY()) * 0.22, -0.2, 0.26);
                this.setDeltaMovement(0.0, dy, 0.0);
                if (stageTick == 0) {
                    this.playSound(SoundEvents.BELL_RESONATE, 1.9F, 1.35F);
                    this.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, 1.25F);
                } else if (stageTick == 15) {
                    this.playSound(SoundEvents.ANVIL_PLACE, 1.35F, 1.65F);
                    sl.sendParticles(GOLD_SPARK, this.getX(), floorY + 0.2, this.getZ(), 24, 1.2, 0.2, 1.2, 0.08);
                }
            }
            case "twin_seraph_cross" -> {
                // Position Queen + Golden Seraph Mirage Clone immediately at tick 0 with IDENTICAL Phase 1 lance_charge timing, animation & VFX!
                this.setNoGravity(false);
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                if (stageTick == 0) {
                    double baseAngle = this.combatRandom.nextDouble() * Math.PI * 2.0;
                    double crossY = findFloorYBelow(target.position());
                    this.twinCrossPoint = new Vec3(target.getX(), crossY, target.getZ());

                    double radius = 9.0;
                    Vec3 queenDest = clampInsideArena(new Vec3(
                            this.twinCrossPoint.x + Math.cos(baseAngle) * radius,
                            crossY,
                            this.twinCrossPoint.z + Math.sin(baseAngle) * radius));
                    double queenFloor = findFloorYBelow(queenDest.add(0.0, 2.5, 0.0));
                    if (queenFloor < crossY - 1.25 || queenFloor == queenDest.y + 2.5) {
                        queenFloor = crossY + CombatGeometry.LOW_HOVER_HEIGHT;
                    }
                    this.setPos(queenDest.x, queenFloor, queenDest.z);
                    snapFacing(this.twinCrossPoint);
                    this.yRotO = this.getYRot();
                    this.yBodyRotO = this.yBodyRot;
                    this.yHeadRotO = this.yHeadRot;

                    double cloneAngle = baseAngle + (this.combatRandom.nextBoolean() ? Math.PI * 0.5 : -Math.PI * 0.5);
                    Vec3 cloneDest = clampInsideArena(new Vec3(
                            this.twinCrossPoint.x + Math.cos(cloneAngle) * radius,
                            crossY,
                            this.twinCrossPoint.z + Math.sin(cloneAngle) * radius));
                    double cloneFloor = findFloorYBelow(cloneDest.add(0.0, 2.5, 0.0));

                    ValkyrieSeraphCloneEntity clone = new ValkyrieSeraphCloneEntity(
                            sl, this, target,
                            new Vec3(cloneDest.x, cloneFloor, cloneDest.z),
                            this.twinCrossPoint, scaledDamage(11.0F), TWIN_SERAPH_WINDUP);
                    sl.addFreshEntity(clone);

                    this.playSound(AetherSoundEvents.ITEM_ARMOR_EQUIP_VALKYRIE.get(), 1.4F, 1.15F);
                    this.playSound(SoundEvents.BEACON_ACTIVATE, 1.15F, 1.62F);
                    this.playSound(SoundEvents.TRIDENT_RETURN, 1.1F, 1.35F);
                } else if (stageTick == 10) {
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 1.65F);
                } else if (stageTick == 18) {
                    this.playSound(SoundEvents.TRIDENT_RETURN, 1.55F, 1.88F);
                    this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.35F, 1.92F);
                }
                if (stageTick < 18) {
                    this.twinCrossPoint = target.position();
                    facePositionSmooth(this.twinCrossPoint, 26.0F);
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    this.chargeDirection = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                }
            }
            default -> {}
        }
    }

    private void playExcaliburChargeAccents(int stageTick) {
        int beamTick = stageTick - EXCALIBUR_BEAM_START_TICK;
        if (stageTick == 0) {
            this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.55F, 1.05F);
            this.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.65F, 0.78F);
        } else if (beamTick == 0) {
            this.playSound(SoundEvents.BEACON_ACTIVATE, 2.2F, 0.72F);
            this.playSound(SoundEvents.BELL_RESONATE, 1.65F, 0.85F);
        } else if (beamTick >= 12 && (beamTick - 12) % 24 == 0) {
            float progress = beamTick / (float) (EXCALIBUR_WINDUP - EXCALIBUR_BEAM_START_TICK);
            this.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE,
                    Mth.lerp(progress, 1.25F, 1.9F), Mth.lerp(progress, 0.80F, 1.62F));
        } else if (stageTick == EXCALIBUR_WINDUP - 34) {
            this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2.35F, 1.12F);
        } else if (stageTick == EXCALIBUR_WINDUP - 6) {
            this.playSound(SoundEvents.BEACON_POWER_SELECT, 2.2F, 1.58F);
        }
    }

    private void handleActive(BossAction action, int stageTick, LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        switch (action.id()) {
            case "lance_charge" -> {
                this.setNoGravity(false);
                if (stageTick == 0) {
                    this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.75F, 1.32F);
                    this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 1.15F);
                    this.playSound(AetherSoundEvents.ITEM_LIGHTNING_KNIFE_SHOOT.get(), 1.35F, 1.25F);
                }
                double speed = stageTick < 8 ? 1.65 : (1.65 * (1.0 - (stageTick - 7) / 5.0));
                Vec3 candidate = this.position().add(this.chargeDirection.scale(speed));
                Vec3 clamped = clampInsideArena(new Vec3(candidate.x, this.getY(), candidate.z));
                this.setDeltaMovement(clamped.x - this.getX(), this.getDeltaMovement().y, clamped.z - this.getZ());

                if (stageTick % 2 == 0) {
                    sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.4, 0.5, 0.4, 0.06);
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX() + this.chargeDirection.x * 1.6,
                            this.getY() + 1.55, this.getZ() + this.chargeDirection.z * 1.6, 4, 0.25, 0.25, 0.25, 0.05);
                }

                double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                for (LivingEntity victim : getHostileTargets()) {
                    if (!this.hitTargetsThisBeat.contains(victim.getId())
                            && CombatGeometry.isInsideObb(this.position(), yaw, victim.position(), 4.8, 1.45, -1.0, 2.7)) {
                        this.hitTargetsThisBeat.add(victim.getId());
                        victim.hurt(this.damageSources().mobAttack(this), scaledDamage(12.5F));
                        victim.push(this.chargeDirection.x * 1.15, 0.35, this.chargeDirection.z * 1.15);
                        victim.hurtMarked = true;
                        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.4F, 1.15F);
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.1, victim.getZ(), 2, 0.1, 0.1, 0.1, 0.0);
                    }
                }
            }
            case "excalibur_ult" -> {
                this.setNoGravity(true);
                this.setDeltaMovement(Vec3.ZERO);
                if (stageTick == 0) {
                    this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 2.0F, 0.85F);
                    this.playSound(SoundEvents.ANVIL_LAND, 1.85F, 0.85F);
                }
                if (stageTick == ExcaliburGeometry.IMPACT_TICK) {
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                    double floorY = hasLandingSurface(target.getY()) ? findFloorYBelow(position()) : target.getY();
                    Vec3 groundOrigin = new Vec3(this.getX(), floorY, this.getZ());

                    // Vaporize breakable blocks cleaved by the downward Excalibur curtain (zero drops!)
                    destroyExcaliburCleaveBlocks(sl, groundOrigin, fwd);

                    if (!this.isSilent()) {
                        sl.playSound(null, groundOrigin.x, groundOrigin.y, groundOrigin.z,
                                ModRegistries.QUEEN_IMPACT.get(), this.getSoundSource(), 3.8F, 1.0F);
                        sl.playSound(null, groundOrigin.x, groundOrigin.y, groundOrigin.z,
                                SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 1.15F, 0.73F);
                        sl.playSound(null, groundOrigin.x, groundOrigin.y, groundOrigin.z,
                                SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.3F, 0.71F);
                    }

                    ModNetworking.broadcastExcaliburSlash(sl, groundOrigin, fwd, ExcaliburGeometry.REACH, 34);
                    ModNetworking.broadcastBlockShockwave(sl, groundOrigin, 2.0, 18.0, 0.85, 1.35, 24, 0xFFFFE85C);
                    ModNetworking.broadcastCameraShake(sl, groundOrigin, 1.85F, 26);

                    sl.sendParticles(WHITE_SPARK, groundOrigin.x, groundOrigin.y + 1.5, groundOrigin.z, 24, 4.0, 2.5, 4.0, 0.25);
                    sl.sendParticles(ParticleTypes.END_ROD, groundOrigin.x, groundOrigin.y + 2.0, groundOrigin.z, 18, 5.5, 3.0, 5.5, 0.22);

                    // The arena-wide shockwave has a credited attacker and no directional source for shields.
                    DamageSource excalibur = new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(EXCALIBUR_DAMAGE), null, this);
                    for (LivingEntity victim : getHostileTargets()) {
                        boolean wasBlocking = victim instanceof Player pl && pl.isBlocking();
                        if (!victim.hurt(excalibur, victim.getMaxHealth() * net.xuwu.aetherreforged.core.AetherReforgedConfig.QUEEN_EXCALIBUR_RATIO.get().floatValue())) {
                            continue;
                        }
                        if (wasBlocking && victim instanceof Player pl) {
                            pl.disableShield(true);
                        }
                        Vec3 away = victim.position().subtract(groundOrigin);
                        Vec3 flat = new Vec3(away.x, 0.0, away.z);
                        if (flat.lengthSqr() > 1.0e-4) {
                            flat = flat.normalize();
                            victim.push(flat.x * 1.15, 0.55, flat.z * 1.15);
                        } else {
                            victim.push(0.0, 0.65, 0.0);
                        }
                        victim.hurtMarked = true;
                    }
                } else if (stageTick == 6) {
                    this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.65F, 0.64F);
                }
            }
            case "aetherial_dive" -> {
                if (stageTick < 6) {
                    if (stageTick == 0) {
                        this.diveStartPos = this.position();
                        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5F, 1.25F);
                        this.playSound(SoundEvents.ANVIL_LAND, 1.5F, 1.10F);
                    }
                    double u = (stageTick + 1) / 6.0;
                    // Accelerate out of the tucked pose without jumping a third of the distance on the last tick.
                    Vec3 nextPos = this.diveStartPos.lerp(this.diveTargetPos, u * u * (2.0 - u));
                    this.setDeltaMovement(nextPos.subtract(this.position()));
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 8, 0.4, 0.4, 0.4, 0.05);
                } else if (stageTick == 6) {
                    this.setNoGravity(false);
                    this.setPos(this.diveTargetPos.x, this.diveTargetPos.y, this.diveTargetPos.z);
                    this.setDeltaMovement(Vec3.ZERO);
                    this.diveWaveOrigin = this.diveTargetPos;
                    this.diveWaveActive = true;
                    this.diveWaveAge = 0;

                    this.playSound(SoundEvents.GENERIC_EXPLODE, 2.1F, 0.92F);
                    this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.85F, 1.05F);
                    this.playSound(SoundEvents.GENERIC_EXPLODE, 1.35F, 0.92F);
                    ModNetworking.broadcastCameraShake(sl, this.diveTargetPos, 1.35F, 18);
                    // Whimravager-style uprooted floor debris + ring-by-ring 3D lifted/tilted block earthquake wave!
                    ModNetworking.broadcastBlockShockwave(sl, this.diveTargetPos, 1.5, 11.5, 0.68, 1.45, 24, 0xFFFFE47A);

                    sl.sendParticles(GOLD_SPARK, this.diveTargetPos.x, this.diveTargetPos.y + 0.8, this.diveTargetPos.z,
                            36, 1.6, 0.6, 1.6, 0.14);
                    for (LivingEntity victim : getHostileTargets()) {
                        if (victim.distanceTo(this) <= 3.6) {
                            this.hitTargetsThisBeat.add(victim.getId());
                            victim.hurt(this.damageSources().mobAttack(this), scaledDamage(12.5F));
                            victim.push(0.0, 0.55, 0.0);
                            victim.hurtMarked = true;
                        }
                    }
                } else {
                    this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                }
            }
            case "lance_combo" -> {
                if (stageTick == 0 || stageTick == 8 || stageTick == 16) {
                    facePosition(target.position());
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                    this.setDeltaMovement(fwd.scale(stageTick == 16 ? 0.95 : 0.48));
                    if (stageTick == 0) {
                        this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.45F, 1.25F);
                        this.playSound(AetherSoundEvents.ITEM_LIGHTNING_KNIFE_SHOOT.get(), 1.0F, 1.35F);
                    } else if (stageTick == 8) {
                        this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 1.05F);
                        this.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.3F, 1.18F);
                    } else {
                        this.playSound(SoundEvents.TRIDENT_THROW, 1.5F, 1.15F);
                        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.92F);
                        this.playSound(AetherSoundEvents.ITEM_LIGHTNING_KNIFE_SHOOT.get(), 1.25F, 1.10F);
                    }
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX() + fwd.x * 2.2,
                            this.getY() + 1.7, this.getZ() + fwd.z * 2.2, 2, 0.2, 0.2, 0.2, 0.0);

                    for (LivingEntity victim : getHostileTargets()) {
                        boolean hit = stageTick == 16
                                ? CombatGeometry.isInsideObb(this.position(), yaw, victim.position(), 6.8, 1.45, -1.0, 2.8)
                                : CombatGeometry.isInsideArc(this.position(), yaw, victim.position(), 0.0, 5.2, Math.toRadians(75.0), 2.5);
                        if (hit) {
                            victim.hurt(this.damageSources().mobAttack(this), scaledDamage(stageTick == 16 ? 11.5F : 8.5F));
                            victim.push(fwd.x * 0.7, 0.25, fwd.z * 0.7);
                            victim.hurtMarked = true;
                        }
                    }
                }
            }
            case "thunder_orbs" -> {
                if (stageTick == 2 || stageTick == 6 || stageTick == 10) {
                    int idx = stageTick / 4;
                    double angle = (idx - 1) * 0.75;
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot()) + angle;
                    Direction forwardCard = Direction.fromYRot(this.getYRot());
                    Direction initialDir = switch (idx) {
                        case 0 -> forwardCard.getCounterClockWise();
                        case 1 -> Direction.UP;
                        default -> forwardCard.getClockWise();
                    };
                    ValkyrieThunderOrbEntity orb = new ValkyrieThunderOrbEntity(
                            sl, this, target, scaledDamage(7.5F), initialDir);
                    orb.setPos(this.getX() - Math.sin(yaw) * 1.5, this.getY() + 2.65, this.getZ() + Math.cos(yaw) * 1.5);
                    sl.addFreshEntity(orb);
                    this.playSound(SoundEvents.SHULKER_SHOOT, 1.25F, 1.45F + idx * 0.14F);
                    this.playSound(AetherSoundEvents.ENTITY_CLOUD_MINION_SHOOT.get(), 1.1F, 1.25F);
                }
            }
            case "honor_guard" -> {
                // Slow turn rate during active guard so players can intentionally flank behind her to shatter guard!
                facePositionSmooth(target.position(), 2.2F);
                this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
                if (stageTick % 6 == 0) {
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    sl.sendParticles(GOLD_SPARK, this.getX() - Math.sin(yaw) * 1.1,
                            this.getY() + 1.8, this.getZ() + Math.cos(yaw) * 1.1, 4, 0.4, 0.5, 0.4, 0.02);
                }
            }
            case "honor_counter" -> {
                if (stageTick == 1) {
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                    this.setDeltaMovement(fwd.scale(0.90));
                    this.playSound(SoundEvents.TRIDENT_THUNDER, 1.65F, 1.32F);
                    this.playSound(SoundEvents.ANVIL_LAND, 1.75F, 1.05F);
                    this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.7F, 0.88F);
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX() + fwd.x * 2.4,
                            this.getY() + 1.75, this.getZ() + fwd.z * 2.4, 4, 0.4, 0.3, 0.4, 0.0);
                    sl.sendParticles(WHITE_SPARK, this.getX() + fwd.x * 2.6,
                            this.getY() + 1.75, this.getZ() + fwd.z * 2.6, 22, 0.9, 0.5, 0.9, 0.15);

                    for (LivingEntity victim : getHostileTargets()) {
                        if (CombatGeometry.isInsideArc(this.position(), yaw, victim.position(), 0.0, 5.8, Math.toRadians(105.0), 2.8)) {
                            victim.hurt(this.damageSources().mobAttack(this), scaledDamage(14.5F));
                            victim.push(fwd.x * 1.15, 0.42, fwd.z * 1.15);
                            victim.hurtMarked = true;
                        }
                    }
                }
            }
            case "wing_barrage" -> {
                this.setNoGravity(true);
                // Slowly track target facing throughout the entire sustained scatter barrage!
                facePositionSmooth(target.position(), 4.5F);
                double desiredY = getArenaFloorY(target) + 3.0;
                double dy = Mth.clamp((desiredY - this.getY()) * 0.15, -0.14, 0.14);
                this.setDeltaMovement(0.0, dy, 0.0);

                if (stageTick == 0 || stageTick == 24 || stageTick == 48) {
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.15F, 1.35F + this.random.nextFloat() * 0.2F);
                }

                // One long continuous irregular feather scatter storm (randomized timing, spawn points, angles & speeds!)
                if (this.featherScatterCooldown > 0) {
                    this.featherScatterCooldown--;
                } else {
                    boolean p2 = this.getPhase() >= 2;
                    int burst = (this.combatRandom.nextFloat() < (p2 ? 0.55F : 0.32F)) ? 2 : 1;
                    fireIrregularScatterFeathers(sl, target, burst);
                    this.featherScatterCooldown = p2
                            ? (1 + this.combatRandom.nextInt(2))
                            : (1 + this.combatRandom.nextInt(3));
                }
            }
            case "spear_boomerang" -> {
                this.setNoGravity(true);
                if (stageTick == 0) {
                    double groundY = findFloorYBelow(target.position());
                    this.boomerangPlantPos = clampInsideArena(new Vec3(target.getX(), groundY, target.getZ()));
                    this.boomerangThrowOrigin = this.position();
                    this.boomerangFlankSign = this.combatRandom.nextBoolean() ? 1.0 : -1.0;

                    Vec3 handPos = this.position().add(0.0, 2.35, 0.0);
                    ValkyrieBoomerangLanceEntity lance = new ValkyrieBoomerangLanceEntity(
                            sl, this, handPos, this.boomerangPlantPos, scaledDamage(10.5F));
                    sl.addFreshEntity(lance);
                    this.activeBoomerangLanceUuid = lance.getUUID();
                    this.setLanceThrown(true);

                    this.playSound(SoundEvents.TRIDENT_THROW, 1.8F, 1.05F);
                    this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.65F, 1.25F);
                    this.playSound(AetherSoundEvents.ITEM_LIGHTNING_KNIFE_SHOOT.get(), 1.45F, 1.15F);
                } else if (stageTick <= 36) {
                    // Dynamically arc behind the target onto the exact collinear [Lance -> Target -> Queen] line!
                    Vec3 plantToTarget = new Vec3(
                            target.getX() - this.boomerangPlantPos.x,
                            0.0,
                            target.getZ() - this.boomerangPlantPos.z);
                    Vec3 lineDir;
                    double targetDistFromPlant = plantToTarget.length();
                    if (targetDistFromPlant > 0.45) {
                        lineDir = plantToTarget.scale(1.0 / targetDistFromPlant);
                    } else {
                        Vec3 throwDir = new Vec3(
                                this.boomerangPlantPos.x - this.boomerangThrowOrigin.x,
                                0.0,
                                this.boomerangPlantPos.z - this.boomerangThrowOrigin.z);
                        lineDir = throwDir.lengthSqr() > 0.01 ? throwDir.normalize() : new Vec3(0.0, 0.0, 1.0);
                    }
                    double desiredDist = Mth.clamp(targetDistFromPlant + 6.5, 8.0, 14.5);
                    Vec3 collinearGoal = clampInsideArena(new Vec3(
                            this.boomerangPlantPos.x + lineDir.x * desiredDist,
                            this.boomerangPlantPos.y + 2.5,
                            this.boomerangPlantPos.z + lineDir.z * desiredDist));

                    // Curve gracefully sideways while circling around the target, then snap dead-on collinear by tick 30..36!
                    Vec3 perp = new Vec3(-lineDir.z * this.boomerangFlankSign, 0.0, lineDir.x * this.boomerangFlankSign);
                    double arcWeight = stageTick < 24 ? Math.sin((stageTick / 24.0) * Math.PI) * 4.2 : 0.0;
                    Vec3 steerTarget = clampInsideArena(collinearGoal.add(perp.scale(arcWeight)));
                    Vec3 diff = steerTarget.subtract(this.position());
                    double maxStep = stageTick < 24 ? 0.92 : 0.65;
                    Vec3 step = diff.length() > maxStep ? diff.normalize().scale(maxStep) : diff.scale(0.45);
                    this.setDeltaMovement(step);
                    facePositionSmooth(this.boomerangPlantPos, 28.0F);
                } else {
                    // Brief poised lock on the exact [Lance -> Target -> Queen] line before ripping the lance straight back!
                    this.setDeltaMovement(Vec3.ZERO);
                    facePositionSmooth(this.boomerangPlantPos, 28.0F);
                    if (stageTick == 42) {
                        this.playSound(SoundEvents.BELL_BLOCK, 1.75F, 1.65F);
                        if (this.activeBoomerangLanceUuid != null
                                && sl.getEntity(this.activeBoomerangLanceUuid) instanceof ValkyrieBoomerangLanceEntity lance) {
                            lance.beginRecall();
                        }
                    } else if (stageTick == 54) {
                        this.setLanceThrown(false);
                        this.activeBoomerangLanceUuid = null;
                    }
                }
            }
            case "ascension_uppercut" -> {
                if (stageTick == 0) {
                    facePosition(target.position());
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                    this.setDeltaMovement(fwd.scale(0.82).add(0.0, 0.34, 0.0));
                    this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 1.22F);
                    this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.55F, 1.35F);

                    ModNetworking.broadcastValkyrieSlash(sl, this.position().add(fwd.scale(1.6)).add(0.0, 1.3, 0.0),
                            fwd, 3.8F, 11, 0);
                    sl.sendParticles(WHITE_SPARK, this.getX() + fwd.x * 2.0, this.getY() + 1.8, this.getZ() + fwd.z * 2.0,
                            20, 0.6, 0.8, 0.6, 0.14);

                    this.uppercutLaunchedVictims.clear();
                    LivingEntity firstHit = null;
                    for (LivingEntity victim : getHostileTargets()) {
                        if (CombatGeometry.isInsideArc(this.position(), yaw, victim.position(), 0.0, 5.4, Math.toRadians(85.0), 2.8)) {
                            victim.hurt(this.damageSources().mobAttack(this), scaledDamage(10.5F));
                            // Direct upward momentum launch (bypasses knockback resistance / knockback-immune bosses!)
                            victim.setOnGround(false);
                            Vec3 curV = victim.getDeltaMovement();
                            victim.setDeltaMovement(
                                    curV.x * 0.35 + fwd.x * 0.28,
                                    Math.max(curV.y, 0.0) + 1.08,
                                    curV.z * 0.35 + fwd.z * 0.28);
                            victim.hasImpulse = true;
                            victim.hurtMarked = true;
                            this.uppercutLaunchedVictims.add(victim.getUUID());
                            if (firstHit == null) {
                                firstHit = victim;
                            }
                        }
                    }
                    if (firstHit != null) {
                        this.uppercutConnected = true;
                        this.uppercutVictimUuid = firstHit.getUUID();
                        this.setUppercutWhiffed(false);
                        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.65F, 1.05F);
                        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.55F, 1.25F);
                    } else {
                        // Missed uppercut -> exposed punish window!
                        this.uppercutConnected = false;
                        this.uppercutVictimUuid = null;
                        this.setUppercutWhiffed(true);
                        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 0.85F, 0.90F);
                    }
                } else if (this.uppercutConnected) {
                    // Reinforce upward momentum for 3 ticks so even heavy/knockback-immune mobs stay airborne cleanly!
                    if (stageTick >= 1 && stageTick <= 3) {
                        double minUp = 0.78 - stageTick * 0.14;
                        for (UUID uid : this.uppercutLaunchedVictims) {
                            Entity e = sl.getEntity(uid);
                            if (e instanceof LivingEntity lv && lv.isAlive()) {
                                Vec3 v = lv.getDeltaMovement();
                                if (v.y < minUp) {
                                    lv.setOnGround(false);
                                    lv.setDeltaMovement(v.x, minUp, v.z);
                                    lv.hasImpulse = true;
                                    lv.hurtMarked = true;
                                }
                            }
                        }
                    }
                    if (stageTick < 16) {
                        // Soar up beside/above the launched target for the aerial cross-cleave!
                        this.setNoGravity(true);
                        Entity victim = this.uppercutVictimUuid != null ? sl.getEntity(this.uppercutVictimUuid) : target;
                        Vec3 chaseAnchor = victim != null ? victim.position() : target.position();
                        facePositionSmooth(chaseAnchor, 30.0F);
                        Vec3 toVictim = chaseAnchor.subtract(this.position());
                        Vec3 horiz = new Vec3(toVictim.x, 0.0, toVictim.z);
                        Vec3 stepH = horiz.length() > 2.2 ? horiz.normalize().scale(0.58) : Vec3.ZERO;
                        double desiredY = Math.max(getArenaFloorY(target) + 4.4, chaseAnchor.y + 1.2);
                        double dy = Mth.clamp((desiredY - this.getY()) * 0.34, -0.15, 0.65);
                        this.setDeltaMovement(stepH.x, dy, stepH.z);
                    } else if (stageTick == 16) {
                        // Aerial Golden X-Cross Cleave Slam!
                        this.setDeltaMovement(Vec3.ZERO);
                        Entity victim = this.uppercutVictimUuid != null ? sl.getEntity(this.uppercutVictimUuid) : target;
                        Vec3 strikeCenter = victim != null ? victim.position().add(0.0, 0.8, 0.0) : this.position().add(0.0, 1.2, 0.0);
                        snapFacing(strikeCenter);
                        double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                        Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));

                        ModNetworking.broadcastValkyrieSlash(sl, strikeCenter, fwd, 3.6F, 14, 1);
                        double floorY = findFloorYBelow(strikeCenter);
                        ModNetworking.broadcastBlockShockwave(sl, new Vec3(strikeCenter.x, floorY, strikeCenter.z),
                                1.2, 6.8, 0.65, 1.05, 14, 0xFFFFE67A);
                        ModNetworking.broadcastCameraShake(sl, strikeCenter, 1.15F, 14);

                        this.playSound(SoundEvents.TRIDENT_THUNDER, 1.85F, 1.18F);
                        this.playSound(SoundEvents.GENERIC_EXPLODE, 1.75F, 1.02F);
                        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.75F, 0.86F);

                        sl.sendParticles(WHITE_SPARK, strikeCenter.x, strikeCenter.y, strikeCenter.z, 34, 1.1, 1.0, 1.1, 0.18);
                        sl.sendParticles(ParticleTypes.END_ROD, strikeCenter.x, strikeCenter.y, strikeCenter.z, 24, 1.0, 1.0, 1.0, 0.16);

                        for (LivingEntity lv : getHostileTargets()) {
                            if (lv.position().distanceTo(strikeCenter) <= 4.8 || lv.distanceTo(this) <= 4.8) {
                                lv.hurt(this.damageSources().mobAttack(this), scaledDamage(12.0F));
                                lv.setDeltaMovement(fwd.x * 0.55, -1.35, fwd.z * 0.55);
                                lv.hasImpulse = true;
                                lv.hurtMarked = true;
                            }
                        }
                    } else if (stageTick >= 24) {
                        this.setNoGravity(false);
                        this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
                    }
                } else {
                    // Whiffed uppercut: lands off-balance with zero follow-up, exposing clear punish window!
                    this.setNoGravity(false);
                    this.setDeltaMovement(this.getDeltaMovement().x * 0.72, this.getDeltaMovement().y, this.getDeltaMovement().z * 0.72);
                    if (stageTick >= 20) {
                        this.actionController.cancelCurrentAction(ACTION_ASCENSION_UPPERCUT.cooldownTicks());
                        this.setUppercutWhiffed(false);
                    }
                }
            }
            case "cross_sanctum" -> {
                this.setNoGravity(true);
                this.setDeltaMovement(Vec3.ZERO);
                facePositionSmooth(target.position(), 8.0F);
                double spacing = 5.4;
                float halfLen = 14.5F;

                if (stageTick == 0) {
                    // Wave 1: Orthogonal '#' golden sanctum grid!
                    double floorY = findFloorYBelow(this.position());
                    this.sanctumCenter = new Vec3(this.getX(), floorY, this.getZ());
                    this.sanctumAngle1 = CombatGeometry.yawDegreesToRad(this.getYRot());
                    this.hitTargetsThisBeat.clear();
                    ModNetworking.broadcastCrossSanctumGrid(sl, this.sanctumCenter, this.sanctumAngle1, spacing, 22, halfLen, 40);
                    this.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.85F, 1.25F);
                    this.playSound(SoundEvents.BELL_BLOCK, 1.7F, 1.40F);
                } else if (stageTick == 22) {
                    this.playSound(SoundEvents.TRIDENT_THUNDER, 2.0F, 1.08F);
                    this.playSound(SoundEvents.BEACON_POWER_SELECT, 1.9F, 1.35F);
                    this.playSound(SoundEvents.ANVIL_LAND, 1.65F, 0.95F);
                    ModNetworking.broadcastCameraShake(sl, this.sanctumCenter, 0.95F, 14);
                    damageSanctumGridWave(sl, this.sanctumCenter, this.sanctumAngle1, spacing, halfLen, scaledDamage(10.5F));
                } else if (stageTick == 26 || stageTick == 30 || stageTick == 34) {
                    damageSanctumGridWave(sl, this.sanctumCenter, this.sanctumAngle1, spacing, halfLen, scaledDamage(10.5F));
                } else if (stageTick == 40) {
                    if (this.getPhase() < 2) {
                        // Phase I finishes cleanly after Wave 1
                        this.setNoGravity(false);
                        this.actionController.cancelCurrentAction(ACTION_CROSS_SANCTUM.cooldownTicks());
                        return;
                    }
                    // Phase II Wave 2: 45-degree rotated 'X' sanctum grid!
                    this.hitTargetsThisBeat.clear();
                    this.sanctumAngle2 = this.sanctumAngle1 + Math.PI * 0.25;
                    ModNetworking.broadcastCrossSanctumGrid(sl, this.sanctumCenter, this.sanctumAngle2, spacing, 20, halfLen, 36);
                    this.playSound(SoundEvents.BELL_BLOCK, 1.85F, 1.62F);
                    this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.65F, 1.55F);
                } else if (stageTick == 60) {
                    this.playSound(SoundEvents.TRIDENT_THUNDER, 2.1F, 1.25F);
                    this.playSound(SoundEvents.BEACON_POWER_SELECT, 2.0F, 1.52F);
                    ModNetworking.broadcastCameraShake(sl, this.sanctumCenter, 1.05F, 14);
                    damageSanctumGridWave(sl, this.sanctumCenter, this.sanctumAngle2, spacing, halfLen, scaledDamage(11.5F));
                } else if (stageTick == 64 || stageTick == 68 || stageTick == 72) {
                    damageSanctumGridWave(sl, this.sanctumCenter, this.sanctumAngle2, spacing, halfLen, scaledDamage(11.5F));
                }
            }
            case "twin_seraph_cross" -> {
                // Identical thrust kinematics, particles & sounds to Phase 1 lance_charge, plus the signature X-slash!
                this.setNoGravity(false);
                if (stageTick == 0) {
                    this.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 1.75F, 1.32F);
                    this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 1.15F);
                    this.playSound(AetherSoundEvents.ITEM_LIGHTNING_KNIFE_SHOOT.get(), 1.35F, 1.25F);
                }
                if (stageTick == 5) {
                    // Giant glowing golden X-blade scar erupting at the intersection point!
                    ModNetworking.broadcastValkyrieSlash(sl, this.twinCrossPoint.add(0.0, 1.55, 0.0),
                            this.chargeDirection, 4.8F, 22, 2);
                    this.playSound(SoundEvents.TRIDENT_THUNDER, 1.85F, 1.30F);
                    this.playSound(SoundEvents.ANVIL_LAND, 1.7F, 1.08F);
                    ModNetworking.broadcastCameraShake(sl, this.twinCrossPoint, 0.95F, 12);
                    sl.sendParticles(WHITE_SPARK, this.twinCrossPoint.x, this.twinCrossPoint.y + 1.5, this.twinCrossPoint.z,
                            36, 1.6, 1.0, 1.6, 0.18);
                }
                double speed = stageTick < 8 ? 1.65 : (1.65 * (1.0 - (stageTick - 7) / 5.0));
                Vec3 candidate = this.position().add(this.chargeDirection.scale(speed));
                Vec3 clamped = clampInsideArena(new Vec3(candidate.x, this.getY(), candidate.z));
                this.setDeltaMovement(clamped.x - this.getX(), this.getDeltaMovement().y, clamped.z - this.getZ());

                if (stageTick % 2 == 0) {
                    sl.sendParticles(GOLD_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.4, 0.5, 0.4, 0.06);
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX() + this.chargeDirection.x * 1.6,
                            this.getY() + 1.55, this.getZ() + this.chargeDirection.z * 1.6, 4, 0.25, 0.25, 0.25, 0.05);
                }

                double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                for (LivingEntity victim : getHostileTargets()) {
                    if (!this.hitTargetsThisBeat.contains(victim.getId())
                            && CombatGeometry.isInsideObb(this.position(), yaw, victim.position(), 4.8, 1.45, -1.0, 2.7)) {
                        this.hitTargetsThisBeat.add(victim.getId());
                        victim.hurt(this.damageSources().mobAttack(this), scaledDamage(11.5F));
                        victim.push(this.chargeDirection.x * 1.05, 0.35, this.chargeDirection.z * 1.05);
                        victim.hurtMarked = true;
                        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.45F, 1.15F);
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.1, victim.getZ(), 2, 0.1, 0.1, 0.1, 0.0);
                    }
                }
            }
            default -> {}
        }
    }

    private void handleRecovery(BossAction action, int stageTick) {
        if ("spear_boomerang".equals(action.id()) && stageTick == 0) {
            this.setLanceThrown(false);
        }
        if ("ascension_uppercut".equals(action.id()) && stageTick == 0) {
            this.setUppercutWhiffed(false);
        }
        if ("excalibur_ult".equals(action.id()) || "wing_barrage".equals(action.id())
                || "spear_boomerang".equals(action.id()) || "cross_sanctum".equals(action.id())) {
            this.setNoGravity(false);
            Vec3 dm = this.getDeltaMovement();
            this.setDeltaMovement(dm.x * 0.72, Math.max(-0.35, dm.y - 0.04), dm.z * 0.72);
        } else {
            this.setNoGravity(false);
            this.setDeltaMovement(this.getDeltaMovement().scale(0.75));
        }
    }

    private void damageSanctumGridWave(ServerLevel sl, Vec3 center, double angleRad, double spacing, float halfLen, float dmg) {
        double cosA = Math.cos(angleRad);
        double sinA = Math.sin(angleRad);
        double laneHalfW = 0.65;
        double[] offsets = {-spacing, 0.0, spacing};

        for (LivingEntity victim : getHostileTargets()) {
            if (this.hitTargetsThisBeat.contains(victim.getId())) {
                continue;
            }
            double rx = victim.getX() - center.x;
            double rz = victim.getZ() - center.z;
            double localU = rx * cosA + rz * sinA;
            double localV = -rx * sinA + rz * cosA;
            if (Math.abs(localU) > halfLen + 0.5 || Math.abs(localV) > halfLen + 0.5) {
                continue;
            }
            if (victim.getY() < center.y - 2.5 || victim.getY() > center.y + 7.5) {
                continue;
            }
            boolean hitWall = false;
            for (double off : offsets) {
                if (Math.abs(localU - off) <= laneHalfW || Math.abs(localV - off) <= laneHalfW) {
                    hitWall = true;
                    break;
                }
            }
            if (hitWall) {
                this.hitTargetsThisBeat.add(victim.getId());
                victim.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().magic().typeHolder(), this, this), dmg);
                Vec3 away = victim.position().subtract(center);
                Vec3 flat = new Vec3(away.x, 0.0, away.z);
                if (flat.lengthSqr() > 1.0e-4) {
                    flat = flat.normalize();
                    victim.push(flat.x * 0.65, 0.36, flat.z * 0.65);
                } else {
                    victim.push(0.0, 0.42, 0.0);
                }
                victim.hurtMarked = true;
                sl.sendParticles(WHITE_SPARK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 14, 0.35, 0.5, 0.35, 0.12);
            }
        }
    }

    private boolean vaporizeExcaliburBlock(ServerLevel level, BlockPos pos, BlockState state,
                                           @Nullable AABB roomBounds, @Nullable ThroneRoof.Recorder roofRecorder) {
        if (state.isAir() || state.hasBlockEntity()
                || state.is(AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get())
                || state.is(AetherBlocks.BOSS_DOORWAY_LIGHT_ANGELIC_STONE.get())
                || state.is(AetherBlocks.TREASURE_DOORWAY_ANGELIC_STONE.get())
                || state.is(AetherBlocks.TREASURE_DOORWAY_LIGHT_ANGELIC_STONE.get())) {
            return false;
        }
        if (state.getDestroySpeed(level, pos) < 0) {
            if (roomBounds == null || !ExcaliburGeometry.insideTemple(roomBounds,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) return false;
            if (!state.is(AetherBlocks.LOCKED_ANGELIC_STONE.get())
                    && !state.is(AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get())
                    && !state.is(AetherBlocks.TRAPPED_ANGELIC_STONE.get())
                    && !state.is(AetherBlocks.TRAPPED_LIGHT_ANGELIC_STONE.get())
                    && !state.is(ModRegistries.LOCKED_QUICKSOIL_GLASS.get())
                    && !state.is(ModRegistries.LOCKED_PILLAR.get())
                    && !state.is(ModRegistries.LOCKED_PILLAR_TOP.get())
                    && !state.is(ModRegistries.LOCKED_ANGELIC_STAIRS.get())
                    && !state.is(ModRegistries.LOCKED_ANGELIC_SLAB.get())
                    && !state.is(ModRegistries.LOCKED_ANGELIC_WALL.get())) return false;
        }
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)) return false;
        if (roofRecorder != null) roofRecorder.remember(pos, state);
        return true;
    }

    private void destroyExcaliburPillarBlocks(ServerLevel sl, float beamProgress) {
        ExcaliburGeometry.Pillar pillar = ExcaliburGeometry.pillar(beamProgress);
        double cx = getX();
        double baseY = getY() + ExcaliburGeometry.HILT_HEIGHT;
        double cz = getZ();
        int minY = Math.max(sl.getMinBuildHeight(), Mth.floor(baseY));
        int maxY = Math.min(sl.getMaxBuildHeight() - 1, Mth.floor(baseY + pillar.height()));
        boolean incremental = this.lastExcaliburClearProgress >= 0.0F
                && beamProgress > this.lastExcaliburClearProgress
                && Math.abs(cx - this.lastExcaliburX) < 0.25
                && Math.abs(getY() - this.lastExcaliburY) < 0.25
                && Math.abs(cz - this.lastExcaliburZ) < 0.25;
        ExcaliburGeometry.Pillar prevPillar = incremental ? ExcaliburGeometry.pillar(this.lastExcaliburClearProgress) : null;
        int prevMaxY = prevPillar != null ? Math.min(sl.getMaxBuildHeight() - 1, Mth.floor(baseY + prevPillar.height())) : Integer.MIN_VALUE;

        AABB roomBounds = getDungeon() != null ? getDungeon().roomBounds() : null;
        ThroneRoof.Recorder roofRecorder = roomBounds != null ? ThroneRoof.beginRemember(sl, roomBounds) : null;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int sparkBudget = 5;
        int minSection = sl.getMinSection();
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        LevelChunk cachedChunk = null;

        for (int y = minY; y <= maxY; y++) {
            float relY = (float) (y + 0.5 - baseY);
            double radius = pillar.radiusAt(relY);
            double innerR = (prevPillar != null && y <= prevMaxY - 1)
                    ? Math.max(0.0, prevPillar.radiusAt(relY) - 0.75)
                    : 0.0;
            double innerRSq = innerR * innerR;
            int secIdx = (y >> 4) - minSection;

            for (int x = Mth.floor(cx - radius); x <= Mth.floor(cx + radius); x++) {
                double dx = x + 0.5 - cx;
                double spanSq = radius * radius - dx * dx;
                if (spanSq < 0) continue;
                double span = Math.sqrt(spanSq);
                int zMin = Mth.ceil(cz - span - 0.5);
                int zMax = Mth.floor(cz + span - 0.5);
                int skipStart = Integer.MAX_VALUE;
                int skipEnd = Integer.MIN_VALUE;
                if (innerRSq > 0.0) {
                    double innerSpanSq = innerRSq - dx * dx;
                    if (innerSpanSq > 0.0) {
                        double innerSpan = Math.sqrt(innerSpanSq);
                        skipStart = Mth.ceil(cz - innerSpan - 0.5);
                        skipEnd = Mth.floor(cz + innerSpan - 0.5);
                    }
                }
                int chunkX = x >> 4;
                for (int z = zMin; z <= zMax; z++) {
                    if (z >= skipStart && z <= skipEnd) {
                        z = skipEnd;
                        continue;
                    }
                    int chunkZ = z >> 4;
                    if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
                        cachedChunk = sl.getChunkSource().getChunkNow(chunkX, chunkZ);
                        lastChunkX = chunkX;
                        lastChunkZ = chunkZ;
                    }
                    if (cachedChunk == null) {
                        z = (chunkZ << 4) + 15;
                        continue;
                    }
                    LevelChunkSection[] sections = cachedChunk.getSections();
                    if (secIdx < 0 || secIdx >= sections.length) continue;
                    LevelChunkSection section = sections[secIdx];
                    if (section == null || section.hasOnlyAir()) {
                        z = (chunkZ << 4) + 15;
                        continue;
                    }
                    BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                    if (state.isAir()) continue;
                    if (vaporizeExcaliburBlock(sl, cursor.set(x, y, z), state, roomBounds, roofRecorder)
                            && sparkBudget > 0 && random.nextFloat() < 0.12F) {
                        sparkBudget--;
                        sl.sendParticles(GOLD_SPARK, x + 0.5, y + 0.5, z + 0.5, 1, 0.15, 0.15, 0.15, 0.04);
                    }
                }
            }
        }
        if (roofRecorder != null) roofRecorder.finish();
        this.lastExcaliburClearProgress = beamProgress;
        this.lastExcaliburX = cx;
        this.lastExcaliburY = getY();
        this.lastExcaliburZ = cz;
    }

    private void destroyExcaliburCleaveBlocks(ServerLevel sl, Vec3 groundOrigin, Vec3 fwd) {
        // Test block centers once. Sampling integer steps along a diagonal left holes in the cut.
        Vec3 end = groundOrigin.add(fwd.scale(ExcaliburGeometry.REACH));
        AABB bounds = new AABB(groundOrigin, end).inflate(ExcaliburGeometry.HALF_WIDTH + 0.5);
        int minY = Math.max(sl.getMinBuildHeight(), Mth.ceil(groundOrigin.y));
        int maxY = Math.min(sl.getMaxBuildHeight() - 1, minY + ExcaliburGeometry.CUT_HEIGHT - 1);
        AABB roomBounds = getDungeon() != null ? getDungeon().roomBounds() : null;
        ThroneRoof.Recorder roofRecorder = roomBounds != null ? ThroneRoof.beginRemember(sl, roomBounds) : null;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int sparkBudget = 9;
        int minSection = sl.getMinSection();
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        LevelChunk cachedChunk = null;

        for (int x = Mth.floor(bounds.minX); x <= Mth.floor(bounds.maxX); x++) {
            int chunkX = x >> 4;
            for (int z = Mth.floor(bounds.minZ); z <= Mth.floor(bounds.maxZ); z++) {
                if (!ExcaliburGeometry.insideCut(x + 0.5 - groundOrigin.x, z + 0.5 - groundOrigin.z, fwd.x, fwd.z)) continue;
                int chunkZ = z >> 4;
                if (chunkX != lastChunkX || chunkZ != lastChunkZ) {
                    cachedChunk = sl.getChunkSource().getChunkNow(chunkX, chunkZ);
                    lastChunkX = chunkX;
                    lastChunkZ = chunkZ;
                }
                if (cachedChunk == null) continue;
                LevelChunkSection[] sections = cachedChunk.getSections();
                for (int y = minY; y <= maxY; y++) {
                    int secIdx = (y >> 4) - minSection;
                    if (secIdx < 0 || secIdx >= sections.length) continue;
                    LevelChunkSection section = sections[secIdx];
                    if (section == null || section.hasOnlyAir()) {
                        y = ((y >> 4) << 4) + 15;
                        continue;
                    }
                    BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                    if (state.isAir()) continue;
                    if (vaporizeExcaliburBlock(sl, cursor.set(x, y, z), state, roomBounds, roofRecorder)
                            && sparkBudget > 0 && random.nextFloat() < 0.08F) {
                        sparkBudget--;
                        sl.sendParticles(WHITE_SPARK, x + 0.5, y + 0.5, z + 0.5, 1, 0.2, 0.2, 0.2, 0.06);
                    }
                }
            }
        }
        if (roofRecorder != null) roofRecorder.finish();
    }

    private void fireIrregularScatterFeathers(ServerLevel sl, LivingEntity target, int count) {
        this.playSound(AetherSoundEvents.ITEM_DART_SHOOTER_SHOOT.get(), 0.65F, 1.35F + this.random.nextFloat() * 0.35F);
        this.playSound(SoundEvents.ARROW_SHOOT, 0.42F, 1.55F + this.random.nextFloat() * 0.35F);

        double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
        Vec3 aimPoint = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);

        for (int i = 0; i < count; i++) {
            // Random origin scattered across both outstretched wing spans (never rhythmic!)
            double sideSign = this.combatRandom.nextBoolean() ? 1.0 : -1.0;
            double sideOffset = sideSign * (0.65 + this.combatRandom.nextDouble() * 2.15);
            double wingY = 1.95 + this.combatRandom.nextDouble() * 1.65;
            double fwdJitter = -0.15 + this.combatRandom.nextDouble() * 0.70;
            Vec3 origin = this.position()
                    .add(right.scale(sideOffset))
                    .add(fwd.scale(fwdJitter))
                    .add(0.0, wingY, 0.0);

            Vec3 toAim = aimPoint.subtract(origin);
            if (toAim.lengthSqr() < 0.01) {
                toAim = fwd;
            }
            Vec3 baseDir = toAim.normalize();

            // Irregular horizontal & vertical scatter + slight speed variation
            double yawSpread = (this.combatRandom.nextDouble() - 0.5) * Math.toRadians(30.0);
            double pitchSpread = (this.combatRandom.nextDouble() - 0.5) * 0.24;
            double cosA = Math.cos(yawSpread);
            double sinA = Math.sin(yawSpread);
            Vec3 dir = new Vec3(
                    baseDir.x * cosA - baseDir.z * sinA,
                    baseDir.y + pitchSpread,
                    baseDir.x * sinA + baseDir.z * cosA
            ).normalize();

            double speed = 0.96 + this.combatRandom.nextDouble() * 0.40;
            ValkyrieFeatherBladeEntity blade = new ValkyrieFeatherBladeEntity(
                    sl, this, origin, dir.scale(speed), scaledDamage(6.5F));
            sl.addFreshEntity(blade);
            sl.sendParticles(GOLD_SPARK, origin.x, origin.y, origin.z, 2, 0.12, 0.12, 0.12, 0.03);
        }
    }

    private double getArenaFloorY(LivingEntity fallbackTarget) {
        if (this.entityData.get(DATA_THRONE) || pursuingOutsideRoom()) {
            return findFloorYBelow(fallbackTarget.position());
        }
        if (this.getDungeon() != null) {
            return this.getDungeon().originCoordinates().y;
        }
        return findFloorYBelow(fallbackTarget.position());
    }

    private double findFloorYBelow(Vec3 pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(
                Mth.floor(pos.x), Mth.floor(pos.y), Mth.floor(pos.z));
        for (int i = 0; i < 16; i++) {
            BlockPos belowPos = cursor.below();
            BlockState below = this.level().getBlockState(belowPos);
            if (!below.isAir()) {
                var shape = below.getCollisionShape(this.level(), belowPos);
                if (!shape.isEmpty()) {
                    return belowPos.getY() + shape.max(Direction.Axis.Y);
                }
            }
            cursor.move(0, -1, 0);
        }
        return pos.y;
    }

    private Vec3 clampInsideArena(Vec3 pos) {
        if (this.getDungeon() == null || pursuingOutsideRoom()) {
            return pos;
        }
        var b = this.getDungeon().roomBounds();
        double cx = Math.max(b.minX + 2.5, Math.min(b.maxX - 2.5, pos.x));
        double cy = Math.max(b.minY + 1.0, Math.min(b.maxY - 2.0, pos.y));
        double cz = Math.max(b.minZ + 2.5, Math.min(b.maxZ - 2.5, pos.z));
        return new Vec3(cx, cy, cz);
    }

    private void snapFacing(Vec3 pos) {
        double dx = pos.x - this.getX();
        double dz = pos.z - this.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    private void facePosition(Vec3 pos) {
        facePositionSmooth(pos, 32.0F);
    }

    private void facePositionSmooth(Vec3 pos, float maxTurnDeg) {
        double dx = pos.x - this.getX();
        double dz = pos.z - this.getZ();
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float nextYaw = Mth.approachDegrees(this.getYRot(), targetYaw, maxTurnDeg);
        this.setYRot(nextYaw);
        this.yBodyRot = Mth.approachDegrees(this.yBodyRot, nextYaw, maxTurnDeg * 0.85F);
        this.yHeadRot = Mth.approachDegrees(this.yHeadRot, targetYaw, maxTurnDeg * 1.25F);
    }

    public boolean isValidHostileTarget(LivingEntity entity) {
        return BossTargets.canHit(this, entity);
    }

    private List<LivingEntity> getHostileTargets() {
        List<LivingEntity> list = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        LivingEntity primary = this.getTarget();
        if (isValidHostileTarget(primary) && seen.add(primary.getId())) {
            list.add(primary);
        }
        // Keep area attacks local when the duel moves away from the throne.
        boolean outside = pursuingOutsideRoom();
        var searchBox = getArenaBounds().inflate(6.0);
        if (outside) searchBox = searchBox.move(position().subtract(searchBox.getCenter()));
        LivingEntity revenge = this.getLastHurtByMob();
        if (isValidHostileTarget(revenge) && (!outside || searchBox.intersects(revenge.getBoundingBox()))
                && seen.add(revenge.getId())) {
            list.add(revenge);
        }
        for (LivingEntity ent : this.level().getEntitiesOfClass(LivingEntity.class, searchBox, this::isValidHostileTarget)) {
            if (seen.add(ent.getId())) {
                list.add(ent);
            }
        }
        return list;
    }

    @Override
    public BlockState convertBlock(BlockState state) {
        Function<BlockState, BlockState> fn = getDungeonBlockConversions().get(state.getBlock());
        return fn != null ? fn.apply(state) : null;
    }

    private static final java.util.function.Supplier<Music> QUEEN_MUSIC = com.google.common.base.Suppliers.memoize(() -> new Music(ModRegistries.MUSIC_VALKYRIE_QUEEN.getHolder().orElseThrow(), 0, 0, true));
    private static final java.util.function.Supplier<Music> VANILLA_QUEEN_MUSIC = com.google.common.base.Suppliers.memoize(() -> new Music(AetherSoundEvents.MUSIC_BOSS_VALKYRIE_QUEEN.getHolder().orElseThrow(), 0, 0, true));

    @Override
    public Music getBossMusic() {
        return AetherReforgedConfig.useVanillaBossMusic() ? VANILLA_QUEEN_MUSIC.get() : QUEEN_MUSIC.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return AetherSoundEvents.ENTITY_VALKYRIE_QUEEN_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return AetherSoundEvents.ENTITY_VALKYRIE_QUEEN_DEATH.get();
    }

    @Override
    public void die(DamageSource source) {
        if (this.dead || this.deathTime > 0 || this.isRemoved()) {
            return;
        }
        super.die(source);
        if (!this.dead) {
            return;
        }
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(false);
        this.diveWaveActive = false;
        this.pendingExcaliburCast = false;
        this.afterimages.clear();
        if (!this.level().isClientSide()) {
            clearFlashStep();
            this.setBossFight(false);
            this.setTarget(null);
            this.setNoAi(true);
            this.setLanceThrown(false);
            this.setUppercutWhiffed(false);
            this.actionController.reset();
            this.syncActionStateToClients();
        }
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        if (this.level() instanceof ServerLevel server) {
            if (this.deathTime >= DEATH_TICKS) {
                if (!this.isRemoved()) {
                    this.remove(RemovalReason.KILLED);
                }
            } else if (this.deathTime >= DEATH_FADE_START && this.deathTime % 3 == 0) {
                double x = this.getX() + (this.random.nextDouble() - 0.5) * 1.3;
                double y = this.getY() + 0.55 + this.random.nextDouble() * 1.65;
                double z = this.getZ() + (this.random.nextDouble() - 0.5) * 1.3;
                server.sendParticles(ParticleTypes.END_ROD, x, y, z, 0, 0.0, 1.0, 0.0, 0.08);
                server.sendParticles(GOLD_SPARK, x, y, z, 2, 0.22, 0.2, 0.22, 0.025);
                if (this.deathTime % 9 == 0) {
                    ItemParticleOption feather = new ItemParticleOption(ParticleTypes.ITEM,
                            new ItemStack(ModRegistries.VALKYRIE_PLUME.get()));
                    server.sendParticles(feather, x, y, z, 0, 0.0, 1.0, 0.0, 0.12);
                }
            }
        }
    }

    @Override
    public boolean isPickable() {
        return this.isAlive() && super.isPickable();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return this.isAlive() && super.doHurtTarget(target);
    }

    @Override
    protected void pushEntities() {
        if (this.isAlive()) {
            super.pushEntities();
        }
    }

    @Override
    public boolean displayFireAnimation() {
        return this.isAlive() && super.displayFireAnimation();
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<RemasteredValkyrieQueenEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().transitionLength(0);
            return state.setAndContinue(DEATH_ANIMATION);
        }
        if (this.entityData.get(DATA_THRONE)) {
            if (!this.isBossFight()) {
                return state.setAndContinue(THRONE_IDLE);
            }
            if (this.entityData.get(DATA_THRONE_RISE) > 0) {
                state.getController().transitionLength(0);
                return state.setAndContinue(THRONE_RISE);
            }
        }
        // Both actions have authored anticipation and impact frames on the server clock.
        boolean timed = switch (getActiveActionId()) {
            case "aetherial_dive", "excalibur_ult", "lance_charge", "twin_seraph_cross" -> true;
            default -> false;
        };
        state.getController().transitionLength(timed ? 0 : 5);
        if (this.flashStep != null) {
            return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
        }
        BossAction.ActionStage stage = this.getActiveActionStage();
        if (stage == BossAction.ActionStage.STAGGERED) {
            return state.setAndContinue(RawAnimation.begin().thenLoop("staggered"));
        }
        String actionId = this.getActiveActionId();
        if (!actionId.isEmpty()) {
            return switch (actionId) {
                case "lance_charge" -> state.setAndContinue(RawAnimation.begin().thenPlay("lance_charge").thenLoop("idle"));
                case "excalibur_ult" -> state.setAndContinue(RawAnimation.begin().thenPlay("excalibur_ult").thenLoop("idle"));
                case "aetherial_dive" -> state.setAndContinue(RawAnimation.begin().thenPlay("aetherial_dive").thenLoop("idle"));
                case "lance_combo" -> state.setAndContinue(RawAnimation.begin().thenPlay("lance_combo").thenLoop("idle"));
                case "thunder_orbs" -> state.setAndContinue(RawAnimation.begin().thenPlay("cast_orbs").thenLoop("idle"));
                case "honor_guard" -> state.setAndContinue(RawAnimation.begin().thenLoop("honor_guard"));
                case "honor_counter" -> state.setAndContinue(RawAnimation.begin().thenPlay("honor_counter").thenLoop("idle"));
                case "wing_barrage" -> state.setAndContinue(RawAnimation.begin().thenPlay("wing_barrage").thenLoop("idle"));
                case "spear_boomerang" -> state.setAndContinue(RawAnimation.begin().thenPlay("spear_boomerang").thenLoop("idle"));
                case "ascension_uppercut" -> state.setAndContinue(RawAnimation.begin()
                        .thenPlay(this.isUppercutWhiffed() ? "uppercut_whiff" : "ascension_uppercut").thenLoop("idle"));
                case "cross_sanctum" -> state.setAndContinue(RawAnimation.begin().thenPlay("cross_sanctum").thenLoop("idle"));
                case "twin_seraph_cross" -> state.setAndContinue(RawAnimation.begin().thenPlay("lance_charge").thenLoop("idle"));
                default -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
            };
        }
        if (this.getPhase() >= 2 && this.isNoGravity()) {
            return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
        }
        if (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 0.002) {
            return state.setAndContinue(RawAnimation.begin().thenLoop("walk"));
        }
        return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
    }
}
