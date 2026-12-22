package net.xuwu.aetherreforged.entity.lunar;

import com.aetherteam.aether.client.AetherSoundEvents;
import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.BossActionController;
import net.xuwu.aetherreforged.combat.BossTargets;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 4th Endgame Aether Boss: 「传奇月灵 · 苍夜星主（Astral Lunaris）」 — Always Seated Sovereign Mage (Rennala × Rellana × Cataclysm Onyx):
 * - Phase 1 (100% -> 55% HP, Ice-Blue & Pale Gold):
 *   1. 浮游六棱 · 苍星齐射 (pinion_volley)
 *   2. 镜海潮汐 · 浮月牵引 (tidal_pulse — 42-block real client gravitational pull + 22/38-block jumpable rune shockwaves!)
 *   3. 辉月剑阵 · 延迟锁敌飞刃 (glintblade_array — 6 floating delayed Star-Swords; 10 in P2!)
 *   4. 星穹散射 · 弧光彗星雨 (starfall_comet_rain — 8 blooming curving arc comets; 12 in P2!)
 *   5. 被动 · 星隙折跃（Onyx 弹道闪避反击）: blinks through a silky spatial rift on ranged hit/close rush + delayed cross-rupture!
 * - Phase 2 (<= 55% HP, Royal Eclipse Amethyst-Violet & Champagne Gold — remains regally seated atop her Crescent Moon!):
 *   7. 彗星苍穹 · 持续星流炮 (comet_azur — colossal sustained helical star-torrent beam!)
 *   8. 万隙星门 · 空间门扉齐射 (rift_gate_barrage — 6 hovering feathered spatial rifts firing starlight lances & crescent blades!)
 *   9. 星仪催化阵 · 镜海连线引爆 (catalyst_array — 6 hexagonal breakable catalyst cores + laser fences + clockwise pillar chain!)
 *  10. 裂空三折 · 镜面回响斩 (rift_triple_echo — 3 rapid flanking rift blinks leaving seated afterimages + 6 unified fracture cuts!)
 *  11. 星穹天罚 · 紫电陨雷阵 (astral_tempest — 9 chasing & flanking purple-gold star-lightning strikes with chaining electric arcs!)
 *  12. 双月坠击 · 满月与暗月 (twin_moons — Rellana-style Full Moon + Dark Moon + Scepter Slam 3-beat jumpable tidal waves!)
 *  13. 弯月御刃 (crescent_chakram — smooth zero-twitch boomerang eclipse blade)
 *  14. 星轨囚笼 · 星仪射线阵 (astral_cage — 6-spoke 46-block rotating arena laser lattice)
 *  15. 永夜月蚀 · 苍月坠世 (total_eclipse — 4 prisms + descending Eclipse Moon with sustained gravitational pull; shatter >=2 prisms to interrupt!)
 */
public class AstralLunarisEntity extends RemasteredBossEntity<AstralLunarisEntity> {
    private static final EntityDataAccessor<Float> DATA_ECLIPSE =
            SynchedEntityData.defineId(AstralLunarisEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_DODGE_TICKS =
            SynchedEntityData.defineId(AstralLunarisEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation ANIM_AMBIENT_P1 = RawAnimation.begin().thenLoop("ambient_p1");
    private static final RawAnimation ANIM_AMBIENT_P2 = RawAnimation.begin().thenLoop("ambient_p2");
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_MOVE = RawAnimation.begin().thenLoop("move");
    private static final RawAnimation ANIM_IDLE_P2 = RawAnimation.begin().thenLoop("idle_p2");
    private static final RawAnimation ANIM_MOVE_P2 = RawAnimation.begin().thenLoop("move_p2");
    private static final RawAnimation ANIM_STAGGER = RawAnimation.begin().thenLoop("staggered");
    private static final RawAnimation ANIM_PHASE = RawAnimation.begin().thenPlayAndHold("phase_transition");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation ANIM_DODGE = RawAnimation.begin().thenPlayAndHold("rift_dodge");

    private static final RawAnimation ANIM_PINION = RawAnimation.begin().thenPlayAndHold("pinion_volley");
    private static final RawAnimation ANIM_PINION_P2 = RawAnimation.begin().thenPlayAndHold("pinion_volley_p2");
    private static final RawAnimation ANIM_TIDAL = RawAnimation.begin().thenPlayAndHold("tidal_pulse");
    private static final RawAnimation ANIM_TIDAL_P2 = RawAnimation.begin().thenPlayAndHold("tidal_pulse_p2");
    private static final RawAnimation ANIM_GLINTBLADE = RawAnimation.begin().thenPlayAndHold("glintblade_array");
    private static final RawAnimation ANIM_GLINTBLADE_P2 = RawAnimation.begin().thenPlayAndHold("glintblade_array_p2");
    private static final RawAnimation ANIM_COMET_RAIN = RawAnimation.begin().thenPlayAndHold("starfall_comet_rain");
    private static final RawAnimation ANIM_COMET_RAIN_P2 = RawAnimation.begin().thenPlayAndHold("starfall_comet_rain_p2");
    private static final RawAnimation ANIM_CHECKER_GRID = RawAnimation.begin().thenPlayAndHold("catalyst_array");
    private static final RawAnimation ANIM_ORBITAL = RawAnimation.begin().thenPlayAndHold("lunar_mirage");
    private static final RawAnimation ANIM_ORBITAL_P2 = RawAnimation.begin().thenPlayAndHold("lunar_mirage_p2");
    private static final RawAnimation ANIM_TRI_CRESCENT = RawAnimation.begin().thenPlayAndHold("crescent_wave");
    private static final RawAnimation ANIM_TRI_CRESCENT_P2 = RawAnimation.begin().thenPlayAndHold("crescent_wave_p2");
    private static final RawAnimation ANIM_DANMAKU = RawAnimation.begin().thenPlayAndHold("total_eclipse");

    private static final RawAnimation ANIM_COMET_AZUR = RawAnimation.begin().thenPlayAndHold("comet_azur");
    private static final RawAnimation ANIM_RIFT_GATES = RawAnimation.begin().thenPlayAndHold("rift_gate_barrage");
    private static final RawAnimation ANIM_CATALYST = RawAnimation.begin().thenPlayAndHold("catalyst_array");
    private static final RawAnimation ANIM_TRIPLE_ECHO = RawAnimation.begin().thenPlayAndHold("rift_triple_echo");
    private static final RawAnimation ANIM_TEMPEST = RawAnimation.begin().thenPlayAndHold("lunar_spirit_summon");
    private static final RawAnimation ANIM_TWIN_MOONS = RawAnimation.begin().thenPlayAndHold("total_eclipse");
    private static final RawAnimation ANIM_CHAKRAM = RawAnimation.begin().thenPlayAndHold("crescent_chakram");
    private static final RawAnimation ANIM_CAGE = RawAnimation.begin().thenPlayAndHold("astral_cage");
    private static final RawAnimation ANIM_ECLIPSE = RawAnimation.begin().thenPlayAndHold("total_eclipse");

    private static final Music LUNAR_BOSS_MUSIC = new Music(
            AetherSoundEvents.MUSIC_BOSS_VALKYRIE_QUEEN, 0, 0, true);

    private BlockPos arenaOrigin = BlockPos.ZERO;
    private int lunarSlotIndex = -1;
    private int prismsBrokenThisEclipse = 0;
    private float targetEclipse = 0.0F;
    private boolean eclipseUsedOnce = false;
    private double cageBaseAngle = 0.0;
    private double echoBaseAngle = 0.0;
    @Nullable
    private UUID activeFallingMoonId = null;
    private final Vec3[] pinionAimTargets = new Vec3[6];

    // Passive: Onyx Spatial Rift Dodge state
    private int riftDodgeCooldown = 40;
    private int pendingDodgeBlastTicks = 0;
    private Vec3 pendingDodgeBlastPos = Vec3.ZERO;

    // Comet Azur beam tracking state
    private float cometBeamYaw = 0.0F;
    private float cometBeamPitch = 0.0F;

    // Rift Gate Barrage state (6 floating portal positions & aim targets)
    private final Vec3[] riftGateOrigins = new Vec3[6];
    private final Vec3[] riftGateTargets = new Vec3[6];

    // Catalyst Array state (6 hexagonal catalyst UUIDs)
    private final UUID[] catalystIds = new UUID[6];

    // Triple Echo Fracture lines (6 start/end segments)
    private final List<Vec3[]> pendingFractureLines = new ArrayList<>();

    // Delayed arena hazards for Astral Tempest lightning, Checker Grid flips, and Twin/Tidal jumpable waves
    private final List<PendingStarLightning> pendingStarLightnings = new ArrayList<>();
    private final List<PendingGridWave> pendingGridWaves = new ArrayList<>();
    private final List<ActiveTwinWave> activeTwinWaves = new ArrayList<>();
    private final List<UUID> activeSatelliteIds = new ArrayList<>();
    private Vec3 checkerGridCenter = Vec3.ZERO;
    private double checkerGridYaw = 0.0;
    private double danmakuBaseAngle = 0.0;
    @Nullable
    private Vec3 lastLightningStrikePos = null;
    @Nullable
    private UUID twinFullMoonId = null;
    @Nullable
    private UUID twinDarkMoonId = null;
    private Vec3 twinFullImpactPos = Vec3.ZERO;
    private Vec3 twinDarkImpactPos = Vec3.ZERO;

    private BossAction totalEclipseAction;
    private final BossActionController.ActionCallbacks noopCallbacks = new BossActionController.ActionCallbacks() {};
    private String lastClientAnimKey = "";
    private int lastClientActionTick = -1;

    public AstralLunarisEntity(EntityType<? extends AstralLunarisEntity> type, Level level) {
        super(type, level, BossEvent.BossBarColor.BLUE);
        this.setNoGravity(true);
        this.xpReward = 140;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 840.0)
                .add(Attributes.ARMOR, 14.0)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 14.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.94)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ECLIPSE, 0.0F);
        builder.define(DATA_DODGE_TICKS, 0);
    }

    public void setArenaCenter(BlockPos center, int slotIndex) {
        this.arenaOrigin = center.immutable();
        this.lunarSlotIndex = slotIndex;
    }

    public float getEclipseProgress() {
        return this.entityData.get(DATA_ECLIPSE);
    }

    @Override
    protected boolean usesCustomBossHud() { return true; }

    @Override
    public ModNetworking.BossTheme getBossTheme() { return ModNetworking.BossTheme.DIAMOND; }

    @Override
    public String getSecondaryBarLabelKey() { return ""; }

    @Override
    public float getBaseSecondaryBarMax() { return 0.0F; }

    @Override
    protected void onSecondaryBarDepleted() {}

    @Override
    public float getPhaseTwoThreshold() { return 0.55F; }

    @Override
    protected Component generateDefaultBossName() {
        return Component.translatable("entity.aether_reforged.astral_lunaris.bossbar");
    }

    @Nullable
    @Override
    public net.minecraft.world.level.block.state.BlockState convertBlock(net.minecraft.world.level.block.state.BlockState state) {
        return net.xuwu.aetherreforged.worldgen.structure.DiamondAcropolisStructure.unlockState(state);
    }

    @Override
    public Music getBossMusic() {
        if (AetherReforgedConfig.BOSS_MUSIC_MODE.get() == AetherReforgedConfig.BossMusicMode.VANILLA) {
            return LUNAR_BOSS_MUSIC;
        }
        return new Music(ModRegistries.MUSIC_ASTRAL_LUNARIS, 0, 0, true);
    }

    @Override
    protected SoundEvent getAmbientSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_CLUSTER_HIT; }

    @Override
    protected SoundEvent getDeathSound() { return SoundEvents.AMETHYST_BLOCK_BREAK; }

    @Override
    protected void registerCombatActions() {
        // === PHASE 1 & 2 CORE SKILLS ===
        // 1. 浮游六棱 · 苍星齐射 (52 ticks)
        actionController.register(new BossAction("pinion_volley", "pinion_volley", 12, 30, 10, 76, 0.0, 44.0, 1, true, 12));
        // 2. 镜海潮汐 · 浮月牵引 (48 ticks — 42 格真实持续引力牵引 + 22/38 格双波冲击)
        actionController.register(new BossAction("tidal_pulse", "tidal_pulse", 18, 20, 10, 112, 0.0, 42.0, 1, true, 12));
        // 3. 辉月剑阵 · 延迟锁敌飞刃 (46 ticks — P1 6柄 / P2 10柄)
        actionController.register(new BossAction("glintblade_array", "glintblade_array", 8, 28, 10, 86, 0.0, 44.0, 1, true, 14));
        // 4. 星穹散射 · 弧光彗星雨 (50 ticks — P1 8枚 / P2 12枚)
        actionController.register(new BossAction("starfall_comet_rain", "starfall_comet_rain", 10, 30, 10, 96, 0.0, 44.0, 1, true, 13));
        // 5. 镜海星盘 · 棋盘光廊 (84 ticks — P1 2连奇偶翻转 / P2 3连快节奏星盘棋盘光帘！)
        actionController.register(new BossAction("mirror_labyrinth_grid", "mirror_labyrinth_grid", 10, 62, 12, 128, 0.0, 46.0, 1, true, 14));
        // 6. 朔望星轨 · 环绕卫星阵 (64 ticks — P1 4颗 28格 / P2 6颗 32格同向连续外扩→收缩聚爆！)
        actionController.register(new BossAction("orbital_satellites", "orbital_satellites", 10, 44, 10, 126, 0.0, 44.0, 1, true, 14));
        // 7. 三象月斩 · 跃侧伏星刃 (56 ticks — 连续三道光刃：双倍宽低横跳躲 → 竖斩走位躲 → 双倍宽高横蹲下躲！)
        actionController.register(new BossAction("tri_crescent_combo", "tri_crescent_combo", 10, 36, 10, 104, 0.0, 46.0, 1, true, 14));
        // 8. 星穹万华 · 苍月弹幕轮 (112 ticks — 回中四面八方发射多波可走位穿隙弹幕！P1 6波 / P2 8波)
        actionController.register(new BossAction("astral_danmaku_bloom", "astral_danmaku_bloom", 20, 76, 16, 155, 0.0, 48.0, 1, true, 14));

        // === PHASE 2 EXCLUSIVE HIGH-SPECTACLE / HIGH-PRESSURE SKILLS ===
        // 8. 彗星苍穹 · 持续星流炮 (86 ticks — Rennala Comet Azur!)
        actionController.register(new BossAction("comet_azur", "comet_azur", 23, 44, 19, 175, 0.0, 46.0, 2, false, 15));
        // 9. 万隙星门 · 空间门扉齐射 (42 ticks — 6 扇空间门纯星枪齐射，不再附带新月光刃)
        actionController.register(new BossAction("rift_gate_barrage", "rift_gate_barrage", 12, 20, 10, 124, 0.0, 44.0, 2, true, 15));
        // 8. 星仪催化阵 · 镜海连线引爆 (84 ticks — Onyx Catalyst Hex-Grid!)
        actionController.register(new BossAction("catalyst_array", "catalyst_array", 12, 58, 14, 185, 0.0, 44.0, 2, true, 13));
        // 9. 裂空三折 · 镜面回响斩 (66 ticks — Onyx Triple Blink Fracture Combo!)
        actionController.register(new BossAction("rift_triple_echo", "rift_triple_echo", 10, 44, 12, 146, 0.0, 44.0, 2, true, 15));
        // 10. 星穹天罚 · 紫电陨雷阵 (54 ticks = 2.7s 与动画完全对齐 — 6 追击雷 + 3 侧翼伏击雷 + 连锁紫金电弧！)
        actionController.register(new BossAction("astral_tempest", "astral_tempest", 12, 32, 10, 144, 0.0, 46.0, 2, true, 15));
        // 11. 双月坠击 · 满月与暗月 (104 ticks — 满月/暗月/权杖三连可跳跃全场地月浪 + 1.3s 破绽！)
        actionController.register(new BossAction("twin_moons", "twin_moons", 20, 58, 26, 195, 0.0, 48.0, 2, false, 15));
        // 12. 弯月御刃（月轮斩击）(56 ticks)
        actionController.register(new BossAction("crescent_chakram", "crescent_chakram", 14, 34, 8, 120, 0.0, 42.0, 2, true, 13));
        // 15. 星轨囚笼 · 星仪射线阵 (100 ticks — 加长持续旋转 74t 的 6束 46格全场射线阵)
        actionController.register(new BossAction("astral_cage", "astral_cage", 14, 76, 10, 160, 0.0, 46.0, 2, true, 12));
        // 14. 永夜月蚀 · 苍月坠世 (108 ticks — Phase 2 Ultimate + 持续引力牵引!)
        totalEclipseAction = new BossAction("total_eclipse", "total_eclipse", 72, 24, 12, 280, 0.0, 48.0, 2, false, 14);
        actionController.register(totalEclipseAction);
    }

    @Override
    public Vec3 getArenaCenter() {
        if (!arenaOrigin.equals(BlockPos.ZERO)) {
            return Vec3.atCenterOf(arenaOrigin);
        }
        return super.getArenaCenter();
    }

    @Override
    public boolean isPositionInArena(BlockPos pos) {
        if (!arenaOrigin.equals(BlockPos.ZERO)) {
            double dx = pos.getX() - arenaOrigin.getX();
            double dz = pos.getZ() - arenaOrigin.getZ();
            return dx * dx + dz * dz <= (LunarExpanseManager.ARENA_PLAY_RADIUS + 4) * (LunarExpanseManager.ARENA_PLAY_RADIUS + 4);
        }
        return super.isPositionInArena(pos);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            float cur = entityData.get(DATA_ECLIPSE);
            float goal = isAlive() ? targetEclipse : 0.0F;
            float next = Mth.approach(cur, goal, 0.018F);
            if (Math.abs(next - cur) > 0.001F) {
                entityData.set(DATA_ECLIPSE, next);
            }
            int dt = entityData.get(DATA_DODGE_TICKS);
            if (dt > 0) {
                entityData.set(DATA_DODGE_TICKS, dt - 1);
            }
        } else if (isAlive() && tickCount % 3 == 0) {
            double ang = tickCount * 0.14;
            double r = getPhase() >= 2 ? 1.55 : 1.35;
            level().addParticle(ParticleTypes.END_ROD,
                    getX() + Math.cos(ang) * r,
                    getY() + 0.3 + random.nextDouble() * 3.0,
                    getZ() + Math.sin(ang) * r,
                    0.0, 0.018, 0.0);
        }
    }

    private static final double PURSUIT_RANGE = 96.0;

    private boolean canPursue(LivingEntity target) {
        return BossTargets.canHit(this, target) && !(target instanceof AstralLunarisEntity)
                && distanceToSqr(target) <= PURSUIT_RANGE * PURSUIT_RANGE;
    }

    private boolean hasMobChallenger() {
        return hasAssignedOpponent() && canPursue(getTarget());
    }

    @Override
    protected void serverBossTick() {
        super.serverBossTick();
        if (!isAlive() || !(level() instanceof ServerLevel sl)) return;

        // Anchor floor origin once if spawned outside Lunar Expanse (e.g. spawn egg) so hover skills never sky-launch!
        if (arenaOrigin.equals(BlockPos.ZERO)) {
            arenaOrigin = blockPosition().immutable();
        }

        if (riftDodgeCooldown > 0) riftDodgeCooldown--;
        if (pendingDodgeBlastTicks > 0 && --pendingDodgeBlastTicks == 0) {
            detonateRiftDodgeCounter(sl, pendingDodgeBlastPos);
        }
        tickDelayedHazards(sl);

        // A mod-assigned challenger takes priority over proximity and needs no player in the arena.
        if (!isBossFight() && hasMobChallenger()) startBossEncounter(null);
        if (!isBossFight()) {
            Player nearby = sl.getNearestPlayer(getX(), getY(), getZ(), 42.0,
                    e -> e instanceof Player p && BossTargets.canHit(this, p));
            if (nearby != null) {
                startBossEncounter(nearby);
            } else {
                double baseY = arenaOrigin.getY() + 0.6 + Math.sin(tickCount * 0.05) * 0.28;
                setDeltaMovement(0.0, (baseY - getY()) * 0.12, 0.0);
                return;
            }
        }

        LivingEntity target = getTarget();
        if (!canPursue(target)) {
            Player next = sl.getNearestPlayer(getX(), getY(), getZ(), PURSUIT_RANGE,
                    e -> e instanceof Player p && BossTargets.canHit(this, p));
            if (target != next) setTarget(next);
            // A target-change listener may cancel the assignment or redirect it to a mob.
            target = getTarget();
        }
        if (!canPursue(target)) {
            abortActiveSkillOnTargetLost(sl);
            targetEclipse = getPhase() >= 2 ? 0.45F : 0.0F;
            setDeltaMovement(getDeltaMovement().scale(0.8));
            return;
        }

        BossAction active = actionController.getCurrentAction();
        if (active != null && "total_eclipse".equals(active.id())) {
            targetEclipse = 1.0F;
        } else if (getPhase() >= 2) {
            targetEclipse = 0.45F;
        } else {
            targetEclipse = 0.0F;
        }

        if (target != null && !isStaggered() && (active == null || !"comet_azur".equals(active.id()))) {
            lookAtEntitySmooth(target);
        }

        actionController.tick(noopCallbacks);

        if (actionController.isInTransition()) {
            double baseFloor = arenaOrigin.equals(BlockPos.ZERO) ? getY() : arenaOrigin.getY();
            // Ascends regally while remaining seated atop her crescent moon!
            setDeltaMovement(0.0, ((baseFloor + 1.85) - getY()) * 0.1, 0.0);
            if (tickCount % 3 == 0) {
                sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.0, getZ(), 14, 1.6, 1.8, 1.6, 0.09);
            }
            return;
        }

        if (isStaggered()) {
            double lowY = arenaOrigin.equals(BlockPos.ZERO) ? getY() : arenaOrigin.getY() + 0.35;
            setDeltaMovement(getDeltaMovement().x * 0.7, (lowY - getY()) * 0.18, getDeltaMovement().z * 0.7);
            return;
        }

        active = actionController.getCurrentAction();
        if (active != null) {
            executeActiveSkill(sl, active, actionController.getActionTick(), target);
            return;
        }

        // Passive (Onyx Spatial Blink): evade close melee rush smoothly when off cooldown
        if (target != null && riftDodgeCooldown <= 0 && distanceToSqr(target) < 4.5 * 4.5 && entityData.get(DATA_DODGE_TICKS) <= 0) {
            performRiftDodge(sl, target);
            return;
        }

        hoverMovement(target);

        if (target != null && !actionController.isBusy() && entityData.get(DATA_DODGE_TICKS) <= 0) {
            if (getPhase() >= 2 && !eclipseUsedOnce && totalEclipseAction != null) {
                eclipseUsedOnce = true;
                actionController.startAction(totalEclipseAction);
                onSkillStarted(sl, "total_eclipse", target);
            } else {
                double dist = distanceTo(target);
                BossAction chosen = actionController.selectNextAction(getPhase(), dist, combatRandom);
                if (chosen != null) {
                    actionController.startAction(chosen);
                    onSkillStarted(sl, chosen.id(), target);
                }
            }
        }
    }

    private void hoverMovement(@Nullable LivingEntity target) {
        double baseFloor = arenaOrigin.equals(BlockPos.ZERO) ? getY() - 0.8 : arenaOrigin.getY();
        double desiredY = baseFloor + (getPhase() >= 2 ? 1.05 : 0.60) + Math.sin(tickCount * 0.06) * 0.25;
        double vx = 0.0, vz = 0.0;
        if (target != null) {
            Vec3 toTarget = target.position().subtract(position());
            double horiz = Math.hypot(toTarget.x, toTarget.z);
            double idealMin = getPhase() >= 2 ? 8.5 : 10.0;
            double idealMax = getPhase() >= 2 ? 14.5 : 16.5;
            if (horiz > idealMax) {
                vx = (toTarget.x / horiz) * 0.26;
                vz = (toTarget.z / horiz) * 0.26;
            } else if (horiz < idealMin && horiz > 0.1) {
                vx = -(toTarget.x / horiz) * 0.18;
                vz = -(toTarget.z / horiz) * 0.18;
            } else if (horiz > 0.1) {
                double sign = ((tickCount / 75) % 2 == 0) ? 1.0 : -1.0;
                vx = (-toTarget.z / horiz) * 0.16 * sign;
                vz = (toTarget.x / horiz) * 0.16 * sign;
            }
        }
        double vy = Mth.clamp((desiredY - getY()) * 0.14, -0.24, 0.24);
        setDeltaMovement(getDeltaMovement().lerp(new Vec3(vx, vy, vz), 0.2));
    }

    private void lookAtEntitySmooth(LivingEntity target) {
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float next = Mth.rotLerp(0.28F, getYRot(), desired);
        setYRot(next);
        yBodyRot = next;
        yHeadRot = next;
    }

    // =========================================================================
    // Passive: 星隙折跃 · 弹道闪避反击 (Onyx Projectile Dodge / Spatial Blink)
    // =========================================================================
    private void performRiftDodge(ServerLevel sl, @Nullable LivingEntity threat) {
        boolean p2 = getPhase() >= 2;
        riftDodgeCooldown = p2 ? 110 : 150;
        entityData.set(DATA_DODGE_TICKS, 14);

        Vec3 oldPos = position();
        double baseFloor = arenaOrigin.equals(BlockPos.ZERO) ? getY() - 0.6 : arenaOrigin.getY();
        int tint = p2 ? 0xEED47EFF : 0xEE6CE8FF;

        // Leave silky spatial rift gate + seated afterimage + delayed cross-star rupture at old spot!
        Vec3 faceVec = threat != null ? threat.position().subtract(oldPos) : Vec3.directionFromRotation(0, getYRot());
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RIFT_GATE,
                oldPos.add(0, 1.8, 0), oldPos.add(faceVec.x, 1.8, faceVec.z), 1.35F, 18, tint);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_AFTERIMAGE,
                oldPos, oldPos, getYRot(), 18, tint);

        // Two crossing spatial fracture slashes suspended at old spot (detonate in 12 ticks!)
        Vec3 c = new Vec3(oldPos.x, baseFloor + 1.35, oldPos.z);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_FRACTURE_SLASH,
                c.add(-3.8, 0.0, -3.8), c.add(3.8, 0.0, 3.8), 0.72F, 18, tint);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_FRACTURE_SLASH,
                c.add(-3.8, 0.0, 3.8), c.add(3.8, 0.0, -3.8), 0.72F, 18, tint);
        pendingDodgeBlastPos = new Vec3(oldPos.x, baseFloor + 0.08, oldPos.z);
        pendingDodgeBlastTicks = 12;

        // Compute clean flanking blink destination clamped well inside the Mirror Sea arena
        Vec3 anchor = threat != null ? threat.position() : getArenaCenter();
        double ang = (threat != null ? Math.atan2(oldPos.z - anchor.z, oldPos.x - anchor.x) : random.nextDouble() * Math.PI * 2.0)
                + (random.nextBoolean() ? 1.55 : -1.55) + (random.nextDouble() - 0.5) * 0.55;
        double dist = 11.5 + random.nextDouble() * 3.5;
        Vec3 dest = clampToArena(new Vec3(anchor.x + Math.cos(ang) * dist, baseFloor + (p2 ? 1.15 : 0.75), anchor.z + Math.sin(ang) * dist));

        moveTo(dest.x, dest.y, dest.z, getYRot(), 0.0F);
        setDeltaMovement(Vec3.ZERO);
        if (threat != null) {
            float newYaw = (float) (Mth.atan2(threat.getZ() - dest.z, threat.getX() - dest.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(newYaw);
            yBodyRot = newYaw;
            yHeadRot = newYaw;
        }

        // Arrival spatial rift gate + audio
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RIFT_GATE,
                dest.add(0, 1.8, 0), anchor.add(0, 1.8, 0), 1.35F, 16, tint);
        sl.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.3F, 1.25F);
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.3F, 1.55F);
    }

    private void detonateRiftDodgeCounter(ServerLevel sl, Vec3 center) {
        boolean p2 = getPhase() >= 2;
        sl.playSound(null, BlockPos.containing(center), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.3F, 1.1F);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR,
                center, center, 4.4F, 16, p2 ? 0xEEDC84FF : 0xEE7CEEFF);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(4.6, 4.0, 4.6), this::isValidVictim)) {
            if (Math.hypot(e.getX() - center.x, e.getZ() - center.z) <= 4.6) {
                e.hurt(sl.damageSources().indirectMagic(this, this), scaledDamage(11.5F));
                Vec3 out = e.position().subtract(center);
                if (out.lengthSqr() > 0.01) {
                    out = out.normalize().scale(0.65);
                    e.push(out.x, 0.32, out.z);
                    e.hurtMarked = true;
                }
            }
        }
    }

    private Vec3 clampToArena(Vec3 pos) {
        if (arenaOrigin.equals(BlockPos.ZERO)) return pos;
        double cx = arenaOrigin.getX() + 0.5;
        double cz = arenaOrigin.getZ() + 0.5;
        double dx = pos.x - cx;
        double dz = pos.z - cz;
        double d = Math.hypot(dx, dz);
        double maxR = LunarExpanseManager.ARENA_PLAY_RADIUS - 7.5;
        if (d > maxR && d > 0.01) {
            return new Vec3(cx + (dx / d) * maxR, pos.y, cz + (dz / d) * maxR);
        }
        return pos;
    }

    // =========================================================================
    // Skill Initialization & Dispatch
    // =========================================================================
    private void onSkillStarted(ServerLevel sl, String id, @Nullable LivingEntity target) {
        switch (id) {
            case "pinion_volley" -> {
                for (int i = 0; i < 6; i++) pinionAimTargets[i] = null;
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.3F, 1.45F);
            }
            case "glintblade_array" -> {
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.35F, 1.45F);
            }
            case "starfall_comet_rain" -> {
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.25F, 1.45F);
            }
            case "mirror_labyrinth_grid" -> {
                Vec3 rawCenter = target != null ? target.position() : getArenaCenter();
                checkerGridCenter = clampToArena(rawCenter);
                checkerGridYaw = random.nextDouble() * (Math.PI * 0.5);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.45F, 1.22F);
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.25F, 1.38F);
            }
            case "orbital_satellites" -> {
                clearOrbitalSatellites(sl);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.4F, 1.32F);
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.3F, 1.45F);
            }
            case "tri_crescent_combo" -> {
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.35F, 1.25F);
            }
            case "astral_danmaku_bloom" -> {
                danmakuBaseAngle = random.nextDouble() * Math.PI * 2.0;
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.45F, 1.25F);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.4F, 1.42F);
            }
            case "comet_azur" -> {
                if (target != null) {
                    Vec3 src = position().add(0, 2.35, 0);
                    Vec3 d = target.getBoundingBox().getCenter().subtract(src);
                    cometBeamYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
                    cometBeamPitch = (float) Mth.clamp(-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG, -24.0, 28.0);
                } else {
                    cometBeamYaw = getYRot();
                    cometBeamPitch = 0.0F;
                }
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.55F, 0.72F);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.6F, 1.15F);
            }
            case "rift_gate_barrage" -> {
                for (int i = 0; i < 6; i++) { riftGateOrigins[i] = null; riftGateTargets[i] = null; }
                sl.playSound(null, blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 0.9F, 1.45F);
            }
            case "catalyst_array" -> {
                clearCatalystNodes(sl);
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.45F, 1.15F);
            }
            case "rift_triple_echo" -> {
                echoBaseAngle = random.nextDouble() * Math.PI * 2.0;
                pendingFractureLines.clear();
                sl.playSound(null, blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.4F, 1.25F);
            }
            case "astral_tempest" -> {
                lastLightningStrikePos = null;
                sl.playSound(null, blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.15F, 1.28F);
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4F, 1.35F);
            }
            case "twin_moons" -> {
                clearTwinMoons(sl);
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.55F, 0.76F);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.65F, 1.05F);
            }
            case "astral_cage" -> {
                cageBaseAngle = random.nextDouble() * Math.PI * 2.0;
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.3F, 1.35F);
            }
            case "total_eclipse" -> {
                prismsBrokenThisEclipse = 0;
                clearEclipsePrisms(sl);
                Vec3 center = getArenaCenter();
                double floorY = arenaOrigin.equals(BlockPos.ZERO) ? getY() : arenaOrigin.getY();
                int[][] offsets = {{-14, -14}, {14, -14}, {-14, 14}, {14, 14}};
                for (int i = 0; i < offsets.length; i++) {
                    AstralPrismEntity prism = ModRegistries.ASTRAL_PRISM.get().create(sl);
                    if (prism != null) {
                        int px = Mth.floor(center.x) + offsets[i][0];
                        int pz = Mth.floor(center.z) + offsets[i][1];
                        int py = Mth.floor(floorY);
                        prism.moveTo(px + 0.5, py, pz + 0.5, 0.0F, 0.0F);
                        prism.configure(new BlockPos(px, py, pz), i, getUUID());
                        prism.setTemporary(true, 115);
                        prism.setCharging(true);
                        sl.addFreshEntity(prism);
                        sl.sendParticles(ParticleTypes.END_ROD, px + 0.5, py + 1.8, pz + 0.5, 16, 0.45, 0.9, 0.45, 0.08);
                    }
                }
                LunarCrescentWaveEntity moon = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
                if (moon != null) {
                    moon.initFallingMoon(this, center.x, floorY + 26.0, floorY + 4.0, center.z, 72);
                    sl.addFreshEntity(moon);
                    activeFallingMoonId = moon.getUUID();
                }
                sl.playSound(null, blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.15F, 1.35F);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.6F, 0.7F);
                ModNetworking.broadcastCameraShake(sl, position(), 0.75F, 36);
            }
            default -> {}
        }
    }

    private void executeActiveSkill(ServerLevel sl, BossAction action, int tick, @Nullable LivingEntity target) {
        double baseFloor = arenaOrigin.equals(BlockPos.ZERO) ? getY() - 0.5 : arenaOrigin.getY();
        switch (action.id()) {
            case "pinion_volley" -> tickPinionVolley(sl, tick, target, baseFloor);
            case "tidal_pulse" -> tickTidalPulse(sl, tick, target, baseFloor);
            case "glintblade_array" -> tickGlintbladeArray(sl, tick, target, baseFloor);
            case "starfall_comet_rain" -> tickStarfallCometRain(sl, tick, target, baseFloor);
            case "mirror_labyrinth_grid" -> tickMirrorLabyrinthGrid(sl, tick, target, baseFloor);
            case "orbital_satellites" -> tickOrbitalSatellites(sl, tick, target, baseFloor);
            case "tri_crescent_combo" -> tickTriCrescentCombo(sl, tick, target, baseFloor);
            case "astral_danmaku_bloom" -> tickAstralDanmakuBloom(sl, tick, target, baseFloor);
            case "comet_azur" -> tickCometAzur(sl, tick, target, baseFloor);
            case "rift_gate_barrage" -> tickRiftGateBarrage(sl, tick, target, baseFloor);
            case "catalyst_array" -> tickCatalystArray(sl, tick, target, baseFloor);
            case "rift_triple_echo" -> tickRiftTripleEcho(sl, tick, target, baseFloor);
            case "astral_tempest" -> tickAstralTempest(sl, tick, target, baseFloor);
            case "twin_moons" -> tickTwinMoons(sl, tick, target, baseFloor);
            case "crescent_chakram" -> tickCrescentChakram(sl, tick, target, baseFloor);
            case "astral_cage" -> tickAstralCage(sl, tick, target, baseFloor);
            case "total_eclipse" -> tickTotalEclipse(sl, tick, target, baseFloor);
            default -> setDeltaMovement(Vec3.ZERO);
        }
    }

    // 1. 浮游六棱 · 苍星齐射
    private void tickPinionVolley(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + (getPhase() >= 2 ? 1.5 : 0.9)) - getY()) * 0.14, 0.0);
        boolean p2 = getPhase() >= 2;
        for (int i = 0; i < 6; i++) {
            int warnTick = 8 + i * 5;
            int fireTick = warnTick + 8;
            if (tick == warnTick) {
                Vec3 src = pinionWorldPos(i);
                Vec3 aim = target != null
                        ? target.position().add(0, 1.0, 0).add(target.getDeltaMovement().scale(p2 ? 5.5 : 2.5))
                        : getArenaCenter().add(0, 1.0, 0);
                Vec3 dir = aim.subtract(src);
                if (dir.lengthSqr() < 0.01) dir = Vec3.directionFromRotation(0.0F, getYRot());
                Vec3 end = src.add(dir.normalize().scale(40.0));
                pinionAimTargets[i] = end;
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RAY,
                        src, end, 0.16F, 9, p2 ? 0x99DF8CFF : 0x998CF4FF);
                sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.9F, 1.15F + i * 0.1F);
            } else if (tick == fireTick && pinionAimTargets[i] != null) {
                Vec3 src = pinionWorldPos(i);
                Vec3 end = pinionAimTargets[i];
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RAY,
                        src, end, 0.50F, 7, p2 ? 0xFFE296FF : 0xFF9AF6FF);
                sl.playSound(null, blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.HOSTILE, 0.95F, 1.45F + i * 0.06F);
                damageAlongSegment(sl, src, end, 0.62, scaledDamage(8.5F));
            }
        }
    }

    private Vec3 pinionWorldPos(int idx) {
        boolean left = (idx % 2 == 0);
        int row = idx / 2;
        double side = (left ? 1.0 : -1.0) * (row == 1 ? 2.15 : 1.75);
        double height = 3.2 - row * 0.65;
        float rad = (float) Math.toRadians(getYRot());
        return new Vec3(getX() + Math.cos(rad) * side, getY() + height, getZ() + Math.sin(rad) * side);
    }

    private void spawnWave(ServerLevel sl, Vec3 origin, Vec3 dir, float rollDeg, float radius,
                           float dmg, double floorY, boolean phaseTwo, int bladeStyle, double speed) {
        LunarCrescentWaveEntity wave = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
        if (wave != null) {
            wave.initCrescentWave(this, origin, dir, rollDeg, radius, dmg, floorY, phaseTwo, bladeStyle, speed);
            sl.addFreshEntity(wave);
        }
    }

    /**
     * Applies smooth sustained gravitational pull toward {@code anchor}.
     * Uses an additive client-side impulse packet for {@link ServerPlayer}s because player movement is
     * client-authoritative (plain server-side {@code push()} is ignored unless hurtMarked).
     */
    private void applyGravitationalPull(ServerLevel sl, Vec3 anchor, double minR, double maxR, double strength) {
        AABB box = new AABB(anchor, anchor).inflate(maxR, 14.0, maxR);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
            double dx = anchor.x - e.getX();
            double dz = anchor.z - e.getZ();
            double d = Math.hypot(dx, dz);
            if (d > minR && d < maxR) {
                double falloff = 0.72 + 0.28 * (1.0 - d / maxR);
                double ax = (dx / d) * strength * falloff;
                double az = (dz / d) * strength * falloff;
                if (e instanceof ServerPlayer sp) {
                    ModNetworking.sendPlayerImpulse(sp, ax, 0.0, az);
                } else {
                    e.push(ax, 0.0, az);
                    e.hurtMarked = true;
                }
            }
        }
    }

    // 2. 镜海潮汐 · 浮月牵引 (42 格真实持续引力牵引 + 22/38 格双波冲击)
    private void tickTidalPulse(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 0.80) - getY()) * 0.14, 0.0);
        boolean p2 = getPhase() >= 2;
        if (tick < 18) {
            applyGravitationalPull(sl, position(), 3.2, 42.0, 0.165);
            if (tick == 2) {
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.45F, 0.72F);
                Vec3 floor = new Vec3(getX(), baseFloor + 0.08, getZ());
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                        floor, floor.add(0.0, 1.0, 0.0),
                        22.0F, 17, p2 ? 0xCCD87EFF : 0xCC7CE6FF);
            }
        } else if (tick == 20 || tick == 32) {
            boolean outerWave = (tick == 32);
            float ringR = outerWave ? 38.0F : 22.0F;
            float innerSafe = outerWave ? 19.5F : 0.0F;
            Vec3 center = new Vec3(getX(), baseFloor + 0.08, getZ());
            sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.25F, 1.25F);
            // Encode innerSafe into end.y so Wave 2 visibly begins at the 19.5-block safe border and sweeps outward to 38.0!
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    center, center.add(0.0, innerSafe, 0.0), ringR, 18, p2 ? 0xEEDB88FF : 0xEE8CF2FF);
            if (!outerWave) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                        center, center, 38.0F, 12, p2 ? 0x99D87EFF : 0x997CE6FF);
            }
            ModNetworking.broadcastCameraShake(sl, center, 0.65F, 16);
            activeTwinWaves.add(new ActiveTwinWave(center, baseFloor, innerSafe, ringR, 18, true, scaledDamage(13.5F)));
        }
    }

    // 3. 辉月剑阵 · 延迟锁敌飞刃 (Rennala Glintblade Phalanx — P1 6柄 / P2 10柄)
    private void tickGlintbladeArray(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        setDeltaMovement(0.0, ((baseFloor + (p2 ? 1.5 : 1.0)) - getY()) * 0.14, 0.0);
        if (tick == 8) {
            int count = p2 ? 10 : 6;
            Vec3 fwd = target != null
                    ? new Vec3(target.getX() - getX(), 0, target.getZ() - getZ())
                    : Vec3.directionFromRotation(0.0F, getYRot());
            fwd = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : Vec3.directionFromRotation(0.0F, getYRot());
            Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
            float dmg = scaledDamage(p2 ? 10.5F : 9.5F);
            for (int i = 0; i < count; i++) {
                float f = count > 1 ? (i / (float) (count - 1)) : 0.5F;
                float arcAng = Mth.lerp(f, -1.25F, 1.25F);
                double lateral = Mth.sin(arcAng) * (p2 ? 5.6 : 4.2);
                double up = 2.6 + Mth.cos(arcAng) * 2.2;
                double back = -0.6 - Math.abs(Mth.sin(arcAng)) * 0.8;
                Vec3 pos = position().add(right.scale(lateral)).add(fwd.scale(back)).add(0, up, 0);
                LunarOrbEntity blade = ModRegistries.LUNAR_ORB.get().create(sl);
                if (blade != null) {
                    int delay = (p2 ? 12 : 14) + i * (p2 ? 2 : 3);
                    blade.initGlintblade(this, target, pos, delay, dmg, baseFloor, p2);
                    sl.addFreshEntity(blade);
                }
            }
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 3.8, 0), position().add(0, 3.8, 0), 3.2F, 14, p2 ? 0xFFE296FF : 0xFF8CF2FF);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.4F, 1.35F);
        }
    }

    // 4. 星穹散射 · 弧光彗星雨 (Rennala Blooming Curving Comet Rain — P1 8枚 / P2 12枚)
    private void tickStarfallCometRain(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        setDeltaMovement(0.0, ((baseFloor + (p2 ? 1.8 : 1.2)) - getY()) * 0.14, 0.0);
        if (tick == 10 || (p2 && tick == 20)) {
            int count = p2 ? 6 : 8;
            Vec3 origin = position().add(0, 4.2, 0);
            Vec3 fallback = target != null ? target.position() : getArenaCenter();
            float dmg = scaledDamage(p2 ? 12.0F : 10.5F);
            for (int i = 0; i < count; i++) {
                double ang = (Math.PI * 2.0 * i) / count + (tick * 0.17);
                double spd = 0.65 + (i % 2) * 0.16;
                Vec3 outVel = new Vec3(Math.cos(ang) * spd, 0.36 + (i % 3) * 0.08, Math.sin(ang) * spd);
                AstralMeteorEntity comet = ModRegistries.ASTRAL_METEOR.get().create(sl);
                if (comet != null) {
                    comet.launchArcComet(this, target, origin, outVel, fallback, baseFloor,
                            11 + (i % 3) * 2, dmg, p2 ? 3.8F : 3.4F, p2);
                    sl.addFreshEntity(comet);
                }
            }
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    origin, origin, 3.8F, 16, p2 ? 0xFFE092FF : 0xFF88EEFF);
            sl.playSound(null, blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 1.35F, 1.3F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.3F, 1.5F);
        }
    }

    // 5. 镜海星盘 · 棋盘光廊 (5×5 旋转几何棋盘 — P1 2连奇偶翻转 / P2 3连快节奏翻转！)
    private void tickMirrorLabyrinthGrid(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        setDeltaMovement(0.0, ((baseFloor + (p2 ? 2.1 : 1.45)) - getY()) * 0.14, 0.0);

        if (!p2) {
            if (tick == 6) {
                spawnCheckerGridBeat(sl, baseFloor, 0, 18, false, 1.25F);
            } else if (tick == 32) {
                spawnCheckerGridBeat(sl, baseFloor, 1, 18, false, 1.45F);
            }
        } else {
            if (tick == 6) {
                spawnCheckerGridBeat(sl, baseFloor, 0, 15, true, 1.25F);
            } else if (tick == 26) {
                spawnCheckerGridBeat(sl, baseFloor, 1, 15, true, 1.42F);
            } else if (tick == 46) {
                spawnCheckerGridBeat(sl, baseFloor, 0, 15, true, 1.62F);
            }
        }
    }

    private void spawnCheckerGridBeat(ServerLevel sl, double baseFloor, int parity, int warnTicks, boolean p2, float chimePitch) {
        double cellSize = 5.4;
        int dim = 5;
        Vec3 c = new Vec3(checkerGridCenter.x, baseFloor + 0.08, checkerGridCenter.z);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_CHECKER_GRID,
                c, new Vec3(checkerGridYaw, cellSize, (parity == 0 ? 1.0 : -1.0) * warnTicks),
                (float) dim, warnTicks + 12, p2 ? 0xEEDC84FF : 0xEE7CEEFF);
        pendingGridWaves.add(new PendingGridWave(c, checkerGridYaw, cellSize, dim, parity, baseFloor,
                scaledDamage(p2 ? 13.5F : 11.5F), warnTicks));
        sl.playSound(null, BlockPos.containing(c), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.35F, chimePitch);
    }

    // 6. 朔望星轨 · 环绕卫星阵 (P1 4颗 / P2 6颗迷你双层立方体星核螺旋外扩→停顿闪烁→反向回缩聚爆！)
    private void tickOrbitalSatellites(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        setDeltaMovement(0.0, ((baseFloor + (p2 ? 1.50 : 1.05)) - getY()) * 0.14, 0.0);

        if (tick == 10) {
            clearOrbitalSatellites(sl);
            int count = p2 ? 6 : 4;
            double baseAng = random.nextDouble() * Math.PI * 2.0;
            // Expanded wide arena orbital range (28 / 32 blocks) with continuous same-direction spiral out & in!
            double maxR = p2 ? 32.0 : 28.0;
            double angSpd = p2 ? 0.120 : 0.105;
            float contactDmg = scaledDamage(p2 ? 10.5F : 9.0F);
            float burstR = p2 ? 14.0F : 11.0F;
            float burstDmg = scaledDamage(p2 ? 13.5F : 11.5F);

            for (int i = 0; i < count; i++) {
                double ang = baseAng + i * (Math.PI * 2.0 / count);
                LunarCrescentWaveEntity sat = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
                if (sat != null) {
                    boolean dark = p2 && (i % 2 == 1);
                    sat.initOrbitalSatellite(this, ang, maxR, angSpd, i, 80, contactDmg, burstR, burstDmg, baseFloor, dark);
                    sl.addFreshEntity(sat);
                    activeSatelliteIds.add(sat.getUUID());
                }
            }
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 1.8, 0), position().add(0, 1.8, 0), 3.6F, 14, p2 ? 0xFFE294FF : 0xFF88F2FF);
            sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4F, 1.38F);
        }
    }

    public void onOrbitalSatellitesConverged(Vec3 center, double floorY, float burstRadius, float burstDamage) {
        if (!(level() instanceof ServerLevel sl) || !isAlive()) return;
        activeSatelliteIds.clear();
        boolean p2 = getPhase() >= 2;
        sl.playSound(null, BlockPos.containing(center), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.55F, 0.92F);
        sl.playSound(null, BlockPos.containing(center), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.25F, 1.35F);
        ModNetworking.broadcastCameraShake(sl, center, 0.72F, 14);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                center, center, burstRadius, 14, p2 ? 0xEEDC88FF : 0xEE84F2FF);
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                center.add(0, 1.4, 0), center.add(0, 1.4, 0), 4.2F, 16, p2 ? 0xFFE49EFF : 0xFF94F6FF);
        activeTwinWaves.add(new ActiveTwinWave(center, floorY, 0.0F, burstRadius, 14, true, burstDamage));
    }

    private void clearOrbitalSatellites(ServerLevel sl) {
        for (UUID id : activeSatelliteIds) {
            if (sl.getEntity(id) instanceof LunarCrescentWaveEntity s && s.isAlive()) {
                s.discard();
            }
        }
        activeSatelliteIds.clear();
    }

    // 7. 三象月斩 · 跃侧伏星刃 (连续三道光刃：1 低横跳躲 → 2 竖斩走位躲 → 3 高横蹲下躲！)
    private void tickTriCrescentCombo(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        setDeltaMovement(0.0, ((baseFloor + (p2 ? 1.40 : 0.95)) - getY()) * 0.14, 0.0);

        int t1 = 10;
        int t2 = p2 ? 24 : 26;
        int t3 = p2 ? 38 : 42;
        if (tick != t1 && tick != t2 && tick != t3) return;

        Vec3 dir = target != null
                ? new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ())
                : Vec3.directionFromRotation(0.0F, getYRot());
        if (dir.lengthSqr() < 1e-4) dir = Vec3.directionFromRotation(0.0F, getYRot());
        dir = dir.normalize();

        double spd = p2 ? 1.02 : 0.94;
        float wideR = 13.5F; // Double-width (~27-block) horizontal crescent blades!
        double backOff = wideR - 2.2; // Keeps crescent front crest spawning right in front of Boss even at close range!
        if (tick == t1) {
            // Blade 1: Wide low horizontal sweep (visual height floorY + 0.50) -> JUMP to dodge!
            Vec3 origin = new Vec3(getX() - dir.x * backOff, baseFloor - 0.32, getZ() - dir.z * backOff);
            spawnWave(sl, origin, dir, 0.0F, wideR, scaledDamage(p2 ? 12.5F : 10.5F), baseFloor, false,
                    LunarCrescentWaveEntity.BLADE_LOW_JUMP, spd);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 1.0, 0), position().add(0, 1.0, 0), 2.4F, 10, 0xFF7CEEFF);
            sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.45F, 1.05F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.25F, 1.15F);
        } else if (tick == t2) {
            // Blade 2: Tall vertical guillotine crescent (roll = 90°) -> SIDESTEP to dodge!
            Vec3 origin = new Vec3(getX(), baseFloor + 1.55, getZ());
            spawnWave(sl, origin, dir, 90.0F, 5.4F, scaledDamage(p2 ? 13.0F : 11.0F), baseFloor, true,
                    LunarCrescentWaveEntity.BLADE_VERTICAL_SIDESTEP, spd + 0.06);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 2.2, 0), position().add(0, 2.2, 0), 2.6F, 10, 0xFFBC7EFF);
            sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.50F, 1.28F);
            sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.20F, 1.32F);
        } else {
            // Blade 3: Wide head-level horizontal sweep (visual center floorY + 1.72, spans 1.645..1.795 — cleanly clears crouching head 1.50 & eyes 1.27 while slicing standing 1.80!) -> CROUCH to dodge!
            Vec3 origin = new Vec3(getX() - dir.x * backOff, baseFloor + 0.90, getZ() - dir.z * backOff);
            spawnWave(sl, origin, dir, 0.0F, wideR, scaledDamage(p2 ? 13.5F : 11.5F), baseFloor, true,
                    LunarCrescentWaveEntity.BLADE_HIGH_CROUCH, spd);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 2.5, 0), position().add(0, 2.5, 0), 2.8F, 12, 0xFFF288FF);
            sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.55F, 1.52F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.35F, 1.48F);
        }
    }

    // 8. 星穹万华 · 苍月弹幕轮 (Boss 回到场地中心，向四面八方发射多波高密度但有清晰走位空隙的螺旋弹幕！)
    private void tickAstralDanmakuBloom(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        boolean p2 = getPhase() >= 2;
        Vec3 centerHover = new Vec3(getArenaCenter().x, baseFloor + 1.85, getArenaCenter().z);
        Vec3 toCenter = centerHover.subtract(position());
        // Glide briskly back to arena center during windup, then hover steadily at center while blooming waves
        double pullScale = tick < 20 ? 0.24 : 0.14;
        Vec3 move = toCenter.scale(pullScale);
        if (move.lengthSqr() > 1.44) {
            move = move.normalize().scale(1.20);
        }
        setDeltaMovement(move);

        if (tick == 4) {
            Vec3 cFloor = new Vec3(getArenaCenter().x, baseFloor + 0.08, getArenaCenter().z);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                    cFloor, cFloor, 12.0F, 16, p2 ? 0xCCD87EFF : 0xCC7CEEFF);
        }

        int waveIdx = -1;
        if (!p2) {
            if (tick >= 20 && tick <= 80 && (tick - 20) % 12 == 0) {
                waveIdx = (tick - 20) / 12; // 6 waves: 20, 32, 44, 56, 68, 80
            }
        } else {
            if (tick >= 20 && tick <= 83 && (tick - 20) % 9 == 0) {
                waveIdx = (tick - 20) / 9; // 8 waves: 20, 29, 38, 47, 56, 65, 74, 83
            }
        }
        if (waveIdx < 0) return;

        int bolts;
        double waveAngleOffset;
        boolean magenta;
        double speed;
        float dmg;
        if (!p2) {
            bolts = 16; // 22.5° spacing -> clear weaveable lanes!
            waveAngleOffset = danmakuBaseAngle + waveIdx * (Math.PI / bolts);
            magenta = (waveIdx % 2 == 1);
            speed = 0.52;
            dmg = scaledDamage(7.5F);
        } else {
            boolean alt = (waveIdx % 2 == 1);
            bolts = alt ? 18 : 20; // Alternating 20-spoke CW & 18-spoke CCW blooming petals with clear dodge gaps!
            waveAngleOffset = danmakuBaseAngle + (alt ? -waveIdx * 0.22 : waveIdx * 0.18);
            magenta = alt;
            speed = alt ? 0.54 : 0.60;
            dmg = scaledDamage(8.5F);
        }

        double boltY = baseFloor + 1.05;
        double spawnX = getX();
        double spawnZ = getZ();
        for (int i = 0; i < bolts; i++) {
            double ang = waveAngleOffset + (Math.PI * 2.0 * i) / bolts;
            Vec3 dir = new Vec3(Math.cos(ang), 0.0, Math.sin(ang));
            Vec3 spawnPos = new Vec3(spawnX + dir.x * 1.45, boltY, spawnZ + dir.z * 1.45);
            LunarOrbEntity bolt = ModRegistries.LUNAR_ORB.get().create(sl);
            if (bolt != null) {
                bolt.initDanmakuBolt(this, spawnPos, dir, speed, dmg, baseFloor, 82, magenta);
                sl.addFreshEntity(bolt);
            }
        }
        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                new Vec3(spawnX, boltY + 0.4, spawnZ), new Vec3(spawnX, boltY + 0.4, spawnZ),
                3.2F, 10, magenta ? 0xFFE296FF : 0xFF88F2FF);
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE,
                1.35F, 1.15F + (waveIdx % 4) * 0.14F);
    }

    // 5. 彗星苍穹 · 持续星流炮 (Rennala Comet Azur Sustained Mega-Beam!)
    private void tickCometAzur(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 1.85) - getY()) * 0.14, 0.0);
        Vec3 muzzle = position().add(0, 2.35, 0);

        if (tick < 23) {
            if (target != null) {
                Vec3 d = target.getBoundingBox().getCenter().subtract(muzzle);
                float goalYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
                float goalPitch = (float) Mth.clamp(-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG, -22.0, 26.0);
                cometBeamYaw = Mth.rotLerp(0.24F, cometBeamYaw, goalYaw);
                cometBeamPitch = Mth.lerp(0.24F, cometBeamPitch, goalPitch);
            }
            setYRot(cometBeamYaw);
            yBodyRot = cometBeamYaw;
            yHeadRot = cometBeamYaw;

            if (tick % 2 == 0) {
                Vec3 dir = Vec3.directionFromRotation(cometBeamPitch, cometBeamYaw);
                Vec3 end = muzzle.add(dir.scale(48.0));
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_COMET_BEAM,
                        muzzle, end, 0.28F, 3, 0xEED884FF);
            }
            if (tick == 12) {
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.4F, 1.55F);
            }
        } else if (tick <= 66) {
            // Very slow stately yaw sweep (~0.55 deg/tick ~ 11 deg/s) so players can decisively flank the mega-beam!
            if (target != null) {
                Vec3 d = target.getBoundingBox().getCenter().subtract(muzzle);
                float goalYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
                float diff = Mth.wrapDegrees(goalYaw - cometBeamYaw);
                cometBeamYaw += Mth.clamp(diff, -0.55F, 0.55F);
                float goalPitch = (float) Mth.clamp(-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG, -18.0, 24.0);
                cometBeamPitch = Mth.lerp(0.035F, cometBeamPitch, goalPitch);
            }
            setYRot(cometBeamYaw);
            yBodyRot = cometBeamYaw;
            yHeadRot = cometBeamYaw;

            Vec3 dir = Vec3.directionFromRotation(cometBeamPitch, cometBeamYaw);
            Vec3 end = muzzle.add(dir.scale(48.0));
            if (tick == 23) {
                sl.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.6F, 0.92F);
                sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.4F, 0.85F);
                ModNetworking.broadcastCameraShake(sl, muzzle, 1.05F, 44);
            }
            if (tick == 23 || (tick > 23 && (tick - 23) % 2 == 0)) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_COMET_BEAM,
                        muzzle, end, 1.65F, 4, 0xFFE28CFF);
            }
            if ((tick - 23) % 4 == 0) {
                damageAlongSegment(sl, muzzle, end, 2.05, scaledDamage(7.0F));
                sl.playSound(null, blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.HOSTILE, 0.85F, 0.72F);
            }
        }
    }

    // 7. 万隙星门 · 空间门扉齐射 (Onyx 6-Portal Barrage!)
    private void tickRiftGateBarrage(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 2.0) - getY()) * 0.14, 0.0);
        Vec3 focus = target != null ? target.position().add(0, 1.0, 0) : getArenaCenter().add(0, 1.0, 0);

        if (tick == 6) {
            double baseAng = random.nextDouble() * Math.PI * 2.0;
            for (int i = 0; i < 6; i++) {
                double ang = baseAng + i * (Math.PI / 3.0);
                double rad = 10.5 + (i % 2) * 2.4;
                double h = 2.0 + (i % 3) * 1.1;
                Vec3 portalPos = clampToArena(new Vec3(focus.x + Math.cos(ang) * rad, baseFloor + h, focus.z + Math.sin(ang) * rad));
                Vec3 aimFar = portalPos.add(focus.subtract(portalPos).normalize().scale(30.0));
                riftGateOrigins[i] = portalPos;
                riftGateTargets[i] = focus;
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RIFT_GATE,
                        portalPos, aimFar, 1.25F, 30, 0xEEDB84FF);
            }
            sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.3F, 1.45F);
        } else if (tick == 22) {
            float dmg = scaledDamage(11.0F);
            for (int i = 0; i < 6; i++) {
                if (riftGateOrigins[i] == null) continue;
                Vec3 origin = riftGateOrigins[i];
                // Fire strictly along each portal's locked sightline so warning laser and lance trajectory match 100%!
                Vec3 lockedTarget = riftGateTargets[i] != null ? riftGateTargets[i] : focus;
                Vec3 aim = lockedTarget.subtract(origin);
                LunarOrbEntity lance = ModRegistries.LUNAR_ORB.get().create(sl);
                if (lance != null) {
                    lance.initPortalLance(this, origin, aim, dmg, baseFloor, true);
                    sl.addFreshEntity(lance);
                }
            }
            sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.5F, 1.25F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.4F, 1.6F);
        }
    }

    // 8. 星仪催化阵 · 镜海连线引爆 (Onyx Catalyst Hex-Web + Domino Pillars!)
    private void tickCatalystArray(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 2.4) - getY()) * 0.14, 0.0);
        if (tick == 8) {
            clearCatalystNodes(sl);
            Vec3 center = target != null ? clampToArena(target.position()) : getArenaCenter();
            double baseAng = random.nextDouble() * Math.PI * 2.0;
            double hexR = 14.5;
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                    new Vec3(center.x, baseFloor + 0.08, center.z), new Vec3(center.x, baseFloor + 0.08, center.z),
                    (float) (hexR + 2.0), 28, 0xCCE084FF);
            for (int i = 0; i < 6; i++) {
                double ang = baseAng + i * (Math.PI / 3.0);
                Vec3 p = clampToArena(new Vec3(center.x + Math.cos(ang) * hexR, baseFloor + 1.0, center.z + Math.sin(ang) * hexR));
                AstralPrismEntity node = ModRegistries.ASTRAL_PRISM.get().create(sl);
                if (node != null) {
                    BlockPos bp = BlockPos.containing(p.x, baseFloor, p.z);
                    node.moveTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, 0.0F, 0.0F);
                    node.configure(bp, i, getUUID());
                    node.setCatalystMode(true);
                    node.setTemporary(true, 78);
                    sl.addFreshEntity(node);
                    catalystIds[i] = node.getUUID();
                }
            }
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.5F, 1.15F);
        } else if (tick >= 14 && tick < 68 && tick % 5 == 0) {
            float fenceDmg = scaledDamage(7.0F);
            for (int i = 0; i < 6; i++) {
                AstralPrismEntity a = getCatalystNode(sl, i);
                AstralPrismEntity b = getCatalystNode(sl, (i + 1) % 6);
                if (a != null && b != null) {
                    damageAlongSegment(sl, a.position().add(0, 1.65, 0), b.position().add(0, 1.65, 0), 0.48, fenceDmg);
                }
            }
        }

        if (tick >= 36 && tick <= 66 && (tick - 36) % 6 == 0) {
            int idx = (tick - 36) / 6;
            AstralPrismEntity node = getCatalystNode(sl, idx);
            if (node != null) {
                Vec3 blast = new Vec3(node.getX(), baseFloor + 0.08, node.getZ());
                node.discard();
                catalystIds[idx] = null;
                sl.playSound(null, BlockPos.containing(blast), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.35F, 0.85F);
                sl.playSound(null, BlockPos.containing(blast), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.2F, 1.35F);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR,
                        blast, blast, 7.2F, 22, 0xFFDC84FF);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                        blast, blast, 8.2F, 14, 0xEEE29CFF);
                ModNetworking.broadcastCameraShake(sl, blast, 0.72F, 12);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(blast, blast).inflate(7.5, 8.0, 7.5), this::isValidVictim)) {
                    if (Math.hypot(e.getX() - blast.x, e.getZ() - blast.z) <= 7.4) {
                        e.hurt(sl.damageSources().indirectMagic(this, this), scaledDamage(14.5F));
                        e.push(0.0, 0.45, 0.0);
                        e.hurtMarked = true;
                    }
                }
            }
        } else if (tick == 76) {
            clearCatalystNodes(sl);
        }
    }

    @Nullable
    private AstralPrismEntity getCatalystNode(ServerLevel sl, int idx) {
        if (idx < 0 || idx >= catalystIds.length || catalystIds[idx] == null) return null;
        if (sl.getEntity(catalystIds[idx]) instanceof AstralPrismEntity p && p.isAlive() && !p.isShattered()) {
            return p;
        }
        return null;
    }

    private void clearCatalystNodes(ServerLevel sl) {
        for (int i = 0; i < catalystIds.length; i++) {
            AstralPrismEntity p = getCatalystNode(sl, i);
            if (p != null) p.discard();
            catalystIds[i] = null;
        }
    }

    public void onCatalystShattered(AstralPrismEntity node) {
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, node.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.1F, 1.4F);
        }
    }

    // 9. 裂空三折 · 镜面回响斩 (Onyx Triple Blink + 6 Simultaneous Spatial Fractures!)
    private void tickRiftTripleEcho(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 1.25) - getY()) * 0.14, 0.0);
        Vec3 focus = target != null ? target.position() : getArenaCenter();

        if (tick == 10 || tick == 20 || tick == 30) {
            int step = (tick - 10) / 10;
            Vec3 oldPos = position();
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_AFTERIMAGE,
                    oldPos, oldPos, getYRot(), 24, 0xEED87EFF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RIFT_GATE,
                    oldPos.add(0, 1.8, 0), focus.add(0, 1.8, 0), 1.3F, 14, 0xEED87EFF);

            double ang = (step * (Math.PI * 2.0 / 3.0)) + echoBaseAngle;
            Vec3 dest = clampToArena(new Vec3(focus.x + Math.cos(ang) * 9.5, baseFloor + 1.15, focus.z + Math.sin(ang) * 9.5));
            moveTo(dest.x, dest.y, dest.z, getYRot(), 0.0F);
            float faceYaw = (float) (Mth.atan2(focus.z - dest.z, focus.x - dest.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(faceYaw);
            yBodyRot = faceYaw;
            yHeadRot = faceYaw;

            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RIFT_GATE,
                    dest.add(0, 1.8, 0), focus.add(0, 1.8, 0), 1.3F, 14, 0xEED87EFF);
            sl.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.2F, 1.3F + step * 0.12F);
            sl.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.4F, 1.1F + step * 0.15F);

            int remainToRupture = Math.max(8, 46 - tick);
            int totalFxDur = (int) Math.round(remainToRupture / 0.62);
            Vec3 dir = new Vec3(focus.x - dest.x, 0, focus.z - dest.z);
            if (dir.lengthSqr() < 0.01) dir = new Vec3(0, 0, 1);
            dir = dir.normalize();
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            Vec3 floorFocus = new Vec3(focus.x, baseFloor, focus.z);
            for (int k = -1; k <= 1; k += 2) {
                Vec3 mid = floorFocus.add(side.scale(k * 2.35)).add(0, 0.90, 0);
                // Extended arena-spanning fracture cuts (~37.5 blocks long) with exact bounding-box line intersection hitbox!
                Vec3 a = mid.subtract(dir.scale(18.5)).add(side.scale(-k * 3.8));
                Vec3 b = mid.add(dir.scale(18.5)).add(side.scale(k * 3.8));
                pendingFractureLines.add(new Vec3[]{a, b});
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_FRACTURE_SLASH,
                        a, b, 0.72F, totalFxDur, 0xFFE28CFF);
            }
        } else if (tick == 46) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.6F, 0.85F);
            sl.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.1F, 1.35F);
            ModNetworking.broadcastCameraShake(sl, focus, 0.95F, 18);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    new Vec3(focus.x, baseFloor + 0.08, focus.z), new Vec3(focus.x, baseFloor + 0.08, focus.z),
                    14.5F, 16, 0xFFDC88FF);
            float dmg = scaledDamage(13.5F);
            for (Vec3[] seg : pendingFractureLines) {
                damageIntersectingSegment(sl, seg[0], seg[1], dmg);
            }
            pendingFractureLines.clear();
        }
    }

    // 10. 星穹天罚 · 紫电陨雷阵 (Astral Tempest — 6 chasing + 3 flank purple-gold thunderbolts with chaining arcs!)
    private void tickAstralTempest(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 2.55) - getY()) * 0.14, 0.0);
        Vec3 focus = target != null ? target.position() : getArenaCenter();
        Vec3 vel = target != null ? target.getDeltaMovement() : Vec3.ZERO;

        if (tick == 6) {
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                    new Vec3(getX(), baseFloor + 0.08, getZ()), new Vec3(getX(), baseFloor + 0.08, getZ()),
                    9.0F, 16, 0xCCE084FF);
        }

        boolean isChaser = (tick == 10 || tick == 16 || tick == 22 || tick == 28 || tick == 34 || tick == 40);
        boolean isFlank = (tick == 13 || tick == 25 || tick == 37);
        if (isChaser || isFlank) {
            Vec3 strikePos;
            Vec3 chainFrom = null;
            float blastR;
            float dmg;

            if (isChaser) {
                Vec3 lead = focus.add(vel.x * 3.6, 0.0, vel.z * 3.6);
                strikePos = clampToArena(new Vec3(lead.x, baseFloor + 0.08, lead.z));
                if (lastLightningStrikePos != null && lastLightningStrikePos.distanceToSqr(strikePos) > 4.0
                        && lastLightningStrikePos.distanceToSqr(strikePos) <= 19.5 * 19.5) {
                    chainFrom = lastLightningStrikePos;
                }
                lastLightningStrikePos = strikePos;
                blastR = 3.75F;
                dmg = scaledDamage(13.0F);
            } else {
                double flankAng = random.nextDouble() * Math.PI * 2.0;
                strikePos = clampToArena(new Vec3(focus.x + Math.cos(flankAng) * 6.8, baseFloor + 0.08, focus.z + Math.sin(flankAng) * 6.8));
                blastR = 3.45F;
                dmg = scaledDamage(11.5F);
            }

            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_STAR_LIGHTNING,
                    strikePos, chainFrom != null ? chainFrom : strikePos,
                    blastR, 26, 0xFFE28CFF);
            pendingStarLightnings.add(new PendingStarLightning(strikePos, chainFrom, baseFloor, blastR, dmg, 14));
            sl.playSound(null, BlockPos.containing(strikePos), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.HOSTILE, 1.2F, 1.38F + (tick / 60.0F) * 0.35F);
        }
    }

    // 11. 双月坠击 · 满月与暗月 (Rellana's Twin Moons — Full Moon -> Dark Moon -> Scepter Slam 3-beat jump waves!)
    private void tickTwinMoons(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        if (tick < 62) {
            setDeltaMovement(0.0, ((baseFloor + 4.8) - getY()) * 0.13, 0.0);
        } else if (tick < 78) {
            setDeltaMovement(0.0, ((baseFloor + 1.35) - getY()) * 0.18, 0.0);
        } else {
            setDeltaMovement(0.0, ((baseFloor + 1.05) - getY()) * 0.14, 0.0);
        }

        if (tick == 4) {
            clearTwinMoons(sl);
            Vec3 fwd = target != null
                    ? new Vec3(target.getX() - getX(), 0.0, target.getZ() - getZ())
                    : Vec3.directionFromRotation(0.0F, getYRot());
            if (fwd.lengthSqr() < 0.01) fwd = new Vec3(0, 0, 1);
            fwd = fwd.normalize();
            Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

            Vec3 leftAnchor = clampToArena(position().add(right.scale(-6.6)).add(fwd.scale(3.6)));
            Vec3 rightAnchor = clampToArena(position().add(right.scale(6.6)).add(fwd.scale(3.6)));
            twinFullImpactPos = new Vec3(leftAnchor.x, baseFloor + 0.08, leftAnchor.z);
            twinDarkImpactPos = new Vec3(rightAnchor.x, baseFloor + 0.08, rightAnchor.z);

            LunarCrescentWaveEntity fullMoon = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
            if (fullMoon != null) {
                fullMoon.initTwinMoon(this, leftAnchor.x, baseFloor + 16.5, baseFloor + 2.6, leftAnchor.z, 14, 12, false);
                sl.addFreshEntity(fullMoon);
                twinFullMoonId = fullMoon.getUUID();
            }
            LunarCrescentWaveEntity darkMoon = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
            if (darkMoon != null) {
                darkMoon.initTwinMoon(this, rightAnchor.x, baseFloor + 16.5, baseFloor + 2.6, rightAnchor.z, 32, 12, true);
                sl.addFreshEntity(darkMoon);
                twinDarkMoonId = darkMoon.getUUID();
            }
        } else if (tick == 30) {
            if (twinFullMoonId != null && sl.getEntity(twinFullMoonId) instanceof LunarCrescentWaveEntity fm && fm.isAlive()) {
                fm.detonateImpact();
            }
            twinFullMoonId = null;
            sl.playSound(null, BlockPos.containing(twinFullImpactPos), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.6F, 1.15F);
            sl.playSound(null, BlockPos.containing(twinFullImpactPos), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.6F, 0.58F);
            ModNetworking.broadcastCameraShake(sl, twinFullImpactPos, 0.95F, 14);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_TWIN_IMPACT,
                    twinFullImpactPos, new Vec3(2.0, 0.0, 0.0), 44.0F, 22, 0xEE7CEEFF);
            activeTwinWaves.add(new ActiveTwinWave(twinFullImpactPos, baseFloor, 44.0F, 22, scaledDamage(14.5F)));
        } else if (tick == 48) {
            if (twinDarkMoonId != null && sl.getEntity(twinDarkMoonId) instanceof LunarCrescentWaveEntity dm && dm.isAlive()) {
                dm.detonateImpact();
            }
            twinDarkMoonId = null;
            sl.playSound(null, BlockPos.containing(twinDarkImpactPos), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.35F, 1.05F);
            sl.playSound(null, BlockPos.containing(twinDarkImpactPos), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.6F, 0.85F);
            ModNetworking.broadcastCameraShake(sl, twinDarkImpactPos, 1.08F, 16);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_TWIN_IMPACT,
                    twinDarkImpactPos, new Vec3(2.0, 1.0, 0.0), 44.0F, 22, 0xEEDC84FF);
            activeTwinWaves.add(new ActiveTwinWave(twinDarkImpactPos, baseFloor, 44.0F, 22, scaledDamage(15.5F)));
        } else if (tick == 68) {
            Vec3 slam = new Vec3(getX(), baseFloor + 0.08, getZ());
            sl.playSound(null, BlockPos.containing(slam), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.55F, 0.82F);
            sl.playSound(null, BlockPos.containing(slam), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.7F, 0.72F);
            ModNetworking.broadcastCameraShake(sl, slam, 1.25F, 20);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR,
                    slam, slam, 8.5F, 20, 0xFFF5D890);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_TWIN_IMPACT,
                    slam, new Vec3(2.15, 2.0, 0.0), 46.0F, 22, 0xFFF5D890);
            activeTwinWaves.add(new ActiveTwinWave(slam, baseFloor, 46.0F, 22, scaledDamage(17.0F)));
        }
    }

    private void clearTwinMoons(ServerLevel sl) {
        if (twinFullMoonId != null && sl.getEntity(twinFullMoonId) instanceof LunarCrescentWaveEntity fm && fm.isAlive()) {
            fm.discard();
        }
        if (twinDarkMoonId != null && sl.getEntity(twinDarkMoonId) instanceof LunarCrescentWaveEntity dm && dm.isAlive()) {
            dm.discard();
        }
        twinFullMoonId = null;
        twinDarkMoonId = null;
    }

    private void tickDelayedHazards(ServerLevel sl) {
        // 1. Astral Tempest Star-Lightning & Electric Arc Chains
        if (!pendingStarLightnings.isEmpty()) {
            Iterator<PendingStarLightning> it = pendingStarLightnings.iterator();
            while (it.hasNext()) {
                PendingStarLightning b = it.next();
                if (--b.ticksLeft <= 0) {
                    it.remove();
                    sl.playSound(null, BlockPos.containing(b.pos), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.25F, 1.22F);
                    sl.playSound(null, BlockPos.containing(b.pos), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.15F, 1.18F);
                    ModNetworking.broadcastCameraShake(sl, b.pos, 0.45F, 8);
                    AABB box = new AABB(b.pos, b.pos).inflate(b.radius + 0.5, 8.0, b.radius + 0.5);
                    for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
                        if (Math.hypot(e.getX() - b.pos.x, e.getZ() - b.pos.z) <= b.radius + 0.35) {
                            e.hurt(sl.damageSources().indirectMagic(this, this), b.dmg);
                            Vec3 out = new Vec3(e.getX() - b.pos.x, 0.0, e.getZ() - b.pos.z);
                            if (out.lengthSqr() > 0.01) {
                                out = out.normalize().scale(0.55);
                                e.push(out.x, 0.28, out.z);
                                e.hurtMarked = true;
                            }
                        }
                    }
                    if (b.prevPos != null && b.prevPos.distanceToSqr(b.pos) > 1.0) {
                        damageAlongSegment(sl, b.prevPos.add(0.0, 1.25, 0.0), b.pos.add(0.0, 1.25, 0.0), 0.55, b.dmg * 0.68F);
                    }
                }
            }
        }

        // 1B. Mirror Labyrinth Checkerboard Grid Flips
        if (!pendingGridWaves.isEmpty()) {
            Iterator<PendingGridWave> it = pendingGridWaves.iterator();
            while (it.hasNext()) {
                PendingGridWave g = it.next();
                if (--g.ticksLeft <= 0) {
                    it.remove();
                    sl.playSound(null, BlockPos.containing(g.center), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.45F, 0.95F);
                    sl.playSound(null, BlockPos.containing(g.center), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.05F, 1.45F);
                    ModNetworking.broadcastCameraShake(sl, g.center, 0.55F, 10);

                    double halfExtent = g.dim * 0.5 * g.cellSize;
                    int half = g.dim / 2;
                    double cos = Math.cos(g.yaw);
                    double sin = Math.sin(g.yaw);
                    AABB box = new AABB(g.center, g.center).inflate(halfExtent * 1.45, 7.5, halfExtent * 1.45);
                    for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
                        if ((e.getY() - g.floorY) >= 7.0) continue;
                        double dx = e.getX() - g.center.x;
                        double dz = e.getZ() - g.center.z;
                        double lx = dx * cos + dz * sin;
                        double lz = -dx * sin + dz * cos;
                        if (Math.abs(lx) > halfExtent || Math.abs(lz) > halfExtent) continue;
                        int ix = Mth.floor((lx + halfExtent) / g.cellSize) - half;
                        int iz = Mth.floor((lz + halfExtent) / g.cellSize) - half;
                        if (ix >= -half && ix <= half && iz >= -half && iz <= half
                                && Math.floorMod(ix + iz, 2) == g.parity) {
                            e.hurt(sl.damageSources().indirectMagic(this, this), g.dmg);
                            e.push(0.0, 0.42, 0.0);
                            e.hurtMarked = true;
                        }
                    }
                }
            }
        }

        // 2. Twin Moons (linear) & Tidal Pulse / Satellite Convergence (ease-out quad) Expanding Jumpable Waves
        if (!activeTwinWaves.isEmpty()) {
            Iterator<ActiveTwinWave> it = activeTwinWaves.iterator();
            while (it.hasNext()) {
                ActiveTwinWave w = it.next();
                double prevProg = (double) w.age / (double) w.duration;
                w.age++;
                if (w.age > w.duration) {
                    it.remove();
                    continue;
                }
                double curProg = (double) w.age / (double) w.duration;
                double prevEased = w.easeOutQuad ? (1.0 - (1.0 - prevProg) * (1.0 - prevProg)) : prevProg;
                double curEased = w.easeOutQuad ? (1.0 - (1.0 - curProg) * (1.0 - curProg)) : curProg;
                double prevR = Mth.lerp(prevEased, w.minRadius, w.maxRadius);
                double curR = Mth.lerp(curEased, w.minRadius, w.maxRadius);
                double bandLow = Math.max(w.minRadius, prevR - 1.35);
                double bandHigh = curR + 1.35;
                AABB box = new AABB(w.center, w.center).inflate(bandHigh + 1.2, 5.0, bandHigh + 1.2);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidVictim)) {
                    if (w.hit.contains(e.getUUID())) continue;
                    double d = Math.hypot(e.getX() - w.center.x, e.getZ() - w.center.z);
                    boolean jumpedOver = (e.getY() - w.floorY) >= 0.82;
                    boolean hitRing = (d >= bandLow && d <= bandHigh)
                            || (w.age <= 2 && w.minRadius <= 0.1F && d <= bandHigh);
                    if (hitRing && !jumpedOver) {
                        w.hit.add(e.getUUID());
                        e.hurt(sl.damageSources().indirectMagic(this, this), w.dmg);
                        Vec3 out = new Vec3(e.getX() - w.center.x, 0.0, e.getZ() - w.center.z);
                        if (out.lengthSqr() > 0.01) {
                            out = out.normalize().scale(0.85);
                            e.push(out.x, 0.38, out.z);
                            e.hurtMarked = true;
                        }
                    }
                }
            }
        }
    }

    // 12. 二阶段 · 弯月御刃（月轮斩击）
    private void tickCrescentChakram(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        setDeltaMovement(0.0, ((baseFloor + 1.5) - getY()) * 0.14, 0.0);
        if (tick == 14) {
            Vec3 dir = target != null ? target.position().subtract(position()) : Vec3.directionFromRotation(0.0F, getYRot());
            double dist = target != null ? Mth.clamp(Math.hypot(dir.x, dir.z) + 5.0, 16.0, 28.0) : 22.0;
            LunarCrescentWaveEntity chakram = ModRegistries.LUNAR_CRESCENT_WAVE.get().create(sl);
            if (chakram != null) {
                chakram.initMoonChakram(this, position(), dir, dist, 11.5, scaledDamage(15.5F), 36, baseFloor);
                sl.addFreshEntity(chakram);
            }
            sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.5F, 0.72F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.4F, 1.25F);
        } else if (tick == 50) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2F, 1.5F);
        }
    }

    // 13. 二阶段 · 星轨囚笼（6 束 46 格全场星仪射线阵）
    private void tickAstralCage(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        Vec3 hoverPt = getArenaCenter().add(0, 2.8, 0);
        setDeltaMovement(hoverPt.subtract(position()).scale(0.14));

        Vec3 hub = new Vec3(getArenaCenter().x, baseFloor + 1.15, getArenaCenter().z);
        double curAngle = cageBaseAngle + Math.max(0, tick - 14) * 0.036;
        int spokes = 6;
        double spokeLen = 46.0;
        if (tick == 4 || tick == 10) {
            if (tick == 4) {
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                        new Vec3(hub.x, baseFloor + 0.08, hub.z), new Vec3(hub.x, baseFloor + 0.08, hub.z),
                        44.0F, 12, 0xB8D47CFF);
            }
            int warnDur = (tick == 4) ? 8 : 4;
            for (int k = 0; k < spokes; k++) {
                double a = cageBaseAngle + k * (Math.PI * 2.0 / spokes);
                Vec3 end = hub.add(Math.cos(a) * spokeLen, 0.0, Math.sin(a) * spokeLen);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_RAY,
                        hub, end, 0.20F, warnDur, 0x99E096FF);
            }
        } else if (tick >= 14 && tick <= 88) {
            if (tick == 14) {
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.45F, 1.4F);
                // Broadcast ONE continuous rotating cage packet so the client smoothly rotates all 6 spokes for 76 ticks!
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ROTATING_CAGE,
                        hub, new Vec3(cageBaseAngle, 0.036, spokes), (float) spokeLen, 76, 0xFFDC8CFF);
            }
            if (tick % 4 == 0) {
                float dmg = scaledDamage(7.5F);
                for (int k = 0; k < spokes; k++) {
                    double a = curAngle + k * (Math.PI * 2.0 / spokes);
                    Vec3 end = hub.add(Math.cos(a) * spokeLen, 0.0, Math.sin(a) * spokeLen);
                    damageAlongSegment(sl, hub, end, 0.72, dmg);
                }
            }
        }
    }

    // 14. 二阶段大招 · 永夜月蚀（苍月坠世 — 坠落蓄力期持续引力牵引向场地中心！）
    private void tickTotalEclipse(ServerLevel sl, int tick, @Nullable LivingEntity target, double baseFloor) {
        Vec3 hoverPt = getArenaCenter().add(0, 4.4, -2.5);
        setDeltaMovement(hoverPt.subtract(position()).scale(0.12));

        if (tick < 72) {
            if (tick >= 2) {
                double progress = Mth.clamp(tick / 72.0, 0.0, 1.0);
                double pullStrength = 0.055 + 0.032 * progress;
                applyGravitationalPull(sl, getArenaCenter(), 2.8, 44.0, pullStrength);
            }
            if (tick == 4 || tick == 38) {
                Vec3 centerFloor = new Vec3(getArenaCenter().x, baseFloor + 0.08, getArenaCenter().z);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_MARK,
                        centerFloor, centerFloor.add(0.0, 1.0, 0.0),
                        24.0F, 34, 0xB8C876FF);
            }
            if (tick == 26 || tick == 50) {
                sl.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.5F, 0.65F);
            }
        } else if (tick == 72) {
            if (activeFallingMoonId != null && sl.getEntity(activeFallingMoonId) instanceof LunarCrescentWaveEntity fm && fm.isAlive()) {
                fm.detonateImpact();
            }
            activeFallingMoonId = null;

            sl.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.5F, 0.82F);
            sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.5F, 0.72F);
            ModNetworking.broadcastCameraShake(sl, position(), 1.45F, 30);
            Vec3 center = new Vec3(getArenaCenter().x, baseFloor + 0.08, getArenaCenter().z);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR,
                    center, center, 11.0F, 26, 0xFFDC88FF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    center, center, 38.0F, 24, 0xFFDC88FF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    center.add(0, 2.2, 0), center.add(0, 2.2, 0), 7.8F, 24, 0xFFE49CFF);

            clearEclipsePrisms(sl);
            float novaDmg = scaledDamage(prismsBrokenThisEclipse >= 1 ? 15.0F : 26.0F);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(38.0, 9.0, 38.0), this::isValidVictim)) {
                e.hurt(sl.damageSources().indirectMagic(this, this), novaDmg);
            }
        } else if (tick == 104) {
            clearEclipsePrisms(sl);
        }
    }

    private void damageAlongSegment(ServerLevel sl, Vec3 a, Vec3 b, double thickness, float dmg) {
        AABB segBox = new AABB(a, b).inflate(thickness + 1.0);
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1e-4) return;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, segBox, this::isValidVictim)) {
            Vec3 p = e.getBoundingBox().getCenter();
            double t = Mth.clamp(p.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
            Vec3 closest = a.add(ab.scale(t));
            if (closest.distanceToSqr(p) <= (thickness + 0.55) * (thickness + 0.55)) {
                e.hurt(sl.damageSources().indirectMagic(this, this), dmg);
            }
        }
    }

    /**
     * Exact zero-bloat line intersection damage: hits strictly when an entity's actual AABB touches the line segment a -> b.
     */
    private void damageIntersectingSegment(ServerLevel sl, Vec3 a, Vec3 b, float dmg) {
        AABB segBox = new AABB(a, b).inflate(1.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, segBox, this::isValidVictim)) {
            AABB bb = e.getBoundingBox();
            if (bb.contains(a) || bb.clip(a, b).isPresent()) {
                e.hurt(sl.damageSources().indirectMagic(this, this), dmg);
            }
        }
    }

    private boolean isValidVictim(LivingEntity e) {
        return e.isAlive() && !e.isSpectator()
                && !(e instanceof AstralLunarisEntity)
                && !(e instanceof Player p && p.isCreative());
    }

    private List<AstralPrismEntity> getAllPrisms(ServerLevel sl) {
        Vec3 c = getArenaCenter();
        return sl.getEntitiesOfClass(AstralPrismEntity.class, new AABB(c, c).inflate(42.0, 16.0, 42.0));
    }

    private void clearEclipsePrisms(ServerLevel sl) {
        for (AstralPrismEntity p : getAllPrisms(sl)) {
            if (!p.isCatalyst()) {
                if (p.isTemporary()) {
                    sl.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.4, p.getZ(), 12, 0.4, 0.8, 0.4, 0.05);
                    p.discard();
                } else {
                    p.setCharging(false);
                }
            }
        }
    }

    public void onPrismShattered(AstralPrismEntity prism) {
        if (!(level() instanceof ServerLevel sl) || !isAlive()) return;
        prismsBrokenThisEclipse++;
        BossAction active = actionController.getCurrentAction();
        if (active != null && "total_eclipse".equals(active.id()) && prismsBrokenThisEclipse >= 2) {
            if (activeFallingMoonId != null && sl.getEntity(activeFallingMoonId) instanceof LunarCrescentWaveEntity fm && fm.isAlive()) {
                fm.shatterMidAir();
            }
            activeFallingMoonId = null;
            clearEclipsePrisms(sl);
            actionController.triggerStagger(100, true);
            sl.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.5F, 0.85F);
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.0, getZ(), 60, 1.6, 2.0, 1.6, 0.16);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 2.0, 0), position().add(0, 2.0, 0), 4.5F, 22, 0xFFE296FF);
            ModNetworking.broadcastCameraShake(sl, position(), 1.15F, 24);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            return super.hurt(source, amount);
        }
        if (!isBossFight() && source.getEntity() instanceof Player p && BossTargets.canHit(this, p)) {
            startBossEncounter(hasMobChallenger() ? null : p);
        }
        BossAction active = actionController.getCurrentAction();

        // Passive: Onyx Projectile Dodge! Blinks smoothly through a spatial rift between skills to evade ranged spam
        // (only when active == null so active telegraphs, mirrors, fractures & animations are never desynced!).
        boolean isRanged = source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)
                || source.getDirectEntity() instanceof Projectile
                || (source.getEntity() != null && source.getDirectEntity() != source.getEntity());
        if (isRanged && riftDodgeCooldown <= 0 && !isStaggered() && !actionController.isInTransition()
                && active == null
                && level() instanceof ServerLevel sl) {
            LivingEntity shooter = source.getEntity() instanceof LivingEntity le ? le : getTarget();
            performRiftDodge(sl, shooter);
            return false;
        }

        float effective = protectedDamage(source, amount, AetherReforgedConfig.DIAMOND);
        if (isStaggered()) {
            effective *= 1.50F;
        } else if (active != null && ("total_eclipse".equals(active.id()) || "comet_azur".equals(active.id()))) {
            effective *= 0.45F;
        } else if (active != null && "twin_moons".equals(active.id()) && actionController.getActionTick() < 78) {
            effective *= 0.55F;
        }
        return super.hurt(source, effective);
    }

    @Override
    protected void beginPhaseTwo() {
        this.setPhase(2);
        this.actionController.startTransition(50);
        this.onEnterPhaseTwo();
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastCameraShake(sl, this.position(), 1.15F, 30);
        }
    }

    @Override
    protected void onEnterPhaseTwo() {
        targetEclipse = 0.45F;
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.5F, 0.85F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.6F, 0.9F);
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.2, getZ(), 68, 2.0, 2.2, 2.0, 0.16);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR,
                    new Vec3(getX(), getY(), getZ()), new Vec3(getX(), getY(), getZ()), 6.5F, 26, 0xFFDC84FF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    position().add(0, 0.1, 0), position().add(0, 0.1, 0), 26.0F, 22, 0xFFD47EFF);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.LUNAR_BITS,
                    position().add(0, 2.2, 0), position().add(0, 2.2, 0), 5.6F, 22, 0xFFE49EFF);
        }
    }

    private void abortActiveSkillOnTargetLost(ServerLevel sl) {
        boolean hasCatalyst = false;
        for (UUID id : catalystIds) {
            if (id != null) {
                hasCatalyst = true;
                break;
            }
        }
        if (actionController.getCurrentAction() == null && activeFallingMoonId == null
                && twinFullMoonId == null && twinDarkMoonId == null
                && pendingFractureLines.isEmpty() && pendingGridWaves.isEmpty()
                && activeSatelliteIds.isEmpty() && !hasCatalyst && prismsBrokenThisEclipse == 0) {
            return;
        }
        if (actionController.getCurrentAction() != null) {
            actionController.cancelCurrentAction(16);
        }
        if (activeFallingMoonId != null && sl.getEntity(activeFallingMoonId) instanceof LunarCrescentWaveEntity fm && fm.isAlive()) {
            fm.discard();
        }
        activeFallingMoonId = null;
        clearEclipsePrisms(sl);
        clearCatalystNodes(sl);
        clearTwinMoons(sl);
        clearOrbitalSatellites(sl);
        pendingFractureLines.clear();
        pendingGridWaves.clear();
        prismsBrokenThisEclipse = 0;
    }

    @Override
    public void reset() {
        super.reset();
        this.eclipseUsedOnce = false;
        this.targetEclipse = 0.0F;
        this.prismsBrokenThisEclipse = 0;
        this.pendingDodgeBlastTicks = 0;
        this.pendingFractureLines.clear();
        this.pendingStarLightnings.clear();
        this.pendingGridWaves.clear();
        this.activeTwinWaves.clear();
        if (this.level() instanceof ServerLevel sl) {
            abortActiveSkillOnTargetLost(sl);
        }
    }

    @Override
    protected void onDropBossRewards(DamageSource source) {
        if (!(level() instanceof ServerLevel sl)) return;
        if (!LunarExpanseManager.isInLunarExpanse(sl)) {
            spawnAtLocation(new ItemStack(ModRegistries.DIAMOND_DUNGEON_KEY.get()));
            spawnAtLocation(new ItemStack(ModRegistries.ASTRAL_DIAMOND_SHARD.get(), 1 + random.nextInt(2)));
        }

        for (LunarMirageEntity m : sl.getEntitiesOfClass(LunarMirageEntity.class, getBoundingBox().inflate(48.0))) m.discard();
        for (LunarCrescentWaveEntity w : sl.getEntitiesOfClass(LunarCrescentWaveEntity.class, getBoundingBox().inflate(54.0))) w.discard();
        for (LunarOrbEntity o : sl.getEntitiesOfClass(LunarOrbEntity.class, getBoundingBox().inflate(54.0))) o.discard();
        for (AstralMeteorEntity a : sl.getEntitiesOfClass(AstralMeteorEntity.class, getBoundingBox().inflate(54.0))) a.discard();
        clearEclipsePrisms(sl);
        clearCatalystNodes(sl);
        clearTwinMoons(sl);
        clearOrbitalSatellites(sl);
        pendingFractureLines.clear();
        pendingDodgeBlastTicks = 0;
        pendingStarLightnings.clear();
        pendingGridWaves.clear();
        activeTwinWaves.clear();
        if (LunarExpanseManager.isInLunarExpanse(sl)) {
            int slot = lunarSlotIndex >= 0 ? lunarSlotIndex : LunarExpanseManager.nearestSlotIndex(getX());
            LunarExpanseManager.onBossDefeated(sl, slot, getUUID(), getX(), getZ());
        }
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel sl)) return;
        boolean lunar = LunarExpanseManager.isInLunarExpanse(sl);
        if (lunar && deathTime <= 22) {
            // Ease the hovering root down to the collision plane as the hips give way.
            double t = deathTime / 22.0;
            double y = Mth.lerp(t * t, getY(), LunarExpanseManager.PLAYER_SPAWN_Y);
            setPos(getX(), y, getZ());
        }
        if (deathTime == 24 || deathTime == 42 || deathTime == 59) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE,
                    1.35F, 0.7F + deathTime * .012F);
        }
        if (deathTime == LunarExpanseManager.SHATTER_TICK) {
            sl.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 5.5F, .64F);
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 4F, 1.28F);
        }
        if (deathTime >= LunarExpanseManager.VOID_TICK && !isRemoved()) {
            if (lunar) LunarExpanseManager.finishCollapse(sl,
                    lunarSlotIndex >= 0 ? lunarSlotIndex : LunarExpanseManager.nearestSlotIndex(getX()));
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("ArenaOrigin", arenaOrigin.asLong());
        tag.putInt("LunarSlot", lunarSlotIndex);
        tag.putBoolean("EclipseUsed", eclipseUsedOnce);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ArenaOrigin")) arenaOrigin = BlockPos.of(tag.getLong("ArenaOrigin"));
        lunarSlotIndex = tag.contains("LunarSlot") ? tag.getInt("LunarSlot") : -1;
        eclipseUsedOnce = tag.getBoolean("EclipseUsed");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "ambient", 6, state -> {
            if (!isAlive() || isDeadOrDying()) return PlayState.STOP;
            return state.setAndContinue(getPhase() >= 2 ? ANIM_AMBIENT_P2 : ANIM_AMBIENT_P1);
        }));

        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (!isAlive() || isDeadOrDying()) return state.setAndContinue(ANIM_DEATH);
            BossAction.ActionStage stage = getActiveActionStage();
            if (stage == BossAction.ActionStage.TRANSITION) return state.setAndContinue(ANIM_PHASE);
            if (stage == BossAction.ActionStage.STAGGERED) return state.setAndContinue(ANIM_STAGGER);

            boolean p2 = getPhase() >= 2;
            String act = getActiveActionId();
            int actTick = getActiveActionTick();
            if (!act.isEmpty()) {
                String animKey = act + (p2 ? "_p2" : "");
                if (animKey.equals(lastClientAnimKey) && actTick < lastClientActionTick) {
                    state.getController().forceAnimationReset();
                }
                lastClientAnimKey = animKey;
                lastClientActionTick = actTick;
                RawAnimation anim = switch (act) {
                    case "pinion_volley" -> p2 ? ANIM_PINION_P2 : ANIM_PINION;
                    case "tidal_pulse" -> p2 ? ANIM_TIDAL_P2 : ANIM_TIDAL;
                    case "glintblade_array" -> p2 ? ANIM_GLINTBLADE_P2 : ANIM_GLINTBLADE;
                    case "starfall_comet_rain" -> p2 ? ANIM_COMET_RAIN_P2 : ANIM_COMET_RAIN;
                    case "mirror_labyrinth_grid" -> ANIM_CHECKER_GRID;
                    case "orbital_satellites" -> p2 ? ANIM_ORBITAL_P2 : ANIM_ORBITAL;
                    case "tri_crescent_combo" -> p2 ? ANIM_TRI_CRESCENT_P2 : ANIM_TRI_CRESCENT;
                    case "astral_danmaku_bloom" -> ANIM_DANMAKU;
                    case "comet_azur" -> ANIM_COMET_AZUR;
                    case "rift_gate_barrage" -> ANIM_RIFT_GATES;
                    case "catalyst_array" -> ANIM_CATALYST;
                    case "rift_triple_echo" -> ANIM_TRIPLE_ECHO;
                    case "astral_tempest" -> ANIM_TEMPEST;
                    case "twin_moons" -> ANIM_TWIN_MOONS;
                    case "crescent_chakram" -> ANIM_CHAKRAM;
                    case "astral_cage" -> ANIM_CAGE;
                    case "total_eclipse" -> ANIM_ECLIPSE;
                    default -> p2 ? ANIM_IDLE_P2 : ANIM_IDLE;
                };
                return state.setAndContinue(anim);
            }
            lastClientAnimKey = "";
            lastClientActionTick = -1;
            if (entityData.get(DATA_DODGE_TICKS) > 0) {
                return state.setAndContinue(ANIM_DODGE);
            }
            if (getDeltaMovement().horizontalDistanceSqr() > 0.008) {
                return state.setAndContinue(p2 ? ANIM_MOVE_P2 : ANIM_MOVE);
            }
            return state.setAndContinue(p2 ? ANIM_IDLE_P2 : ANIM_IDLE);
        }));
    }

    private static final class PendingStarLightning {
        final Vec3 pos;
        @Nullable
        final Vec3 prevPos;
        final double floorY;
        final float radius;
        final float dmg;
        int ticksLeft;

        PendingStarLightning(Vec3 pos, @Nullable Vec3 prevPos, double floorY, float radius, float dmg, int ticksLeft) {
            this.pos = pos;
            this.prevPos = prevPos;
            this.floorY = floorY;
            this.radius = radius;
            this.dmg = dmg;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final class PendingGridWave {
        final Vec3 center;
        final double yaw;
        final double cellSize;
        final int dim;
        final int parity;
        final double floorY;
        final float dmg;
        int ticksLeft;

        PendingGridWave(Vec3 center, double yaw, double cellSize, int dim, int parity,
                        double floorY, float dmg, int ticksLeft) {
            this.center = center;
            this.yaw = yaw;
            this.cellSize = cellSize;
            this.dim = dim;
            this.parity = parity;
            this.floorY = floorY;
            this.dmg = dmg;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final class ActiveTwinWave {
        final Vec3 center;
        final double floorY;
        final float minRadius;
        final float maxRadius;
        final int duration;
        final boolean easeOutQuad;
        final float dmg;
        int age = 0;
        final Set<UUID> hit = new HashSet<>();

        ActiveTwinWave(Vec3 center, double floorY, float maxRadius, int duration, float dmg) {
            this(center, floorY, 0.0F, maxRadius, duration, false, dmg);
        }

        ActiveTwinWave(Vec3 center, double floorY, float minRadius, float maxRadius,
                       int duration, boolean easeOutQuad, float dmg) {
            this.center = center;
            this.floorY = floorY;
            this.minRadius = minRadius;
            this.maxRadius = maxRadius;
            this.duration = duration;
            this.easeOutQuad = easeOutQuad;
            this.dmg = dmg;
        }
    }
}
