package net.xuwu.aetherreforged.entity.slider;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.item.AetherItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.BossActionController;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animation.AnimatableManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Complete native Java port of the BossRush "Legendary Slider" (传奇滑行魔石).
 * Implements all 12 datapack abilities (01..12), non-repeating Phase 1 (8-card) & Phase 2 (15-card) decks,
 * Phase 1 -> Phase 2 arena floor chasm shattering (using authentic Aether Carved Stone),
 * Little Slider invulnerability shield, Final Earthshaker 4-quadrant memory puzzle,
 * Virtual Slider legion sweep, Falling Peristele pillars, and Split-in-Half defeat animation.
 */
public class RemasteredSliderEntity extends RemasteredBossEntity<RemasteredSliderEntity> {
    public static final int VISUAL_ASLEEP = 0;
    public static final int VISUAL_AWAKE = 1;
    public static final int VISUAL_CRITICAL = 2;
    public static final int VISUAL_DEATH_SPLIT = 3;

    public static final int MUSIC_SILENT = 0;
    public static final int MUSIC_PHASE1 = 1;
    public static final int MUSIC_PHASE2 = 2;

    private static final EntityDataAccessor<Integer> DATA_VISUAL_STATE =
            SynchedEntityData.defineId(RemasteredSliderEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELDED =
            SynchedEntityData.defineId(RemasteredSliderEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_SPLIT_TICK =
            SynchedEntityData.defineId(RemasteredSliderEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_VISUAL_YAW =
            SynchedEntityData.defineId(RemasteredSliderEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_MUSIC_STATE =
            SynchedEntityData.defineId(RemasteredSliderEntity.class, EntityDataSerializers.INT);

    private static final DustColorTransitionOptions CYAN_TO_WHITE =
            new DustColorTransitionOptions(new Vector3f(0.212F, 0.633F, 0.744F), new Vector3f(1.0F, 1.0F, 1.0F), 2.0F);
    private static final DustColorTransitionOptions CYAN_TO_RED =
            new DustColorTransitionOptions(new Vector3f(0.212F, 0.633F, 0.744F), new Vector3f(1.0F, 0.0F, 0.0F), 2.0F);
    private static final DustParticleOptions RED_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.0F), 2.0F);
    private static final DustParticleOptions WHITE_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 1.0F, 1.0F), 2.0F);

    private static final Map<Block, Function<BlockState, BlockState>> DUNGEON_BLOCK_CONVERSIONS = Map.ofEntries(
            Map.entry(AetherBlocks.LOCKED_CARVED_STONE.get(), s -> AetherBlocks.CARVED_STONE.get().defaultBlockState()),
            Map.entry(AetherBlocks.LOCKED_SENTRY_STONE.get(), s -> AetherBlocks.SENTRY_STONE.get().defaultBlockState()),
            Map.entry(AetherBlocks.BOSS_DOORWAY_CARVED_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.BOSS_DOORWAY_SENTRY_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.TREASURE_DOORWAY_CARVED_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.TREASURE_DOORWAY_SENTRY_STONE.get(), s -> Blocks.AIR.defaultBlockState())
    );

    // Exact BossRush 4 symmetric 6x6 quadrant centers & block bounds relative to even-centered arena (17.0, 162.0)
    // Source fill ranges: X=9..14 (dx=-8..-3) & X=19..24 (dx=+2..+7), Z=154..159 (dz=-8..-3) & Z=164..169 (dz=+2..+7)
    private static final int[][] QUADRANT_CENTERS = {{-5, -5}, {-5, 5}, {5, -5}, {5, 5}};
    private static final int[][] QUADRANT_BOUNDS = {
            {-8, -3, -8, -3},
            {-8, -3,  2,  7},
            { 2,  7, -8, -3},
            { 2,  7,  2,  7}
    };

    private enum Lifecycle {
        DORMANT, AWAKENING, COMBAT_P1, PHASE2_TRANSITION, COMBAT_P2, DEATH_SPLIT
    }

    private enum AbilityKind {
        NONE,
        SLIDE_MOTION,         // 01 (+06 in P2)
        ROTATING_RAY,         // 02 (+06 red in P2)
        ROLLING_STONES,       // 03
        SUMMON_LITTLE_SLIDERS,// 04
        SKY_SLAM,             // 05
        RAY_LAUNCHERS,        // 07 (P2)
        ENERGY_BALL_BARRAGE,  // 08 (P2)
        MAGIC_CIRCLE_SLAM,    // 09 (P2)
        FINAL_EARTHSHAKER,    // 10 (P2)
        LATERAL_PROPULSION,   // 11 (P2)
        FALLING_PERISTELE     // 12 (P2)
    }

    private static final BossActionController.ActionCallbacks NOOP_CALLBACKS = new BossActionController.ActionCallbacks() {
        @Override public void onActionWindup(BossAction action, int stageTick) {}
        @Override public void onActionActive(BossAction action, int stageTick) {}
        @Override public void onActionRecovery(BossAction action, int stageTick) {}
        @Override public void onActionComplete(BossAction action) {}
    };

    private Lifecycle lifecycle = Lifecycle.DORMANT;
    private int stateTick = 0;

    // Non-repeating deck pools (exact match to BossRush stage1 lock-1..8 & stage2 lock-1..15)
    private final List<Integer> remainingDeck = new ArrayList<>();
    private AbilityKind activeAbility = AbilityKind.NONE;
    private int abilityTick = 0;
    private int abilityDuration = 0;

    // Shared Sliding Sub-State (Ability 01 — also triggered inside 03, 04, 08, 09, 11, 12!)
    private boolean slideTriggerActive = false;
    private boolean currentlySliding = false;
    private Vec3 slideTarget = Vec3.ZERO;
    private int slideAxis = 0; // 0 = X axis, 1 = Z axis
    private int slidePauseTicks = 0;
    private int contactDamageTicks = 0;

    // Ability-specific working state
    private Vec3 slamTarget = Vec3.ZERO;
    private Vec3 lerpStart = Vec3.ZERO;
    private Vec3 lerpEnd = Vec3.ZERO;
    private int energyBallStage = 0;
    private int energyBallStageTick = 0;
    private int ability04StunTicks = 0;
    private final int[] memorySequence = new int[4];
    private final List<SliderConstructEntity> earthshakerFloors = new ArrayList<>();
    private final List<SliderConstructEntity> earthshakerPylons = new ArrayList<>();
    private boolean pitsShattered = false;
    private boolean energyFloorsSolid = false;
    private int lateralStage = 0;
    private int lateralSweepTick = 0;
    private DamageSource pendingDeathSource = null;
    private boolean rewardsDropped = false;
    private boolean restoreMuralState = true;

    // Arena anchor (cached when fight starts if summoned outside dungeon)
    @Nullable
    private Vec3 fallbackArenaCenter;
    private final Map<UUID, Integer> pitFallTimers = new HashMap<>();
    private final List<UUID> activeMinionIds = new ArrayList<>();
    private boolean needMinionResync = false;
    private List<SliderWallMuralEntity> cutsceneMurals = List.of();
    private long cachedVictimsTick = Long.MIN_VALUE;
    private List<LivingEntity> cachedVictims = List.of();

    // Smooth 60-240 FPS client-side yaw interpolation
    private boolean clientYawInit = false;
    private float oClientVisualYaw = 0.0F;
    private float cClientVisualYaw = 0.0F;

    public RemasteredSliderEntity(EntityType<? extends RemasteredSliderEntity> type, Level level) {
        super(type, level, BossEvent.BossBarColor.BLUE);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 420.0)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_VISUAL_STATE, VISUAL_ASLEEP);
        this.entityData.define(DATA_SHIELDED, false);
        this.entityData.define(DATA_SPLIT_TICK, 0);
        this.entityData.define(DATA_VISUAL_YAW, 0.0F);
        this.entityData.define(DATA_MUSIC_STATE, MUSIC_SILENT);
    }

    public int getVisualState() { return this.entityData.get(DATA_VISUAL_STATE); }
    public void setVisualState(int s) { this.entityData.set(DATA_VISUAL_STATE, s); }
    public boolean isShielded() { return this.entityData.get(DATA_SHIELDED); }
    public void setShielded(boolean b) { this.entityData.set(DATA_SHIELDED, b); }
    public int getSplitTick() { return this.entityData.get(DATA_SPLIT_TICK); }
    public void setSplitTick(int t) { this.entityData.set(DATA_SPLIT_TICK, t); }
    public float getVisualYaw() { return this.entityData.get(DATA_VISUAL_YAW); }
    public void setVisualYaw(float y) { this.entityData.set(DATA_VISUAL_YAW, y); }
    public int getMusicState() { return this.entityData.get(DATA_MUSIC_STATE); }
    public void setMusicState(int s) { this.entityData.set(DATA_MUSIC_STATE, s); }
    public float getLerpedVisualYaw(float partialTick) {
        return this.clientYawInit ? Mth.lerp(partialTick, this.oClientVisualYaw, this.cClientVisualYaw) : this.getVisualYaw();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        // Snappy 2-tick smooth glide for high-speed dashes, jumps, and slams (snap if large teleport)
        if (this.tickCount <= 1 || this.distanceToSqr(x, y, z) > 64.0) {
            super.lerpTo(x, y, z, yRot, xRot, 1, teleport);
        } else {
            super.lerpTo(x, y, z, yRot, xRot, 2, teleport);
        }
    }

    @Override
    public void tick() {
        Vec3 before = position();
        super.tick();
        if (level() instanceof ServerLevel server && isAlive() && isBossFight()
                && (lifecycle == Lifecycle.COMBAT_P1 || lifecycle == Lifecycle.COMBAT_P2)) {
            crushObstacles(server, before);
        }
        if (this.level().isClientSide()) {
            if (!this.clientYawInit) {
                this.clientYawInit = true;
                this.oClientVisualYaw = this.cClientVisualYaw = this.getVisualYaw();
            } else {
                this.oClientVisualYaw = this.cClientVisualYaw;
                this.cClientVisualYaw = this.getVisualYaw();
            }
        }
    }

    @Override
    protected void registerCombatActions() {
        // BossRush Slider runs its own 12-ability deck orchestrator directly inside serverBossTick().
    }

    @Override
    protected boolean usesCustomBossHud() { return true; }

    @Override
    public ModNetworking.BossTheme getBossTheme() { return ModNetworking.BossTheme.BRONZE; }

    @Override
    public String getSecondaryBarLabelKey() { return "hud.aether_reforged.slider_poise"; }

    @Override
    public float getBaseSecondaryBarMax() { return 100.0F; }

    @Override
    public float getPhaseTwoThreshold() { return 0.0F; } // Phase 2 triggers upon depleting Phase 1 HP bar!

    @Override
    protected Component generateDefaultBossName() {
        return Component.translatable("entity.aether_reforged.remastered_slider.bossbar");
    }

    @Override
    protected void onEnterPhaseTwo() {}

    @Override
    protected void onSecondaryBarDepleted() {}

    @Override
    protected void onDropBossRewards(DamageSource source) {
        if (this.rewardsDropped) return;
        this.rewardsDropped = true;
        this.spawnAtLocation(new ItemStack(AetherItems.BRONZE_DUNGEON_KEY.get()));
        this.spawnAtLocation(new ItemStack(ModRegistries.BRONZE_CORE_SHARD.get(), 1 + this.random.nextInt(2)));
    }

    private Vec3 arenaCenter() {
        if (this.getDungeon() != null) {
            return this.getDungeon().originCoordinates();
        }
        if (this.fallbackArenaCenter == null) {
            this.fallbackArenaCenter = this.position();
        }
        return this.fallbackArenaCenter;
    }

    // The attack controller uses setPos. Sweep the body between ticks so fast slides cannot skip a wall.
    private void crushObstacles(ServerLevel server, Vec3 before) {
        if (!net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(server, this)) return;
        Vec3 end = position();
        if (before.distanceToSqr(end) > 64.0) before = end; // do not cut through a teleport
        double half = getBbWidth() * .5 + .001;
        double height = getBbHeight() + .001;
        int floor = hasDungeonArena() ? Mth.floor(arenaFloorY()) : server.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = Math.max(floor, Mth.floor(Math.min(before.y, end.y) + .001));
        int maxY = Mth.floor(Math.max(before.y, end.y) + height);
        int maxX = Mth.floor(Math.max(before.x, end.x) + half);
        int maxZ = Mth.floor(Math.max(before.z, end.z) + half);
        for (int x = Mth.floor(Math.min(before.x, end.x) - half); x <= maxX; x++) {
            for (int z = Mth.floor(Math.min(before.z, end.z) - half); z <= maxZ; z++) {
                if (!server.hasChunkAt(pos.set(x, minY, z))) continue;
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = server.getBlockState(pos);
                    if (state.isAir() || state.liquid() || state.hasBlockEntity()
                            || state.getDestroySpeed(server, pos) < 0 || !state.canEntityDestroy(server, pos, this)) continue;
                    AABB contact = new AABB(x - half, y - height, z - half, x + 1 + half, y + 1, z + 1 + half);
                    if (!contact.contains(before) && !contact.contains(end) && contact.clip(before, end).isEmpty()) continue;
                    if (net.minecraftforge.event.ForgeEventFactory.onEntityDestroyBlock(this, pos, state)) server.destroyBlock(pos, true, this);
                }
            }
        }
    }

    private double arenaFloorY() {
        Vec3 c = arenaCenter();
        return Math.floor(c.y);
    }

    private boolean hasDungeonArena() {
        return this.getDungeon() != null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.lifecycle == Lifecycle.DORMANT) {
            if (!this.level().isClientSide()) {
                beginAwakening(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (this.lifecycle == Lifecycle.AWAKENING
                || this.lifecycle == Lifecycle.PHASE2_TRANSITION
                || this.lifecycle == Lifecycle.DEATH_SPLIT) {
            return false;
        }
        if (this.isShielded()) {
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.5F);
            if (source.getEntity() instanceof Player p && !this.level().isClientSide()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_kill_minions"), true);
            }
            return false;
        }

        float finalDmg = protectedDamage(source, amount, net.xuwu.aetherreforged.core.AetherReforgedConfig.SLIDER);
        if (finalDmg <= 0) return false;
        if (this.lifecycle == Lifecycle.DORMANT) {
            if (!(source.getEntity() instanceof Player player)) return false;
            if (!level().isClientSide()) beginAwakening(player);
            return true;
        }

        // Intercept lethal hit in Phase 1 -> launch BossRush Phase 2 Transition!
        if (this.lifecycle == Lifecycle.COMBAT_P1 && this.getHealth() - finalDmg <= 1.0F) {
            this.setHealth(1.0F);
            if (!this.level().isClientSide()) {
                beginPhaseTwoCutscene();
            }
            return true;
        }

        // Intercept lethal hit in Phase 2 -> launch BossRush Split-in-Half Death Cutscene!
        if (this.lifecycle == Lifecycle.COMBAT_P2 && this.getHealth() - finalDmg <= 1.0F) {
            this.setHealth(1.0F);
            if (!this.level().isClientSide()) {
                this.pendingDeathSource = source;
                beginDeathSplitCutscene();
            }
            return true;
        }

        return super.hurt(source, finalDmg);
    }

    private void beginAwakening(@Nullable Player triggerPlayer) {
        if (this.lifecycle != Lifecycle.DORMANT) return;
        this.fallbackArenaCenter = this.position();
        this.startBossEncounter(triggerPlayer);
        this.lifecycle = Lifecycle.AWAKENING;
        this.stateTick = 0;
        this.setVisualState(VISUAL_ASLEEP);
        this.setPhase(1);
        this.setMusicState(MUSIC_PHASE1);
        this.bossEvent.setColor(BossEvent.BossBarColor.BLUE);
        this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_6);
        this.setHealth(this.getMaxHealth());
        if (this.level() instanceof ServerLevel sl && hasDungeonArena()) {
            setFourQuadrantFloor(sl, AetherBlocks.LOCKED_CARVED_STONE.get().defaultBlockState(), false);
            this.pitsShattered = false;
        }
    }

    private void beginPhaseTwoCutscene() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        clearActiveAbilities(sl);
        this.actionController.reset();
        this.lifecycle = Lifecycle.PHASE2_TRANSITION;
        this.stateTick = 0;
        // Stop Phase 1 music immediately so AetherMusicManager smoothly fades it out during the cutscene!
        this.setMusicState(MUSIC_SILENT);
        this.lerpStart = this.position();
        this.lerpEnd = new Vec3(arenaCenter().x, arenaFloorY() + 9.5, arenaCenter().z);
        this.setShielded(false);
        for (Player p : getArenaPlayers()) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 185, 4, false, false));
        }
    }

    private void beginDeathSplitCutscene() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        clearActiveAbilities(sl);
        this.actionController.reset();
        this.lifecycle = Lifecycle.DEATH_SPLIT;
        this.stateTick = 0;
        this.setMusicState(MUSIC_SILENT);
        this.setVisualState(VISUAL_DEATH_SPLIT);
        setWallMuralState(sl, VISUAL_ASLEEP);
        this.setSplitTick(1);
        this.setShielded(false);
        this.bossEvent.setProgress(0.0F);
        this.bossEvent.setVisible(false);
        if (hasDungeonArena()) {
            setFourQuadrantFloor(sl, AetherBlocks.CARVED_STONE.get().defaultBlockState(), false);
            this.pitsShattered = false;
            this.energyFloorsSolid = false;
        }
    }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide() && this.lifecycle == Lifecycle.DORMANT && this.isAlive()) {
            return;
        }
        super.aiStep();
    }

    @Override
    protected void serverBossTick() {
        // Advance actionController so stun/paralysis timers (e.g. post-Ability 08 overheat) count down cleanly
        this.actionController.tick(NOOP_CALLBACKS);
        super.serverBossTick();
        if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) return;
        if (this.restoreMuralState) {
            this.restoreMuralState = false;
            int state = muralState();
            if (state != VISUAL_ASLEEP) setWallMuralState(sl, state);
        }

        // Keep boss clean & stable
        this.setDeltaMovement(Vec3.ZERO);
        this.setYRot(this.getVisualYaw());
        this.yBodyRot = this.getVisualYaw();
        this.yHeadRot = this.getVisualYaw();

        // Lava moat / pit rescue runs across the whole 40x40 BossRush hall (matching fall_testfor.mcfunction)
        if (hasDungeonArena() && !this.energyFloorsSolid && this.lifecycle != Lifecycle.DEATH_SPLIT) {
            tickPitFallRescue(sl);
        }

        // Give arena players fire resistance like BossRush (and dust under Slider when floating over Phase 2 pits!)
        if (this.isBossFight()) {
            if (this.tickCount % 40 == 0) {
                for (Player p : getArenaPlayers()) {
                    p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 80, 0, false, false));
                }
            }
            if (this.pitsShattered && sl.isEmptyBlock(this.blockPosition().below())) {
                sl.sendParticles(RED_DUST, this.getX(), this.getY() + 0.1, this.getZ(), 4, 0.7, 0.05, 0.7, 0.0);
            }
        }

        switch (this.lifecycle) {
            case DORMANT -> {
                if (hasAssignedOpponent()) {
                    beginAwakening(null);
                    return;
                }
                this.setVisualState(VISUAL_ASLEEP);
                this.bossEvent.setVisible(false);
            }
            case AWAKENING -> tickAwakening(sl);
            case COMBAT_P1, COMBAT_P2 -> tickCombat(sl);
            case PHASE2_TRANSITION -> tickPhaseTwoCutscene(sl);
            case DEATH_SPLIT -> tickDeathSplitCutscene(sl);
        }
    }

    private void tickAwakening(ServerLevel sl) {
        this.stateTick++;
        if (this.stateTick == 8) {
            this.playSound(SoundEvents.WARDEN_EMERGE, 2.0F, 1.5F);
        }
        if (this.stateTick >= 10 && this.stateTick <= 35 && this.stateTick % 5 == 0) {
            sl.sendParticles(CYAN_TO_WHITE, this.getX(), this.getY() + 1.0, this.getZ(), 18, 1.2, 0.8, 1.2, 0.0);
        }
        if (this.stateTick == 65) {
            this.playSound(SoundEvents.WITHER_SPAWN, 1.6F, 1.0F);
            this.setVisualState(VISUAL_AWAKE);
            setWallMuralState(sl, VISUAL_AWAKE);
            ModNetworking.broadcastCameraShake(sl, this.position(), 0.75F, 16);
        }
        if (this.stateTick >= 95) {
            this.lifecycle = Lifecycle.COMBAT_P1;
            this.stateTick = 0;
            this.remainingDeck.clear();
            this.activeAbility = AbilityKind.NONE;
            selectNextAbilityFromDeck(sl);
        }
    }

    private void tickPhaseTwoCutscene(ServerLevel sl) {
        this.stateTick++;
        // Smooth eased float up to center (ticks 1..50)
        if (this.stateTick <= 50) {
            double t = smoothstep(this.stateTick / 50.0);
            Vec3 pos = this.lerpStart.lerp(this.lerpEnd, t);
            this.setPos(pos.x, pos.y, pos.z);
        }
        // Converging energy streams from the 35 wall murals into the Slider (matching BossRush start.mcfunction:31-34!)
        if (this.stateTick == 55 || this.stateTick == 80 || this.stateTick == 105 || this.stateTick == 130) {
            this.playSound(SoundEvents.WARDEN_DIG, 2.0F, 0.5F);
            ModNetworking.broadcastCameraShake(sl, this.position(), 0.45F, 10);
        }
        if (this.stateTick >= 55 && this.stateTick <= 138) {
            if (this.stateTick == 55 || this.cutsceneMurals.isEmpty()) {
                this.cutsceneMurals = getArenaWallMurals(sl);
            }
            double progress = smoothstep(((this.stateTick - 55) % 24) / 24.0);
            List<SliderWallMuralEntity> murals = this.cutsceneMurals;
            Vec3 bossMid = this.position().add(0, 1.0, 0);
            if (!murals.isEmpty()) {
                int stride = Math.max(1, murals.size() / 10);
                int offset = this.stateTick % stride;
                for (int i = offset; i < murals.size(); i += stride) {
                    SliderWallMuralEntity m = murals.get(i);
                    if (m.isRemoved()) continue;
                    Vec3 pt = m.position().lerp(bossMid, progress);
                    sl.sendParticles(CYAN_TO_RED, pt.x, pt.y, pt.z, 2, 0.12, 0.12, 0.12, 0.0);
                }
            } else {
                Vec3 c = arenaCenter();
                for (int[] q : QUADRANT_CENTERS) {
                    Vec3 corner = new Vec3(c.x + q[0] * 1.6, arenaFloorY() + 1.0, c.z + q[1] * 1.6);
                    Vec3 pt = corner.lerp(bossMid, progress);
                    sl.sendParticles(CYAN_TO_RED, pt.x, pt.y, pt.z, 3, 0.15, 0.15, 0.15, 0.0);
                }
            }
        } else if (this.stateTick == 139 && !this.cutsceneMurals.isEmpty()) {
            this.cutsceneMurals = List.of();
        }
        // Tick 140: Crimson Explosion + Flip all 35 Wall Murals Crimson + Shatter 4 Quadrant Pits + Full Phase 2 HP Refill!
        if (this.stateTick == 140) {
            this.playSound(SoundEvents.GENERIC_EXPLODE, 2.0F, 0.85F);
            ModNetworking.broadcastCameraShake(sl, this.position(), 1.2F, 24);
            this.setPhase(2);
            this.setVisualState(VISUAL_CRITICAL);
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
            this.setHealth(this.getMaxHealth());
            setWallMuralState(sl, VISUAL_CRITICAL);
            if (hasDungeonArena()) {
                setFourQuadrantFloor(sl, Blocks.AIR.defaultBlockState(), true);
                this.pitsShattered = true;
            }
            sl.sendParticles(RED_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 80, 1.8, 1.8, 1.8, 0.0);
        }
        // Accelerated slam straight back down onto center (ticks 155..165)
        if (this.stateTick >= 155 && this.stateTick <= 165) {
            double u = (this.stateTick - 155) / 10.0;
            double t = u * u;
            double y = (arenaFloorY() + 9.5) * (1.0 - t) + arenaFloorY() * t;
            this.setPos(arenaCenter().x, y, arenaCenter().z);
            if (this.stateTick == 165) {
                this.playSound(SoundEvents.GENERIC_EXPLODE, 1.8F, 0.5F);
                spawnImpactWave(sl, new Vec3(this.getX(), arenaFloorY() + 0.015, this.getZ()), false, scaledDamage(4.0F));
            }
        }
        if (this.stateTick >= 180) {
            this.lifecycle = Lifecycle.COMBAT_P2;
            this.stateTick = 0;
            // Launch Phase 2 music right after the Phase 2 transition animation completes!
            this.setMusicState(MUSIC_PHASE2);
            this.remainingDeck.clear();
            this.activeAbility = AbilityKind.NONE;
            selectNextAbilityFromDeck(sl);
        }
    }

    private void tickDeathSplitCutscene(ServerLevel sl) {
        this.bossEvent.setProgress(0.0F);
        this.bossEvent.setVisible(false);
        this.stateTick++;
        this.setSplitTick(this.stateTick);
        if (this.stateTick >= 4 && this.stateTick <= 24 && this.stateTick % 4 == 0) {
            this.playSound(SoundEvents.WARDEN_DIG, 1.8F, 0.5F);
        }
        if (this.stateTick == 80) {
            this.playSound(SoundEvents.STONE_BREAK, 2.0F, 1.0F);
            sl.sendParticles(WHITE_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 35, 0.5, 0.6, 0.5, 0.0);
            this.onDropBossRewards(this.pendingDeathSource != null ? this.pendingDeathSource : this.damageSources().generic());
        }
        if (this.stateTick == 95) {
            this.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.6F, 1.0F);
            for (Player p : getArenaPlayers()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_defeated"), true);
            }
        }
        if (this.stateTick >= 102) {
            DamageSource src = this.pendingDeathSource != null ? this.pendingDeathSource : this.damageSources().generic();
            this.setHealth(0.0F);
            this.die(src);
            this.discard();
        }
    }

    private void tickCombat(ServerLevel sl) {
        LivingEntity target = acquireTarget();
        if (target == null) {
            return;
        }
        if (this.contactDamageTicks > 0) {
            this.contactDamageTicks--;
            dealSliderContactDamage(sl, scaledDamage(6.0F));
        }
        if (this.slideTriggerActive || this.currentlySliding) {
            tickAxialSlide(sl, target);
        }

        // Track living Little Sliders -> invulnerable shield status (Ability 04)
        boolean anyMinionsAlive = hasActiveLittleSliders(sl);
        this.setShielded(anyMinionsAlive);
        if (anyMinionsAlive && this.tickCount % 20 == 0) {
            for (Player p : getArenaPlayers()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_kill_minions"), true);
            }
        }

        if (this.activeAbility == AbilityKind.NONE) {
            selectNextAbilityFromDeck(sl);
            return;
        }

        this.abilityTick++;
        switch (this.activeAbility) {
            case SLIDE_MOTION -> tickAbility01SlideMotion(sl);
            case ROTATING_RAY -> tickAbility02RotatingRay(sl);
            case ROLLING_STONES -> tickAbility03RollingStones(sl);
            case SUMMON_LITTLE_SLIDERS -> tickAbility04LittleSliders(sl, anyMinionsAlive);
            case SKY_SLAM -> tickAbility05SkySlam(sl, target);
            case RAY_LAUNCHERS -> tickAbility07RayLaunchers(sl);
            case ENERGY_BALL_BARRAGE -> tickAbility08EnergyBalls(sl);
            case MAGIC_CIRCLE_SLAM -> tickAbility09MagicCircle(sl, target);
            case FINAL_EARTHSHAKER -> tickAbility10FinalEarthshaker(sl);
            case LATERAL_PROPULSION -> tickAbility11LateralPropulsion(sl);
            case FALLING_PERISTELE -> tickAbility12Peristele(sl);
            default -> {}
        }

        if (this.abilityTick >= this.abilityDuration) {
            finishCurrentAbility(sl);
        }
    }

    private void selectNextAbilityFromDeck(ServerLevel sl) {
        boolean p2 = (this.lifecycle == Lifecycle.COMBAT_P2);
        if (this.remainingDeck.isEmpty()) {
            int count = p2 ? 15 : 8;
            for (int i = 1; i <= count; i++) {
                this.remainingDeck.add(i);
            }
        }
        int idx = this.combatRandom.nextInt(this.remainingDeck.size());
        int card = this.remainingDeck.remove(idx);

        this.abilityTick = 0;
        this.slideTriggerActive = false;
        this.currentlySliding = false;
        this.slidePauseTicks = 0;

        switch (card) {
            case 1, 7 -> {
                this.activeAbility = AbilityKind.SLIDE_MOTION;
                this.abilityDuration = p2 ? 230 : 260;
            }
            case 2, 9 -> {
                this.activeAbility = AbilityKind.ROTATING_RAY;
                this.abilityDuration = p2 ? 145 : 165;
            }
            case 3, 6 -> {
                this.activeAbility = AbilityKind.ROLLING_STONES;
                this.abilityDuration = p2 ? 145 : 165;
            }
            case 4 -> {
                this.activeAbility = AbilityKind.SUMMON_LITTLE_SLIDERS;
                this.abilityDuration = p2 ? 480 : 510;
                this.ability04StunTicks = 0;
            }
            case 5, 8 -> {
                this.activeAbility = AbilityKind.SKY_SLAM;
                this.abilityDuration = p2 ? 135 : 155;
            }
            case 10 -> {
                this.activeAbility = AbilityKind.RAY_LAUNCHERS;
                this.abilityDuration = 510;
            }
            case 11 -> {
                this.activeAbility = AbilityKind.ENERGY_BALL_BARRAGE;
                this.abilityDuration = 310;
                this.energyBallStage = 0;
                this.energyBallStageTick = 0;
            }
            case 12 -> {
                this.activeAbility = AbilityKind.MAGIC_CIRCLE_SLAM;
                this.abilityDuration = 355;
            }
            case 13 -> {
                this.activeAbility = AbilityKind.FINAL_EARTHSHAKER;
                this.abilityDuration = 475;
            }
            case 14 -> {
                this.activeAbility = AbilityKind.LATERAL_PROPULSION;
                this.abilityDuration = 500;
                this.lateralStage = 0;
                this.lateralSweepTick = 0;
            }
            case 15 -> {
                this.activeAbility = AbilityKind.FALLING_PERISTELE;
                this.abilityDuration = 385;
            }
            default -> {
                this.activeAbility = AbilityKind.SLIDE_MOTION;
                this.abilityDuration = 220;
            }
        }
    }

    private void finishCurrentAbility(ServerLevel sl) {
        this.slideTriggerActive = false;
        this.currentlySliding = false;
        this.ability04StunTicks = 0;
        this.actionController.reset();
        if (this.energyFloorsSolid && hasDungeonArena()) {
            setFourQuadrantFloor(sl, this.pitsShattered ? Blocks.AIR.defaultBlockState()
                    : AetherBlocks.LOCKED_CARVED_STONE.get().defaultBlockState(), false);
            this.energyFloorsSolid = false;
        }
        this.earthshakerFloors.clear();
        this.earthshakerPylons.clear();
        this.activeAbility = AbilityKind.NONE;
        this.abilityTick = 0;
    }

    // =========================================================================
    // ABILITY 01 (+06): Axial Cardinal Slide Motion (滑行冲撞)
    // =========================================================================
    private void tickAbility01SlideMotion(ServerLevel sl) {
        if (this.abilityTick == 15) {
            this.slideTriggerActive = true;
        }
        if (this.abilityTick == this.abilityDuration - 20) {
            this.slideTriggerActive = false;
        }
    }

    private void tickAxialSlide(ServerLevel sl, LivingEntity target) {
        if (!this.currentlySliding) {
            if (this.slidePauseTicks > 0) {
                this.slidePauseTicks--;
                return;
            }
            if (!this.slideTriggerActive) return;

            // Choose X or Z axis aligned toward target (like 01.mcfunction!)
            double dx = Math.abs(target.getX() - this.getX());
            double dz = Math.abs(target.getZ() - this.getZ());
            if (dx < 1.5 && dz >= 1.5) {
                this.slideAxis = 1; // already aligned on X -> rush along Z
            } else if (dz < 1.5 && dx >= 1.5) {
                this.slideAxis = 0; // already aligned on Z -> rush along X
            } else {
                this.slideAxis = this.combatRandom.nextBoolean() ? 0 : 1;
            }
            Vec3 c = arenaCenter();
            double tx = (this.slideAxis == 0) ? clamp(target.getX(), c.x - 11.5, c.x + 11.5) : this.getX();
            double tz = (this.slideAxis == 1) ? clamp(target.getZ(), c.z - 11.5, c.z + 11.5) : this.getZ();
            this.slideTarget = new Vec3(tx, arenaFloorY(), tz);
            this.currentlySliding = true;
            this.playSound(SoundEvents.GRINDSTONE_USE, 1.6F, 0.6F);
        }

        // Dynamic tracking along chosen axis (matches 01-control-total B-move mode!)
        Vec3 c = arenaCenter();
        if (this.slideAxis == 0) {
            this.slideTarget = new Vec3(clamp(target.getX(), c.x - 11.5, c.x + 11.5), arenaFloorY(), this.getZ());
        } else {
            this.slideTarget = new Vec3(this.getX(), arenaFloorY(), clamp(target.getZ(), c.z - 11.5, c.z + 11.5));
        }

        Vec3 delta = new Vec3(this.slideTarget.x - this.getX(), 0.0, this.slideTarget.z - this.getZ());
        double dist = delta.length();
        double speed = (this.getPhase() >= 2) ? 0.78 : 0.70;
        this.contactDamageTicks = 12;

        // Ability 12 interaction: stop slide immediately if hitting a grounded Falling Peristele pillar!
        if (isBlockedByPeristele(sl, delta.normalize())) {
            this.currentlySliding = false;
            this.slidePauseTicks = 14;
            this.playSound(SoundEvents.STONE_BREAK, 1.2F, 0.7F);
            return;
        }

        if (dist <= 0.85) {
            this.setPos(this.slideTarget.x, arenaFloorY(), this.slideTarget.z);
            this.currentlySliding = false;
            this.slidePauseTicks = 14;
            // Phase 2 Ability 06 synergy: occasional quick crimson cross laser flash on sharp halt!
            if (this.getPhase() >= 2 && this.activeAbility == AbilityKind.SLIDE_MOTION && this.combatRandom.nextFloat() < 0.45F) {
                spawnQuickCrimsonCross(sl);
            }
        } else {
            Vec3 step = delta.normalize().scale(speed);
            double nx = clamp(this.getX() + step.x, c.x - 11.8, c.x + 11.8);
            double nz = clamp(this.getZ() + step.z, c.z - 11.8, c.z + 11.8);
            this.setPos(nx, arenaFloorY(), nz);
        }
    }

    private boolean isBlockedByPeristele(ServerLevel sl, Vec3 dir) {
        Vec3 ahead = this.position().add(dir.scale(1.6));
        List<SliderConstructEntity> pillars = sl.getEntitiesOfClass(SliderConstructEntity.class,
                new AABB(ahead.x - 1.5, ahead.y - 1.0, ahead.z - 1.5, ahead.x + 1.5, ahead.y + 3.5, ahead.z + 1.5),
                SliderConstructEntity::isSolidPeristele);
        return !pillars.isEmpty();
    }

    private void spawnQuickCrimsonCross(ServerLevel sl) {
        Vec3 origin = this.position().add(0.0, 1.0, 0.0);
        for (float yaw : new float[]{0.0F, 90.0F}) {
            SliderConstructEntity ray = SliderConstructEntity.create(sl, this,
                    SliderConstructEntity.ConstructKind.RED_RAY, origin, 8, scaledDamage(6.0F));
            ray.setVisualYaw(yaw);
            ray.setScale(18.0F, 0.0F, 0.0F);
            sl.addFreshEntity(ray);
        }
    }

    // =========================================================================
    // ABILITY 02 (+06): 4-Way Rotating Laser (旋转激光 — 蓝/红)
    // =========================================================================
    private void tickAbility02RotatingRay(ServerLevel sl) {
        if (this.abilityTick == 3) {
            this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2.0F, 1.0F);
        }
        if (this.abilityTick >= 2 && this.abilityTick <= 20) {
            sl.sendParticles(this.getPhase() >= 2 ? RED_DUST : CYAN_TO_WHITE,
                    this.getX(), this.getY() + 1.0, this.getZ(), 10, 1.0, 1.0, 1.0, 0.0);
        }
        if (this.abilityTick == 21) {
            SliderConstructEntity.ConstructKind kind = this.getPhase() >= 2
                    ? SliderConstructEntity.ConstructKind.RED_RAY
                    : SliderConstructEntity.ConstructKind.BLUE_RAY;
            float sweepSpeed = this.getPhase() >= 2 ? 2.0F : 4.0F;
            Vec3 origin = this.position().add(0.0, 1.0, 0.0);
            for (int i = 0; i < 2; i++) {
                SliderConstructEntity ray = SliderConstructEntity.create(sl, this, kind, origin, 111, scaledDamage(6.0F));
                ray.setVisualYaw(this.getVisualYaw() + i * 90.0F);
                ray.setYawSpeedDeg(sweepSpeed);
                ray.setVisualState(i == 0 ? 1 : 0); // first ray rotates Boss visual yaw synchronously
                ray.setScale(18.0F, 0.0F, 0.0F);
                sl.addFreshEntity(ray);
            }
        }
    }

    // =========================================================================
    // ABILITY 03: Rolling Stones Row (召唤滚石)
    // =========================================================================
    private void tickAbility03RollingStones(ServerLevel sl) {
        if (this.abilityTick == 10) this.slideTriggerActive = true;
        if (this.abilityTick == 38) this.slideTriggerActive = false;
        if (this.abilityTick == 30) {
            for (Player p : getArenaPlayers()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_rolling_stones"), true);
            }
        }
        if (this.abilityTick == 40) {
            Vec3 c = arenaCenter();
            double fy = arenaFloorY();
            int side = this.combatRandom.nextInt(4); // 0=N, 1=S, 2=W, 3=E
            int jitter = this.combatRandom.nextInt(3) - 1;
            Vec3 dir;
            float yaw;
            switch (side) {
                case 0 -> { dir = new Vec3(0, 0, 1); yaw = 0.0F; }
                case 1 -> { dir = new Vec3(0, 0, -1); yaw = 180.0F; }
                case 2 -> { dir = new Vec3(1, 0, 0); yaw = -90.0F; }
                default -> { dir = new Vec3(-1, 0, 0); yaw = 90.0F; }
            }
            Vec3 lat = new Vec3(-dir.z, 0.0, dir.x);
            for (int off = -12; off <= 12; off += 3) {
                Vec3 start = new Vec3(
                        c.x - dir.x * 13.0 + lat.x * (off + jitter),
                        fy - 10.0,
                        c.z - dir.z * 13.0 + lat.z * (off + jitter));
                SliderConstructEntity stone = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.ROLLING_STONE, start, 86, scaledDamage(5.0F));
                stone.setMoveDir(dir);
                stone.setVisualYaw(yaw);
                stone.setVisualState(this.getPhase() >= 2 ? 1 : 0);
                stone.setScale(1.15F, 1.15F, 1.15F);
                sl.addFreshEntity(stone);
            }
        }
    }

    // =========================================================================
    // ABILITY 04: Summon 7 Little Sliders + Invulnerability Shield (召唤小魔石)
    // =========================================================================
    private void tickAbility04LittleSliders(ServerLevel sl, boolean anyMinionsAlive) {
        if (this.abilityTick == 20) {
            Vec3 c = arenaCenter();
            double fy = arenaFloorY();
            for (int i = 0; i < 7; i++) {
                double rx = c.x + (this.combatRandom.nextDouble() - 0.5) * 18.0;
                double rz = c.z + (this.combatRandom.nextDouble() - 0.5) * 18.0;
                LittleSliderEntity minion = ModRegistries.LITTLE_SLIDER.get().create(sl);
                if (minion != null) {
                    minion.setPos(rx, fy + 13.0, rz);
                    minion.bindToBoss(this.getUUID(), fy, this.getPhase() >= 2);
                    if (hasAssignedOpponent()) minion.setTarget(getTarget());
                    sl.addFreshEntity(minion);
                    this.activeMinionIds.add(minion.getUUID());
                }
            }
            this.slideTriggerActive = true;
            this.setShielded(true);
            this.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.5F, 0.85F);
        }
        // Clearing all 7 Little Sliders early shatters the Boss's invulnerability shield and paralyzes it for 5 seconds!
        if (this.ability04StunTicks > 0) {
            this.slideTriggerActive = false;
            this.currentlySliding = false;
            this.contactDamageTicks = 0;
            if (this.ability04StunTicks % 10 == 0) {
                sl.sendParticles(ParticleTypes.SMOKE,
                        this.getX(), this.getY() + 1.8, this.getZ(), 5, 0.7, 0.3, 0.7, 0.02);
                sl.sendParticles(this.getPhase() >= 2 ? RED_DUST : CYAN_TO_WHITE,
                        this.getX(), this.getY() + 1.1, this.getZ(), 4, 0.9, 0.6, 0.9, 0.0);
            }
            this.ability04StunTicks--;
            if (this.ability04StunTicks <= 0) {
                this.abilityTick = this.abilityDuration;
            }
            return;
        }
        if (this.abilityTick > 35 && !anyMinionsAlive) {
            this.ability04StunTicks = 100;
            this.abilityDuration = Math.max(this.abilityDuration, this.abilityTick + 102);
            this.slideTriggerActive = false;
            this.currentlySliding = false;
            this.contactDamageTicks = 0;
            this.setShielded(false);
            this.actionController.triggerStagger(100, true);
            this.playSound(SoundEvents.GLASS_BREAK, 1.8F, 0.75F);
            this.playSound(SoundEvents.BEACON_DEACTIVATE, 1.8F, 0.55F);
            ModNetworking.broadcastCameraShake(sl, this.position(), 0.75F, 14);
            sl.sendParticles(this.getPhase() >= 2 ? RED_DUST : CYAN_TO_WHITE,
                    this.getX(), this.getY() + 1.1, this.getZ(), 40, 1.2, 1.0, 1.2, 0.0);
            for (Player p : getArenaPlayers()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_shield_broken"), true);
            }
            return;
        }
        if (this.abilityTick == this.abilityDuration - 15) {
            this.slideTriggerActive = false;
        }
    }

    // =========================================================================
    // ABILITY 05: High-Altitude Targeted Sky Slam + Shockwave Ring (下砸)
    // =========================================================================
    private void tickAbility05SkySlam(ServerLevel sl, LivingEntity target) {
        double fy = arenaFloorY();
        Vec3 c = arenaCenter();
        if (this.abilityTick == 15) {
            this.slamTarget = new Vec3(
                    clamp(target.getX(), c.x - 10.5, c.x + 10.5),
                    fy,
                    clamp(target.getZ(), c.z - 10.5, c.z + 10.5));
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(this.getX(), fy + 10.0, this.getZ());
        } else if (this.abilityTick > 15 && this.abilityTick <= 35) {
            // Smooth eased rise +10 blocks
            double t = smoothstep((this.abilityTick - 15) / 20.0);
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, t);
            this.setPos(p.x, p.y, p.z);
        } else if (this.abilityTick == 36) {
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(this.slamTarget.x, fy + 10.0, this.slamTarget.z);
        } else if (this.abilityTick > 36 && this.abilityTick <= 62) {
            // Smooth eased glide above target
            double t = smoothstep((this.abilityTick - 36) / 26.0);
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, t);
            this.setPos(p.x, p.y, p.z);
            if (this.abilityTick % 4 == 0) {
                sl.sendParticles(this.getPhase() >= 2 ? RED_DUST : CYAN_TO_WHITE,
                        this.slamTarget.x, fy + 0.2, this.slamTarget.z, 8, 1.0, 0.1, 1.0, 0.0);
            }
        } else if (this.abilityTick >= 85 && this.abilityTick <= 93) {
            // Accelerating plunge straight down!
            double u = (this.abilityTick - 85) / 8.0;
            double t = u * u;
            double y = (fy + 10.0) * (1.0 - t) + fy * t;
            this.setPos(this.slamTarget.x, y, this.slamTarget.z);
            if (this.abilityTick == 93) {
                this.playSound(SoundEvents.GENERIC_EXPLODE, 2.0F, 0.5F);
                ModNetworking.broadcastCameraShake(sl, this.position(), 1.0F, 18);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, AetherBlocks.CARVED_STONE.get().defaultBlockState()),
                        this.getX(), fy + 0.5, this.getZ(), 120, 1.2, 0.3, 1.2, 0.18);
                for (LivingEntity p : getArenaVictims()) {
                    if (p.distanceToSqr(this.getX(), fy + 0.8, this.getZ()) <= 2.4 * 2.4) {
                        p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().fall().typeHolder(), this, this), scaledDamage(10.0F));
                    }
                }
                spawnImpactWave(sl, new Vec3(this.getX(), fy + 0.015, this.getZ()), false, scaledDamage(4.0F));
            }
        }
    }

    // =========================================================================
    // ABILITY 07 (Phase 2): Floating Ray Launcher Waves (浮空激光器阵列)
    // =========================================================================
    private void tickAbility07RayLaunchers(ServerLevel sl) {
        Vec3 c = arenaCenter();
        double fy = arenaFloorY();
        if (this.abilityTick == 10) {
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(c.x, fy + 9.5, c.z);
        } else if (this.abilityTick > 10 && this.abilityTick <= 40) {
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, smoothstep((this.abilityTick - 10) / 30.0));
            this.setPos(p.x, p.y, p.z);
        }
        if (this.abilityTick >= 80 && this.abilityTick <= 430 && this.abilityTick % 4 == 0) {
            sl.sendParticles(RED_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 8, 1.1, 1.1, 1.1, 0.0);
        }
        if (this.abilityTick == 90 || this.abilityTick == 170 || this.abilityTick == 250
                || this.abilityTick == 330 || this.abilityTick == 410) {
            int[] lanes = {-10, -5, 0, 5, 10};
            for (int i = 0; i < 4; i++) {
                int side = this.combatRandom.nextInt(4);
                int lane = lanes[this.combatRandom.nextInt(lanes.length)] + (this.combatRandom.nextInt(3) - 1);
                Vec3 dir;
                float yaw;
                switch (side) {
                    case 0 -> { dir = new Vec3(0, 0, -1); yaw = 0.0F; }
                    case 1 -> { dir = new Vec3(0, 0, 1); yaw = 180.0F; }
                    case 2 -> { dir = new Vec3(-1, 0, 0); yaw = 90.0F; }
                    default -> { dir = new Vec3(1, 0, 0); yaw = -90.0F; }
                }
                Vec3 lat = new Vec3(-dir.z, 0.0, dir.x);
                Vec3 start = new Vec3(c.x - dir.x * 14.0 + lat.x * lane, fy - 9.0, c.z - dir.z * 14.0 + lat.z * lane);
                SliderConstructEntity launcher = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.RAY_LAUNCHER, start, 202, scaledDamage(4.0F));
                launcher.setMoveDir(dir);
                launcher.setVisualYaw(yaw);
                launcher.setScale(1.5F, 1.5F, 1.5F);
                sl.addFreshEntity(launcher);
            }
        }
        if (this.abilityTick == 450) {
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(c.x, fy, c.z);
        } else if (this.abilityTick > 450 && this.abilityTick <= 475) {
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, smoothstep((this.abilityTick - 450) / 25.0));
            this.setPos(p.x, p.y, p.z);
        }
    }

    // =========================================================================
    // ABILITY 08 (Phase 2): Sweeping Red Laser Wall + Energy Ball Barrage (能量球)
    // =========================================================================
    private void tickAbility08EnergyBalls(ServerLevel sl) {
        Vec3 c = arenaCenter();
        double fy = arenaFloorY();
        this.energyBallStageTick++;

        if (this.energyBallStage == 0) {
            // Slide smoothly to West edge (cx - 9, fy, cz)
            if (this.energyBallStageTick == 1) {
                this.lerpStart = this.position();
                this.lerpEnd = new Vec3(c.x - 9.0, fy, c.z);
                this.playSound(SoundEvents.GRINDSTONE_USE, 1.5F, 0.6F);
            }
            double t = smoothstep(Math.min(1.0, this.energyBallStageTick / 32.0));
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, t);
            this.setPos(p.x, p.y, p.z);
            this.contactDamageTicks = 6;
            if (this.energyBallStageTick >= 34) {
                this.energyBallStage = 1;
                this.energyBallStageTick = 0;
                for (Player pl : getArenaPlayers()) {
                    pl.displayClientMessage(Component.translatable("message.aether_reforged.slider_move_to_edge"), true);
                }
            }
        } else if (this.energyBallStage == 1) {
            if (this.energyBallStageTick >= 11 && this.energyBallStageTick <= 40 && this.energyBallStageTick % 3 == 0) {
                sl.sendParticles(RED_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 10, 1.0, 1.0, 1.0, 0.0);
            }
            if (this.energyBallStageTick == 23) {
                this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2.0F, 1.0F);
            }
            if (this.energyBallStageTick == 50) {
                // Spawn full-span North-South crimson laser wall riding along with the Boss!
                SliderConstructEntity wall = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.RED_RAY, this.position().add(0, 1.0, 0), 88, scaledDamage(6.0F));
                wall.setVisualYaw(90.0F); // aligns local X axis along Z (North-South)!
                wall.setFollowBoss(true);
                wall.setScale(18.0F, 0.0F, 0.0F);
                sl.addFreshEntity(wall);
            }
            // Sweep East across the arena while spawning 5 rows of 13 Energy Balls!
            if (this.energyBallStageTick >= 80 && this.energyBallStageTick <= 120) {
                this.setPos(Math.min(c.x + 11.5, this.getX() + 0.52), fy, c.z);
                this.contactDamageTicks = 10;
                if ((this.energyBallStageTick - 80) % 10 == 0) {
                    int jitter = this.combatRandom.nextInt(3) - 1;
                    for (int dz = -12; dz <= 12; dz += 2) {
                        Vec3 bPos = new Vec3(this.getX(), fy + 1.0, c.z + dz + jitter);
                        SliderConstructEntity ball = SliderConstructEntity.create(sl, this,
                                SliderConstructEntity.ConstructKind.ENERGY_BALL, bPos, 120, scaledDamage(4.0F));
                        ball.setMoveDir(new Vec3(-1.0, 0.0, 0.0)); // rockets West!
                        ball.setScale(1.75F, 1.75F, 1.75F);
                        sl.addFreshEntity(ball);
                    }
                }
            } else if (this.energyBallStageTick > 120 && this.energyBallStageTick <= 130) {
                this.setPos(this.getX() - 0.25, fy, c.z);
            } else if (this.energyBallStageTick >= 132) {
                // Sweep finished on the opposite (East) edge -> halt completely & enter paralyzed overheat recovery!
                this.energyBallStage = 2;
                this.energyBallStageTick = 0;
                this.slideTriggerActive = false;
                this.currentlySliding = false;
                this.contactDamageTicks = 0;
                this.actionController.triggerStagger(110, true);
                this.playSound(SoundEvents.BEACON_DEACTIVATE, 1.8F, 0.55F);
                this.playSound(SoundEvents.STONE_BREAK, 1.4F, 0.7F);
                sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        this.getX(), this.getY() + 1.4, this.getZ(), 18, 0.8, 0.6, 0.8, 0.03);
            }
        } else {
            // Stage 2: Paralyzed vulnerable window on the East side (~5.5s) for players to rush in and DPS!
            this.slideTriggerActive = false;
            this.currentlySliding = false;
            this.contactDamageTicks = 0;
            if (this.energyBallStageTick % 10 == 0) {
                sl.sendParticles(ParticleTypes.SMOKE,
                        this.getX(), this.getY() + 1.8, this.getZ(), 5, 0.7, 0.3, 0.7, 0.02);
                sl.sendParticles(RED_DUST,
                        this.getX(), this.getY() + 1.1, this.getZ(), 4, 0.9, 0.6, 0.9, 0.0);
            }
            if (this.energyBallStageTick >= 110) {
                this.abilityTick = this.abilityDuration;
            }
        }
    }

    // =========================================================================
    // ABILITY 09 (Phase 2): 4x Magic Circle Crimson Pillars + Jump Slams (法阵激光下砸)
    // =========================================================================
    private void tickAbility09MagicCircle(ServerLevel sl, LivingEntity target) {
        if (this.abilityTick == 10) this.slideTriggerActive = true;
        if (this.abilityTick == 125) this.slideTriggerActive = false;

        // 4 chained jump-slam bursts at ticks 140, 190, 240, 290
        int[] jumpStarts = {140, 190, 240, 290};
        double fy = arenaFloorY();
        Vec3 c = arenaCenter();
        for (int js : jumpStarts) {
            int dt = this.abilityTick - js;
            if (dt == 0) {
                // Spawn 16 scattered crimson magic circles + 1 directly under target!
                for (int i = 0; i < 16; i++) {
                    double rx = c.x + (this.combatRandom.nextDouble() - 0.5) * 24.0;
                    double rz = c.z + (this.combatRandom.nextDouble() - 0.5) * 24.0;
                    spawnMagicCircle(sl, new Vec3(rx, fy + 0.06, rz));
                }
                spawnMagicCircle(sl, new Vec3(
                        clamp(target.getX(), c.x - 11.5, c.x + 11.5),
                        fy + 0.06,
                        clamp(target.getZ(), c.z - 11.5, c.z + 11.5)));
            }
            if (dt >= 1 && dt <= 24) {
                // Smooth hop up +4.5 blocks
                double h = Math.sin((dt / 24.0) * Math.PI * 0.5) * 4.5;
                this.setPos(this.getX(), fy + h, this.getZ());
            } else if (dt >= 34 && dt <= 40) {
                double u = (dt - 34) / 6.0;
                double t = u * u;
                this.setPos(this.getX(), fy + 4.5 * (1.0 - t), this.getZ());
                if (dt == 40) {
                    this.playSound(SoundEvents.GENERIC_EXPLODE, 1.6F, 1.0F);
                    spawnImpactWave(sl, new Vec3(this.getX(), fy + 0.015, this.getZ()), false, scaledDamage(3.5F));
                }
            }
        }
    }

    private void spawnMagicCircle(ServerLevel sl, Vec3 pos) {
        SliderConstructEntity circle = SliderConstructEntity.create(sl, this,
                SliderConstructEntity.ConstructKind.MAGIC_CIRCLE, pos, 51, scaledDamage(5.0F));
        circle.setVisualYaw(this.combatRandom.nextInt(4) * 90.0F);
        circle.setScale(0.0F, 1.0F, 0.0F);
        sl.addFreshEntity(circle);
    }

    // =========================================================================
    // ABILITY 10 (Phase 2): FINAL ABILITY — Laser Cage + 4-Quadrant Memory Earthshaker (震地装置)
    // =========================================================================
    private void tickAbility10FinalEarthshaker(ServerLevel sl) {
        Vec3 c = arenaCenter();
        double fy = arenaFloorY();

        // Phase A (ticks 1..45): Smooth move to center
        if (this.abilityTick == 5) {
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(c.x, fy, c.z);
            this.playSound(SoundEvents.GRINDSTONE_USE, 1.5F, 0.6F);
        } else if (this.abilityTick > 5 && this.abilityTick <= 42) {
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, smoothstep((this.abilityTick - 5) / 37.0));
            this.setPos(p.x, p.y, p.z);
            this.contactDamageTicks = 6;
        }

        // Tick 50: Summon 4 diagonal corner Final Ray Launchers rising from perimeter
        // final_ray_launcher.json barrels point along cardinal +-X/+-Z axes -> yaw = 0 aligns them straight down the cage walls!
        if (this.abilityTick == 50) {
            double diag = 14.0;
            double[][] corners = {{-diag, -diag}, {diag, -diag}, {diag, diag}, {-diag, diag}};
            for (int i = 0; i < 4; i++) {
                Vec3 pos = new Vec3(c.x + corners[i][0], fy - 10.5, c.z + corners[i][1]);
                Vec3 inward = new Vec3(-corners[i][0], 0.0, -corners[i][1]).normalize();
                SliderConstructEntity launcher = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.FINAL_LAUNCHER, pos, 422, scaledDamage(8.0F));
                launcher.setMoveDir(inward);
                launcher.setVisualYaw(0.0F);
                launcher.setScale(1.5F, 1.5F, 1.5F);
                sl.addFreshEntity(launcher);
            }
        }

        // Lift boss slightly above center (ticks 80..90)
        if (this.abilityTick > 80 && this.abilityTick <= 90) {
            this.setPos(c.x, fy + (this.abilityTick - 80) * 0.5, c.z);
        }

        // Tick 100: Ignite 4 perimeter Crimson Laser Cage walls aligned directly between the 4 corner launchers at +-14.0!
        if (this.abilityTick == 100) {
            double edge = 14.0;
            double[][] midpoints = {{0, -edge}, {0, edge}, {-edge, 0}, {edge, 0}};
            float[] wallYaws = {0.0F, 0.0F, 90.0F, 90.0F};
            for (int i = 0; i < 4; i++) {
                Vec3 pos = new Vec3(c.x + midpoints[i][0], fy + 1.0, c.z + midpoints[i][1]);
                Vec3 inward = new Vec3(-midpoints[i][0], 0.0, -midpoints[i][1]).normalize();
                SliderConstructEntity wall = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.CAGE_RAY, pos, 342, scaledDamage(8.0F));
                wall.setMoveDir(inward);
                wall.setVisualYaw(wallYaws[i]);
                wall.setScale(9.0F, 0.0F, 0.0F);
                sl.addFreshEntity(wall);
            }
        }

        // Tick 121: Activate glowing solid Energy Floors across the 4 pits + rise 4 Earthshaker pylons!
        if (this.abilityTick == 121) {
            if (hasDungeonArena()) {
                setFourQuadrantFloor(sl, Blocks.BARRIER.defaultBlockState(), false);
                this.energyFloorsSolid = true;
            }
            this.earthshakerFloors.clear();
            this.earthshakerPylons.clear();
            this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.8F, 1.0F);
            for (int q = 0; q < 4; q++) {
                Vec3 qCenter = new Vec3(c.x + QUADRANT_CENTERS[q][0], fy - 0.15, c.z + QUADRANT_CENTERS[q][1]);
                SliderConstructEntity floor = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.ENERGY_FLOOR, qCenter, 275, 0.0F);
                floor.setQuadrantIndex(q);
                floor.setScale(6.0F, 0.25F, 6.0F);
                sl.addFreshEntity(floor);
                this.earthshakerFloors.add(floor);

                Vec3 pylonPos = new Vec3(c.x + QUADRANT_CENTERS[q][0], fy - 11.0, c.z + QUADRANT_CENTERS[q][1]);
                SliderConstructEntity pylon = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.EARTHSHAKER, pylonPos, 272, scaledDamage(6.0F));
                pylon.setQuadrantIndex(q);
                pylon.setScale(1.2F, 1.2F, 1.2F);
                sl.addFreshEntity(pylon);
                this.earthshakerPylons.add(pylon);
            }
            for (Player p : getArenaPlayers()) {
                p.displayClientMessage(Component.translatable("message.aether_reforged.slider_memory_watch"), true);
            }
        }

        // Memory Telegraph Sequence (4 flashes at ticks 181, 195, 209, 223 — each flashes 1 safe quadrant LIGHT BLUE!)
        int[] flashTicks = {181, 195, 209, 223};
        for (int step = 0; step < 4; step++) {
            if (this.abilityTick == flashTicks[step]) {
                int safeQ = this.combatRandom.nextInt(4);
                this.memorySequence[step] = safeQ;
                if (safeQ < this.earthshakerFloors.size()) {
                    this.earthshakerFloors.get(safeQ).flashSafeBlue(8);
                }
                this.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 2.0F, 1.0F + step * 0.12F);
            }
        }

        // Detonation Sequence (4 detonations at ticks 245, 275, 305, 335 — stand in memorized SAFE quadrant!)
        int[] detonateTicks = {245, 275, 305, 335};
        for (int step = 0; step < 4; step++) {
            if (this.abilityTick == detonateTicks[step]) {
                int safeQ = this.memorySequence[step];
                // Briefly illuminate safe tile on detonation for crisp clarity, and blast the 3 unsafe quadrants!
                if (safeQ < this.earthshakerFloors.size()) {
                    this.earthshakerFloors.get(safeQ).flashSafeBlue(6);
                }
                for (int q = 0; q < 4; q++) {
                    if (q != safeQ && q < this.earthshakerPylons.size()) {
                        Vec3 pPos = this.earthshakerPylons.get(q).position();
                        spawnImpactWave(sl, new Vec3(pPos.x, fy + 0.015, pPos.z), true, 0.0F);
                    }
                }
                // Any player NOT inside the memorized safe quadrant takes seismic magic damage!
                // Block range [b[0]..b[1]] spans continuous world coords [cx+b[0] .. cx+b[1]+1.0]
                int[] b = QUADRANT_BOUNDS[safeQ];
                for (LivingEntity p : getArenaVictims()) {
                    double dx = p.getX() - c.x;
                    double dz = p.getZ() - c.z;
                    boolean safe = (dx >= b[0] - 0.6 && dx <= b[1] + 1.6 && dz >= b[2] - 0.6 && dz <= b[3] + 1.6);
                    if (!safe) {
                        p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().magic().typeHolder(), this, this), scaledDamage(6.5F));
                    }
                }
            }
        }

        // Tick 390: Deactivate solid energy floors & reopen Phase 2 pits!
        if (this.abilityTick == 390) {
            if (hasDungeonArena()) {
                setFourQuadrantFloor(sl, this.pitsShattered ? Blocks.AIR.defaultBlockState()
                        : AetherBlocks.LOCKED_CARVED_STONE.get().defaultBlockState(), false);
                this.energyFloorsSolid = false;
            }
            this.playSound(SoundEvents.BEACON_DEACTIVATE, 1.6F, 1.0F);
        }

        // Descend back to floor (ticks 420..430)
        if (this.abilityTick > 420 && this.abilityTick <= 430) {
            this.setPos(c.x, fy + (430 - this.abilityTick) * 0.5, c.z);
        }
    }

    // =========================================================================
    // ABILITY 11 (Phase 2): Virtual Slider Legion Lateral Sweep (虚拟魔石横向推进)
    // =========================================================================
    private void tickAbility11LateralPropulsion(ServerLevel sl) {
        Vec3 c = arenaCenter();
        double fy = arenaFloorY();
        if (this.abilityTick == 5) {
            this.lerpStart = this.position();
            this.lerpEnd = new Vec3(c.x + 11.5, fy, c.z + 11.5);
            this.playSound(SoundEvents.GRINDSTONE_USE, 1.5F, 0.6F);
        } else if (this.abilityTick > 5 && this.abilityTick <= 60) {
            Vec3 p = this.lerpStart.lerp(this.lerpEnd, smoothstep((this.abilityTick - 5) / 55.0));
            this.setPos(p.x, p.y, p.z);
            this.contactDamageTicks = 6;
        } else if (this.abilityTick == 70) {
            // Spawn 6 South-wall phantom sliders (moving North) + 7 North-wall phantom sliders (moving South)
            for (int off = -12; off <= 8; off += 4) {
                spawnVirtualSlider(sl, new Vec3(c.x + off, fy + 1.0, c.z + 12.0), new Vec3(0, 0, -1), 180.0F);
            }
            for (int off = -10; off <= 14; off += 4) {
                spawnVirtualSlider(sl, new Vec3(c.x + off, fy + 1.0, c.z - 12.0), new Vec3(0, 0, 1), 0.0F);
            }
            this.lateralSweepTick = 0;
            this.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, 1.2F);
        } else if (this.abilityTick >= 130 && this.abilityTick <= 370) {
            // Synchronized zigzag sweep for the real Boss Slider alongside its 13 phantom clones!
            int cycle = (this.abilityTick - 130) % 70;
            double nx = this.getX();
            double nz = this.getZ();
            if (cycle < 30) nz -= 0.78;
            else if (cycle < 35) nx -= 0.4;
            else if (cycle < 65) nz += 0.78;
            else nx += 0.4;
            this.setPos(clamp(nx, c.x - 12.0, c.x + 12.0), fy, clamp(nz, c.z - 12.0, c.z + 12.0));
            this.contactDamageTicks = 10;
        } else if (this.abilityTick == 390) {
            this.slideTriggerActive = true;
        } else if (this.abilityTick == 485) {
            this.slideTriggerActive = false;
        }
    }

    private void spawnVirtualSlider(ServerLevel sl, Vec3 pos, Vec3 moveDir, float yaw) {
        SliderConstructEntity clone = SliderConstructEntity.create(sl, this,
                SliderConstructEntity.ConstructKind.VIRTUAL_SLIDER, pos, 310, scaledDamage(4.5F));
        clone.setMoveDir(moveDir);
        clone.setVisualYaw(yaw);
        clone.setScale(2.01F, 0.0F, 2.01F);
        sl.addFreshEntity(clone);
    }

    // =========================================================================
    // ABILITY 12 (Phase 2): Falling Carved-Stone Pillars + Slide Synergy (石柱落地)
    // =========================================================================
    private void tickAbility12Peristele(ServerLevel sl) {
        if (this.abilityTick == 10) this.slideTriggerActive = true;
        if (this.abilityTick == 350) this.slideTriggerActive = false;

        if (this.abilityTick >= 40 && this.abilityTick <= 300 && (this.abilityTick - 40) % 10 == 0) {
            Vec3 c = arenaCenter();
            double fy = arenaFloorY();
            for (int i = 0; i < 2; i++) {
                double rx = c.x + (this.combatRandom.nextInt(25) - 12);
                double rz = c.z + (this.combatRandom.nextInt(25) - 12);
                SliderConstructEntity pillar = SliderConstructEntity.create(sl, this,
                        SliderConstructEntity.ConstructKind.FALLING_PERISTELE, new Vec3(rx, fy + 0.05, rz), 79, scaledDamage(4.5F));
                pillar.setTargetY(fy);
                pillar.setVisualYaw(this.combatRandom.nextInt(4) * 90.0F);
                pillar.setScale(0.0F, 0.78F, 0.0F);
                sl.addFreshEntity(pillar);
            }
        }
    }

    // =========================================================================
    // Arena Floor Manipulation (Authentic Aether Carved Stone — NO stone_bricks!)
    // =========================================================================
    private void setFourQuadrantFloor(ServerLevel sl, BlockState state, boolean breakParticles) {
        Vec3 c = arenaCenter();
        int cx = (int) Math.floor(c.x);
        int floorBlockY = (int) Math.floor(arenaFloorY()) - 1;
        int cz = (int) Math.floor(c.z);
        for (int[] b : QUADRANT_BOUNDS) {
            for (int dx = b[0]; dx <= b[1]; dx++) {
                for (int dz = b[2]; dz <= b[3]; dz++) {
                    BlockPos pos = new BlockPos(cx + dx, floorBlockY, cz + dz);
                    sl.setBlock(pos, state, Block.UPDATE_ALL);
                    if (breakParticles && (dx + dz) % 2 == 0) {
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, AetherBlocks.CARVED_STONE.get().defaultBlockState()),
                                pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.08);
                    }
                }
            }
        }
    }

    public List<LivingEntity> getCachedArenaVictims() {
        long now = this.level().getGameTime();
        if (this.cachedVictimsTick != now) {
            this.cachedVictimsTick = now;
            this.cachedVictims = getArenaVictims();
        }
        return this.cachedVictims;
    }

    private void tickPitFallRescue(ServerLevel sl) {
        double fy = arenaFloorY();
        Vec3 c = arenaCenter();
        if (!this.isBossFight()) {
            for (ServerPlayer p : sl.players()) {
                if (!p.isAlive() || p.isSpectator() || p.isCreative()) continue;
                tickPitFallRescueEntity(p, c, fy);
            }
            return;
        }
        for (LivingEntity p : getCachedArenaVictims()) {
            tickPitFallRescueEntity(p, c, fy);
        }
    }

    private void tickPitFallRescueEntity(LivingEntity p, Vec3 c, double fy) {
        if (Math.abs(p.getX() - c.x) <= 20.0 && Math.abs(p.getZ() - c.z) <= 20.0 && p.getY() < fy - 1.5) {
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, false, false));
            int ticks = this.pitFallTimers.getOrDefault(p.getUUID(), 0) + 1;
            this.pitFallTimers.put(p.getUUID(), ticks);
            if (this.isBossFight() && ticks >= 2 && ticks <= 19) {
                p.hurt(new net.minecraft.world.damagesource.DamageSource(this.damageSources().magic().typeHolder(), this, this), 0.5F);
            }
            if (ticks >= 20) {
                // Exact BossRush fall_testfor return spot: (6, -25, 162.0) = (cx - 11.0, fy, cz)
                p.teleportTo(c.x - 11.0, fy + 0.4, c.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.clearFire();
                if (p instanceof Player player) player.displayClientMessage(Component.translatable("message.aether_reforged.slider_pit_return"), true);
                this.pitFallTimers.remove(p.getUUID());
            }
        } else if (!this.pitFallTimers.isEmpty()) {
            this.pitFallTimers.remove(p.getUUID());
        }
    }

    private void spawnImpactWave(ServerLevel sl, Vec3 pos, boolean smallQuadrant, float dmg) {
        SliderConstructEntity wave = SliderConstructEntity.create(sl, this,
                SliderConstructEntity.ConstructKind.IMPACT_WAVE, pos, smallQuadrant ? 9 : 7, dmg);
        // 0 = Phase 1 blue shockwave, 1 = Phase 2 small Earthshaker crimson wave, 2 = Phase 2 large crimson wave
        wave.setVisualState(smallQuadrant ? 1 : (this.getPhase() >= 2 ? 2 : 0));
        wave.setScale(1.0F, 1.0F, 1.0F);
        sl.addFreshEntity(wave);
    }

    private void dealSliderContactDamage(ServerLevel sl, float dmg) {
        for (LivingEntity p : getCachedArenaVictims()) {
            if (!p.isAlive()) continue;
            double dx = Math.abs(p.getX() - this.getX());
            double dz = Math.abs(p.getZ() - this.getZ());
            double dy = Math.abs((p.getY() + 0.8) - (this.getY() + 1.0));
            if (dx <= 1.45 && dz <= 1.45 && dy <= 1.45) {
                if (p.hurt(this.damageSources().mobAttack(this), dmg)) {
                    Vec3 push = p.position().subtract(this.position());
                    double len = Math.max(0.1, push.horizontalDistance());
                    p.push((push.x / len) * 0.75, 0.35, (push.z / len) * 0.75);
                    p.hurtMarked = true;
                }
            }
        }
    }

    private boolean hasActiveLittleSliders(ServerLevel sl) {
        if (this.needMinionResync) {
            this.needMinionResync = false;
            this.activeMinionIds.clear();
            for (LittleSliderEntity m : getActiveLittleSliders(sl)) {
                this.activeMinionIds.add(m.getUUID());
            }
        }
        if (this.activeMinionIds.isEmpty()) {
            return false;
        }
        Iterator<UUID> it = this.activeMinionIds.iterator();
        while (it.hasNext()) {
            Entity e = sl.getEntity(it.next());
            if (!(e instanceof LittleSliderEntity m) || !m.isAlive()) {
                it.remove();
            }
        }
        return !this.activeMinionIds.isEmpty();
    }

    private List<LittleSliderEntity> getActiveLittleSliders(ServerLevel sl) {
        return sl.getEntitiesOfClass(LittleSliderEntity.class, getArenaBounds().inflate(10.0),
                m -> m.isAlive() && this.getUUID().equals(m.getBossUuid()));
    }

    private void clearActiveAbilities(ServerLevel sl) {
        this.slideTriggerActive = false;
        this.currentlySliding = false;
        this.ability04StunTicks = 0;
        this.activeAbility = AbilityKind.NONE;
        this.abilityTick = 0;
        this.earthshakerFloors.clear();
        this.earthshakerPylons.clear();
        this.cutsceneMurals = List.of();
        for (SliderConstructEntity c : sl.getEntitiesOfClass(SliderConstructEntity.class, getArenaBounds().inflate(24.0),
                e -> this.getUUID().equals(e.getBossUuid()))) {
            c.discard();
        }
        if (!this.activeMinionIds.isEmpty() || this.needMinionResync) {
            for (UUID id : this.activeMinionIds) {
                Entity e = sl.getEntity(id);
                if (e instanceof LittleSliderEntity m && m.isAlive()) {
                    m.discard();
                }
            }
            if (this.needMinionResync) {
                for (LittleSliderEntity m : getActiveLittleSliders(sl)) {
                    m.discard();
                }
                this.needMinionResync = false;
            }
            this.activeMinionIds.clear();
        }
    }

    @Override
    public void reset() {
        if (this.level() instanceof ServerLevel sl) {
            clearActiveAbilities(sl);
            setWallMuralState(sl, VISUAL_ASLEEP);
            if (hasDungeonArena()) {
                setFourQuadrantFloor(sl, AetherBlocks.LOCKED_CARVED_STONE.get().defaultBlockState(), false);
            }
        }
        this.lifecycle = Lifecycle.DORMANT;
        this.stateTick = 0;
        this.pitsShattered = false;
        this.energyFloorsSolid = false;
        this.remainingDeck.clear();
        this.pitFallTimers.clear();
        this.setVisualState(VISUAL_ASLEEP);
        this.setMusicState(MUSIC_SILENT);
        this.setShielded(false);
        this.setSplitTick(0);
        this.setVisualYaw(0.0F);
        super.reset();
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel sl) {
            setWallMuralState(sl, VISUAL_ASLEEP);
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (this.level() instanceof ServerLevel sl) {
            clearActiveAbilities(sl);
        }
        super.remove(reason);
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (this.level() instanceof ServerLevel sl) {
            // Chunk unload calls setRemoved directly and can leave mural chunks loaded.
            setWallMuralState(sl, VISUAL_ASLEEP);
            this.restoreMuralState = true;
        }
    }

    @Nullable
    AABB muralBounds() {
        return hasDungeonArena() ? getArenaBounds() : AABB.ofSize(arenaCenter(), 52.0, 36.0, 52.0);
    }

    int muralState() {
        if (!this.isAlive() || this.lifecycle == Lifecycle.DORMANT || this.lifecycle == Lifecycle.DEATH_SPLIT) {
            return VISUAL_ASLEEP;
        }
        return switch (this.getVisualState()) {
            case VISUAL_AWAKE -> VISUAL_AWAKE;
            case VISUAL_CRITICAL -> VISUAL_CRITICAL;
            default -> VISUAL_ASLEEP;
        };
    }

    private List<SliderWallMuralEntity> getArenaWallMurals(ServerLevel sl) {
        return sl.getEntitiesOfClass(SliderWallMuralEntity.class, muralBounds());
    }

    private void setWallMuralState(ServerLevel sl, int state) {
        for (SliderWallMuralEntity m : getArenaWallMurals(sl)) {
            m.setMuralState(sl, this.getId(), state);
        }
    }

    private static double smoothstep(double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return c * c * (3.0 - 2.0 * c);
    }

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    @Override
    public BlockState convertBlock(BlockState state) {
        Function<BlockState, BlockState> fn = DUNGEON_BLOCK_CONVERSIONS.get(state.getBlock());
        return fn != null ? fn.apply(state) : null;
    }

    private static final java.util.function.Supplier<Music> CUSTOM_MUSIC_P1 =
            com.google.common.base.Suppliers.memoize(() -> new Music(ModRegistries.MUSIC_SLIDER_PHASE1.getHolder().orElseThrow(), 0, 0, true));
    private static final java.util.function.Supplier<Music> CUSTOM_MUSIC_P2 =
            com.google.common.base.Suppliers.memoize(() -> new Music(ModRegistries.MUSIC_SLIDER_PHASE2.getHolder().orElseThrow(), 0, 0, true));
    private static final java.util.function.Supplier<Music> VANILLA_MUSIC =
            com.google.common.base.Suppliers.memoize(() -> new Music(AetherSoundEvents.MUSIC_BOSS_SLIDER.getHolder().orElseThrow(), 0, 0, true));

    @Override
    @Nullable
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
        return AetherSoundEvents.ENTITY_SLIDER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return AetherSoundEvents.ENTITY_SLIDER_DEATH.get();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Rendered natively via BossRush standalone BakedModels in RemasteredSliderRenderer.
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("SliderLifecycle", this.lifecycle.name());
        tag.putInt("SliderVisualState", this.getVisualState());
        tag.putBoolean("SliderPitsShattered", this.pitsShattered);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SliderLifecycle")) {
            try {
                this.lifecycle = Lifecycle.valueOf(tag.getString("SliderLifecycle"));
            } catch (IllegalArgumentException ignored) {
                this.lifecycle = Lifecycle.DORMANT;
            }
        }
        if (tag.contains("SliderVisualState")) {
            this.setVisualState(tag.getInt("SliderVisualState"));
        }
        this.setMusicState(switch (this.lifecycle) {
            case AWAKENING, COMBAT_P1 -> MUSIC_PHASE1;
            case COMBAT_P2 -> MUSIC_PHASE2;
            default -> MUSIC_SILENT;
        });
        this.pitsShattered = tag.getBoolean("SliderPitsShattered");
        this.needMinionResync = (this.lifecycle == Lifecycle.COMBAT_P1 || this.lifecycle == Lifecycle.COMBAT_P2);
    }
}
