package net.xuwu.aetherreforged.entity.sunspirit;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.entity.AetherEntityTypes;
import com.aetherteam.aether.entity.monster.dungeon.FireMinion;
import com.aetherteam.aether.item.AetherItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.BossActionController;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.RawAnimation;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Remastered Sun Spirit — Sovereign of the Solar Citadel.
 * Upgrades the classic ice-vs-fire duel into a brisk, high-agency finale:
 * - Solar Aegis shield can be shattered by deflecting Frost Cores.
 * - Shattering Solar Aegis triggers a 9-second Frozen Solar Eclipse vulnerability window (authentic cyan-ice visual state!).
 * - Phase II Eternal Noon unleashes Supernova Meteors, 130-degree Helios Beam sweeps, and thrilling 3-shot Frost Volleys!
 */
public class RemasteredSunSpiritEntity extends RemasteredBossEntity<RemasteredSunSpiritEntity> {
    private static final BossAction ACTION_SOLAR_BARRAGE = new BossAction(
            "solar_barrage", "solar_barrage", 12, 24, 14, 48, 0.0, 32.0, 1, true, 32);
    private static final BossAction ACTION_FLARE_WHIP = new BossAction(
            "flare_whip", "flare_whip", 16, 14, 16, 85, 0.0, 12.0, 1, true, 24);
    private static final BossAction ACTION_SUN_PILLARS = new BossAction(
            "sun_pillars", "sun_pillars", 22, 12, 16, 110, 0.0, 30.0, 1, true, 22);
    private static final BossAction ACTION_FIRE_MINIONS = new BossAction(
            "fire_minions", "fire_minions", 14, 10, 12, 230, 0.0, 30.0, 1, true, 12);
    private static final BossAction ACTION_SUPERNOVA_METEOR = new BossAction(
            "supernova_meteor", "supernova_meteor", 22, 16, 20, 140, 0.0, 32.0, 2, false, 30);
    private static final BossAction ACTION_HELIOS_BEAM = new BossAction(
            "helios_beam", "helios_beam", 22, 48, 18, 155, 4.0, 30.0, 2, true, 26);
    private static final BossAction ACTION_FROST_VOLLEY = new BossAction(
            "frost_volley", "frost_volley", 14, 24, 16, 120, 4.0, 32.0, 2, true, 28);

    private static final Map<Block, Function<BlockState, BlockState>> DUNGEON_BLOCK_CONVERSIONS = Map.ofEntries(
            Map.entry(AetherBlocks.LOCKED_HELLFIRE_STONE.get(), s -> AetherBlocks.HELLFIRE_STONE.get().defaultBlockState()),
            Map.entry(AetherBlocks.LOCKED_LIGHT_HELLFIRE_STONE.get(), s -> AetherBlocks.LIGHT_HELLFIRE_STONE.get().defaultBlockState()),
            Map.entry(AetherBlocks.BOSS_DOORWAY_HELLFIRE_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.BOSS_DOORWAY_LIGHT_HELLFIRE_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.TREASURE_DOORWAY_HELLFIRE_STONE.get(), s -> Blocks.AIR.defaultBlockState()),
            Map.entry(AetherBlocks.TREASURE_DOORWAY_LIGHT_HELLFIRE_STONE.get(), s -> Blocks.AIR.defaultBlockState())
    );

    private final List<Vec3> sunPillarTargets = new ArrayList<>();
    public static final double BEAM_HEIGHT = 2.2;
    private static final EntityDataAccessor<Vector3f> BEAM_OFFSET =
            SynchedEntityData.defineId(RemasteredSunSpiritEntity.class, EntityDataSerializers.VECTOR3);
    private final Map<Integer, Integer> nextBeamHit = new HashMap<>();
    private Vec3 previousBeam = Vec3.ZERO;
    private Vec3 currentBeam = Vec3.ZERO;
    private double beamStartYawRad;
    private int volleyParryChain = 0;

    public RemasteredSunSpiritEntity(EntityType<? extends RemasteredSunSpiritEntity> type, Level level) {
        super(type, level, BossEvent.BossBarColor.YELLOW);
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(BEAM_OFFSET, new Vector3f());
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            Vector3f offset = entityData.get(BEAM_OFFSET);
            previousBeam = currentBeam;
            currentBeam = offset.lengthSquared() == 0 ? Vec3.ZERO : new Vec3(offset.x, offset.y, offset.z);
        }
    }

    public Vec3 beamOffset(float partialTick) {
        if (currentBeam == Vec3.ZERO || previousBeam == Vec3.ZERO) return currentBeam;
        return previousBeam.lerp(currentBeam, partialTick);
    }

    private void clearBeam() {
        if (entityData.get(BEAM_OFFSET).lengthSquared() == 0) return;
        entityData.set(BEAM_OFFSET, new Vector3f());
        nextBeamHit.clear();
        setXRot(0.0F);
    }

    private Vec3 aimBeam(LivingEntity target, double yaw) {
        Vec3 start = position().add(0, BEAM_HEIGHT, 0);
        Vec3 offset = CombatGeometry.heliosBeamOffset(start, target.getBoundingBox().getCenter(), yaw);
        var aim = CombatGeometry.aimRay(Vec3.ZERO, offset);
        setYRot(aim.yaw());
        yBodyRot = yHeadRot = getYRot();
        setXRot(aim.pitch());
        entityData.set(BEAM_OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
        return start.add(offset);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 660.0)
                .add(Attributes.ATTACK_DAMAGE, 11.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 44.0);
    }

    @Override
    protected void registerCombatActions() {
        actionController.register(ACTION_SOLAR_BARRAGE);
        actionController.register(ACTION_FLARE_WHIP);
        actionController.register(ACTION_SUN_PILLARS);
        actionController.register(ACTION_FIRE_MINIONS);
        actionController.register(ACTION_SUPERNOVA_METEOR);
        actionController.register(ACTION_HELIOS_BEAM);
        actionController.register(ACTION_FROST_VOLLEY);
    }

    @Override
    public ModNetworking.BossTheme getBossTheme() {
        return ModNetworking.BossTheme.SOLAR_SERVANT;
    }

    @Override
    public String getSecondaryBarLabelKey() {
        return "hud.aether_reforged.solar_aegis";
    }

    @Override
    public float getBaseSecondaryBarMax() {
        return 100.0F;
    }

    @Override
    public float getPhaseTwoThreshold() {
        return 0.45F;
    }

    @Override
    protected Component generateDefaultBossName() {
        return Component.translatable("entity.aether_reforged.remastered_sun_spirit");
    }

    @Override
    protected void onEnterPhaseTwo() {
        this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_ACTIVATE.get(), 2.2F, 0.82F);
        this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        this.refillSecondaryBar();
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_WAVE,
                    this.position(), Vec3.ZERO, 14.0F, 18, 0xEEFF8822);
            ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position().add(0, 1.5, 0), position().add(0, 1.5, 0), 2.6F, 10, 0xEEFF8A1C);
        }
    }

    @Override
    protected void onSecondaryBarDepleted() {
        if (this.actionController.triggerStagger(180, true)) {
            this.playSound(SoundEvents.GLASS_BREAK, 2.0F, 0.72F);
            this.playSound(SoundEvents.FIRE_EXTINGUISH, 1.8F, 0.85F);
            this.setDeltaMovement(Vec3.ZERO);
            if (this.level() instanceof ServerLevel sl) {
                ModNetworking.broadcastCameraShake(sl, this.position(), 1.1F, 16);
                ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position().add(0, 1.5, 0), position().add(0, 1.5, 0), 2.6F, 10, 0xEE68DEFF);
            }
        }
    }

    public void onFrostCoreHit(boolean fromVolley) {
        if (fromVolley) {
            this.volleyParryChain++;
        }
        float shieldChunk = fromVolley && this.volleyParryChain >= 2
                ? this.getSecondaryMax()
                : this.getSecondaryMax() * 0.42F;
        boolean broke = this.reduceSecondaryBar(shieldChunk);
        float bonusDmg = (fromVolley && this.volleyParryChain >= 2) ? 42.0F : 16.0F;
        super.hurt(this.damageSources().freeze(), bonusDmg);
        this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_HURT.get(), 1.5F, 1.1F);
        if (broke) {
            this.volleyParryChain = 0;
        }
    }

    @Override
    protected void onDropBossRewards(DamageSource source) {
        this.spawnAtLocation(new ItemStack(ModRegistries.SOLAR_EMBER.get(), 1 + this.random.nextInt(2)));
        if (this.level() instanceof ServerLevel sl) {
            for (Player player : getArenaPlayers()) {
                player.sendSystemMessage(Component.translatable("message.aether_reforged.sun_servant_defeated"));
            }
            // Pre-warm the Solar Sanctum dimension arena for this Gold Dungeon's North descent pit!
            Vec3 center = getArenaCenter();
            int ox = Mth.floor(center.x);
            int oy = Mth.floor(center.y) - 2;
            int oz = Mth.floor(center.z);
            BlockPos expectedPit = new BlockPos(ox, oy - 1, oz + 22);
            BlockPos foundPortal = null;
            for (int dy = -4; dy <= 4 && foundPortal == null; dy++) {
                for (int dx = -3; dx <= 3 && foundPortal == null; dx++) {
                    for (int dz = -3; dz <= 3 && foundPortal == null; dz++) {
                        BlockPos p = expectedPit.offset(dx, dy, dz);
                        if (sl.hasChunkAt(p) && sl.getBlockState(p).is(ModRegistries.SOLAR_SANCTUM_PORTAL.get())) {
                            foundPortal = p;
                        }
                    }
                }
            }
            if (foundPortal != null) {
                SolarSanctumManager.prewarmSlotForDungeon(sl, foundPortal);
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.isBossFight()) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_ACTIVATE.get(), 1.8F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.aether_reforged.sun_spirit_awaken"));
        this.startBossEncounter(player);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (!this.isBossFight()) {
            if (source.getEntity() instanceof Player player && !this.level().isClientSide()) {
                this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_ACTIVATE.get(), 1.8F, 1.0F);
                this.startBossEncounter(player);
            }
            return false;
        }
        if (this.actionController.isInTransition()) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return false;
        }
        if (this.isStaggered()) {
            return super.hurt(source, amount * 1.35F);
        }
        // Solar Aegis active: heavy fire resistance & melee singe; nudges player to use Frost Cores.
        if (source.getDirectEntity() instanceof LivingEntity attacker && !source.is(DamageTypeTags.IS_PROJECTILE)) {
            attacker.setSecondsOnFire(3);
        }
        return super.hurt(source, Math.max(1.0F, amount * 0.12F));
    }

    @Override
    protected boolean usesCustomBossHud() { return true; }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide() && !this.isBossFight() && this.isAlive()) {
            return;
        }
        super.aiStep();
    }

    @Override
    protected void serverBossTick() {
        if (!isBossFight() && hasAssignedOpponent()) startBossEncounter(null);
        super.serverBossTick();
        if (!isBossFight() || actionController.getCurrentAction() != ACTION_HELIOS_BEAM
                || actionController.getCurrentStage() == BossAction.ActionStage.RECOVERY) clearBeam();
        if (!this.isBossFight()) {
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        LivingEntity target = acquireTarget();
        if (target == null) {
            clearBeam();
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (!this.actionController.isBusy()) {
            double dist = this.distanceTo(target);
            facePosition(target.position());
            // Regal solar orbit floating ~3 blocks above arena floor
            Vec3 center = getDungeon() == null ? target.position() : getArenaCenter();
            double desiredY = center.y + 2.8;
            double orbitAngle = this.tickCount * 0.035;
            Vec3 desiredPos = new Vec3(center.x + Math.cos(orbitAngle) * 7.5, desiredY, center.z + Math.sin(orbitAngle) * 7.5);
            Vec3 step = desiredPos.subtract(this.position());
            this.setDeltaMovement(step.scale(0.08));

            BossAction next = this.actionController.selectNextAction(this.getPhase(), dist, this.combatRandom);
            if (next != null) {
                this.volleyParryChain = 0;
                this.actionController.startAction(next);
                // Broadcast frame zero before this tick's windup. The base tick ran before selection.
                syncActionStateToClients();
            }
        }

        this.actionController.tick(new BossActionController.ActionCallbacks() {
            @Override
            public void onTransitionTick(int remainingTicks) {
                setDeltaMovement(0.0, remainingTicks > 20 ? 0.16 : -0.06, 0.0);
                if (remainingTicks == 10 && level() instanceof ServerLevel sl) {
                    ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, position().add(0, 1.5, 0), position().add(0, 1.5, 0), 2.6F, 10, 0xEEFF8A1C);
                }
            }

            @Override
            public void onStaggerTick(int remainingTicks) {
                double floorY = (getDungeon() == null ? target.getY() : getArenaCenter().y) + 0.1;
                double vy = getY() > floorY ? -0.15 : 0.0;
                setDeltaMovement(0.0, vy, 0.0);
                if (remainingTicks % 12 == 0 && level() instanceof ServerLevel sl) {
                }
            }

            @Override
            public void onStaggerComplete() {
                refillSecondaryBar();
                playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_ACTIVATE.get(), 1.5F, 1.15F);
            }

            @Override
            public void onActionWindup(BossAction action, int stageTick) {
                handleWindup(action, stageTick, target);
            }

            @Override
            public void onActionActive(BossAction action, int stageTick) {
                handleActive(action, stageTick, target);
            }

            @Override
            public void onActionRecovery(BossAction action, int stageTick) {
                setDeltaMovement(getDeltaMovement().scale(0.75));
            }
        });
    }

    private void handleWindup(BossAction action, int stageTick, LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        if (!action.id().equals("helios_beam") || stageTick == 0) facePosition(target.position());
        this.setDeltaMovement(this.getDeltaMovement().scale(0.75));
        switch (action.id()) {
            case "flare_whip" -> {
                if (stageTick == 0) {
                    Vec3 ground = new Vec3(this.getX(), getArenaFloorY(), this.getZ());
                    ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_MARK,
                            ground, ground, 10.5F, action.windupTicks(), 0xCCFF6C1A);
                    this.playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 0.7F);
                }
            }
            case "sun_pillars" -> {
                if (stageTick == 0) {
                    this.sunPillarTargets.clear();
                    double floorY = getArenaFloorY();
                    this.sunPillarTargets.add(clampInsideArena(new Vec3(target.getX(), floorY, target.getZ())));
                    for (int i = 0; i < 3; i++) {
                        double a = this.random.nextDouble() * Math.PI * 2.0;
                        double r = 3.5 + this.random.nextDouble() * 6.5;
                        this.sunPillarTargets.add(clampInsideArena(new Vec3(
                                target.getX() + Math.cos(a) * r, floorY, target.getZ() + Math.sin(a) * r)));
                    }
                    for (Vec3 p : this.sunPillarTargets) {
                        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_MARK,
                                p, p, 2.8F, action.windupTicks(), 0xDDFFA824);
                    }
                    this.playSound(SoundEvents.FIRECHARGE_USE, 1.5F, 0.75F);
                }
            }
            case "helios_beam" -> {
                if (stageTick == 0) {
                    Vec3 delta = target.position().subtract(position());
                    beamStartYawRad = Math.atan2(-delta.x, delta.z) - Math.toRadians(65.0);
                    this.playSound(SoundEvents.BEACON_ACTIVATE, 1.8F, 0.85F);
                }
                float yaw = Mth.approachDegrees(getYRot(), (float) Math.toDegrees(beamStartYawRad), 10);
                aimBeam(target, Math.toRadians(yaw));
            }
            case "frost_volley" -> {
                if (stageTick == 0) {
                    this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_SHOOT_ICE.get(), 1.6F, 1.25F);
                }
            }
            default -> {}
        }
    }

    private void handleActive(BossAction action, int stageTick, LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        switch (action.id()) {
            case "solar_barrage" -> {
                facePosition(target.position());
                if (stageTick == 2 || stageTick == 10 || stageTick == 18) {
                    Vec3 spawn = this.position().add(0, 1.8, 0);
                    Vec3 dir = target.getEyePosition().subtract(spawn).normalize();
                    if (stageTick == 18) {
                        // Guaranteed Frost Core on beat 3!
                        SunFrostOrbEntity frost = new SunFrostOrbEntity(sl, this, scaledDamage(7.0F), false);
                        frost.setPos(spawn.x, spawn.y, spawn.z);
                        frost.setDeltaMovement(dir.scale(0.62));
                        sl.addFreshEntity(frost);
                        this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_SHOOT_ICE.get(), 1.5F, 1.0F);
                    } else {
                        SunSolarFireballEntity fire = new SunSolarFireballEntity(sl, this, scaledDamage(8.0F));
                        fire.setPos(spawn.x, spawn.y, spawn.z);
                        fire.setDeltaMovement(dir.scale(0.92));
                        sl.addFreshEntity(fire);
                        this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_SHOOT_FIRE.get(), 1.3F, 1.0F);
                    }
                }
            }
            case "flare_whip" -> {
                if (stageTick == 2) {
                    double yaw = CombatGeometry.yawDegreesToRad(this.getYRot());
                    this.playSound(SoundEvents.BLAZE_SHOOT, 1.8F, 0.75F);
                    Vec3 ground = new Vec3(this.getX(), getArenaFloorY(), this.getZ());
                    ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_WAVE,
                            ground, Vec3.ZERO, 10.5F, 10, 0xEEFF6B1A);
                    for (LivingEntity p : getArenaVictims()) {
                        if (CombatGeometry.isInsideArc(ground, yaw, p.position(), 0.0, 10.5, Math.toRadians(95.0), 4.0)) {
                            p.hurt(new DamageSource(damageSources().inFire().typeHolder(), this, this), scaledDamage(11.0F));
                            p.setSecondsOnFire(5);
                        }
                    }
                }
            }
            case "sun_pillars" -> {
                if (stageTick == 1) {
                    this.playSound(SoundEvents.GENERIC_EXPLODE, 1.4F, 1.15F);
                    ModNetworking.broadcastCameraShake(sl, this.position(), 0.7F, 10);
                    for (Vec3 p : this.sunPillarTargets) {
                        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_RAY,
                                p, p.add(0, 12, 0), 1.4F, 10, 0xEEFF9A22);
                        ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS, p.add(0, .6, 0), p.add(0, .6, 0), 1.4F, 10, 0xEEFF8A1C);
                        for (LivingEntity pl : getArenaVictims()) {
                            if (Math.hypot(pl.getX() - p.x, pl.getZ() - p.z) <= 2.9) {
                                pl.hurt(new DamageSource(damageSources().inFire().typeHolder(), this, this), scaledDamage(10.5F));
                                pl.setSecondsOnFire(4);
                            }
                        }
                    }
                }
            }
            case "fire_minions" -> {
                if (stageTick == 3) {
                    int existing = sl.getEntitiesOfClass(FireMinion.class, getArenaBounds().inflate(4.0)).size();
                    if (existing < 3) {
                        for (int i = 0; i < 2; i++) {
                            FireMinion minion = AetherEntityTypes.FIRE_MINION.get().create(sl);
                            if (minion != null) {
                                double yaw = Math.toRadians(getYRot());
                                double offset = i == 0 ? -3.5 : 3.5;
                                Vec3 spawn = clampInsideArena(position().add(offset * Math.cos(yaw), .5, offset * Math.sin(yaw)));
                                minion.moveTo(spawn.x, spawn.y, spawn.z);
                                if (sl.addFreshEntity(minion)) {
                                    minion.setTarget(target);
                                    ModNetworking.broadcastTelegraph(sl, ModNetworking.TelegraphKind.SOLAR_BITS,
                                            spawn, spawn, 1.15F, 9, 0xFFFF9028);
                                }
                            }
                        }
                    }
                }
            }
            case "supernova_meteor" -> {
                if (stageTick == 4) {
                    Vec3 drop = new Vec3(target.getX(), getArenaFloorY(), target.getZ());
                    sl.addFreshEntity(new SunMeteorEntity(sl, this, drop, scaledDamage(12.5F)));
                    this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_SHOOT_FIRE.get(), 2.0F, 0.65F);
                }
            }
            case "helios_beam" -> {
                double progress = stageTick / (double) (action.activeTicks() - 1);
                double yaw = beamStartYawRad + Math.toRadians(130.0) * progress;
                Vec3 start = position().add(0, BEAM_HEIGHT, 0);
                Vec3 end = aimBeam(target, yaw);
                // Check each sweep step so distant players cannot fall between four-tick samples.
                for (LivingEntity p : getArenaVictims()) {
                    if (stageTick < nextBeamHit.getOrDefault(p.getId(), 0)) continue;
                    if (CombatGeometry.distanceToSegment(start, end, p.getBoundingBox().getCenter()) <= 1.35) {
                        nextBeamHit.put(p.getId(), stageTick + 4);
                        p.hurt(new DamageSource(damageSources().inFire().typeHolder(), this, this), scaledDamage(7.5F));
                        p.setSecondsOnFire(5);
                    }
                }
            }
            case "frost_volley" -> {
                facePosition(target.position());
                if (stageTick == 0 || stageTick == 8 || stageTick == 16) {
                    Vec3 spawn = this.position().add(0, 1.8, 0);
                    Vec3 dir = target.getEyePosition().subtract(spawn).normalize();
                    SunFrostOrbEntity frost = new SunFrostOrbEntity(sl, this, scaledDamage(7.5F), true);
                    frost.setPos(spawn.x, spawn.y, spawn.z);
                    frost.setDeltaMovement(dir.scale(0.68));
                    sl.addFreshEntity(frost);
                    this.playSound(AetherSoundEvents.ENTITY_SUN_SPIRIT_SHOOT_ICE.get(), 1.5F, 1.15F);
                }
            }
            default -> {}
        }
    }

    private double getArenaFloorY() {
        // SolarCitadelStructure puts the lower room bound at floor block Y - 1.
        if (getDungeon() != null) return getDungeon().roomBounds().minY + 2;
        return getTarget() == null ? getY() : getTarget().getY();
    }

    private Vec3 clampInsideArena(Vec3 pos) {
        if (this.getDungeon() == null) {
            return pos;
        }
        var b = this.getDungeon().roomBounds();
        return new Vec3(
                Math.max(b.minX + 2.5, Math.min(b.maxX - 2.5, pos.x)),
                Math.max(b.minY + 0.5, Math.min(b.maxY - 2.0, pos.y)),
                Math.max(b.minZ + 2.5, Math.min(b.maxZ - 2.5, pos.z)));
    }

    private void facePosition(Vec3 pos) {
        double dx = pos.x - this.getX();
        double dz = pos.z - this.getZ();
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float nextYaw = Mth.approachDegrees(this.getYRot(), targetYaw, 18.0F);
        this.setYRot(nextYaw);
        this.yBodyRot = Mth.approachDegrees(this.yBodyRot, nextYaw, 16.0F);
        this.yHeadRot = Mth.approachDegrees(this.yHeadRot, targetYaw, 24.0F);
    }

    @Override
    public BlockState convertBlock(BlockState state) {
        Function<BlockState, BlockState> fn = DUNGEON_BLOCK_CONVERSIONS.get(state.getBlock());
        return fn != null ? fn.apply(state) : null;
    }

    private static final java.util.function.Supplier<Music> SERVANT_MUSIC = com.google.common.base.Suppliers.memoize(() -> new Music(AetherSoundEvents.MUSIC_BOSS_SUN_SPIRIT.getHolder().orElseThrow(), 0, 0, true));

    @Override
    public Music getBossMusic() {
        return SERVANT_MUSIC.get();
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
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<RemasteredSunSpiritEntity> state) {
        BossAction.ActionStage stage = this.getActiveActionStage();
        if (stage == BossAction.ActionStage.STAGGERED) {
            return state.setAndContinue(RawAnimation.begin().thenLoop("frozen_stagger"));
        }
        if (stage == BossAction.ActionStage.TRANSITION) {
            return state.setAndContinue(RawAnimation.begin().thenPlay("phase_transition").thenLoop("idle"));
        }
        String actionId = this.getActiveActionId();
        if (!actionId.isEmpty()) {
            return state.setAndContinue(RawAnimation.begin().thenPlayAndHold(actionId));
        }
        return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
    }
}
