package net.xuwu.aetherreforged.combat;

import com.aetherteam.aether.entity.AetherBossMob;
import com.aetherteam.aether.entity.monster.dungeon.boss.BossNameGenerator;
import com.aetherteam.aether.network.packet.serverbound.BossInfoPacket;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.PacketDistributor;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.network.ModNetworking;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Shared foundation for all three Remastered Aether Bosses.
 * Bridges The Aether's AetherBossMob / BossRoomTracker room locking, advancements, and music
 * with our phased BossActionController, secondary poise/shield bar, multiplayer scaling, and GeckoLib rendering.
 */
public abstract class RemasteredBossEntity<T extends RemasteredBossEntity<T>>
        extends Monster implements GeoEntity, AetherBossMob<T>, IEntityAdditionalSpawnData {

    private static final EntityDataAccessor<Boolean> DATA_BOSS_FIGHT =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ACTION_ID =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_ACTION_STAGE =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SECONDARY_VALUE =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SECONDARY_MAX =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Component> DATA_BOSS_NAME =
            SynchedEntityData.defineId(RemasteredBossEntity.class, EntityDataSerializers.COMPONENT);

    private static final Map<ServerLevel, Set<RemasteredBossEntity<?>>> LOADED_BOSSES = new WeakHashMap<>();

    public static Collection<RemasteredBossEntity<?>> getLoadedBosses(ServerLevel level) {
        Set<RemasteredBossEntity<?>> set = LOADED_BOSSES.get(level);
        return set == null ? List.of() : set;
    }

    protected final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    protected final BossActionController actionController = new BossActionController();
    private final BossDamageBudget damageBudget = new BossDamageBudget();

    protected final float protectedDamage(DamageSource source, float amount,
            net.xuwu.aetherreforged.core.AetherReforgedConfig.Protection rules) {
        // Command kills must not consume or be limited by the combat damage budget.
        if (source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return amount;
        var attacker = source.getEntity();
        if (attacker == null && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
            attacker = projectile.getOwner();
        }
        boolean player = attacker instanceof Player || source.getDirectEntity() instanceof Player;
        if (!player && rules.capEnabled.get()) amount = Math.min(amount, rules.hitCap.get().floatValue());
        if (rules.rangeEnabled != null && rules.rangeEnabled.get()) {
            var origin = attacker != null ? attacker.position() : source.getSourcePosition();
            if (origin != null) amount *= BossDamageBudget.distanceFactor(position().distanceTo(origin), rules.range.get());
        }
        if (amount <= 0) return 0;
        if (!player && rules.dynamicEnabled.get()) {
            return damageBudget.limit(level().getGameTime(), amount, rules.capacity.get(), rules.recovery.get());
        }
        return amount;
    }

    protected final Random combatRandom = new Random();
    protected final ServerBossEvent bossEvent;

    @Nullable
    private BossRoomTracker<T> dungeon;
    private double baseMaxHealth;
    private int scaledPlayerCount = 1;

    protected RemasteredBossEntity(EntityType<? extends T> type, Level level, BossEvent.BossBarColor barColor) {
        super(type, level);
        this.bossEvent = this.usesCustomBossHud()
                ? new HudBossEvent(this, this.generateDefaultBossName(), barColor)
                : new ServerBossEvent(this.getDisplayName(), barColor, BossEvent.BossBarOverlay.PROGRESS);
        this.bossEvent.setPlayBossMusic(true);
        this.bossEvent.setVisible(false);
        this.xpReward = 50;
        this.setPersistenceRequired();
        this.baseMaxHealth = this.getAttributeValue(Attributes.MAX_HEALTH);
        registerCombatActions();
    }

    protected abstract void registerCombatActions();

    public abstract ModNetworking.BossTheme getBossTheme();

    public abstract String getSecondaryBarLabelKey();

    public abstract float getBaseSecondaryBarMax();

    public abstract float getPhaseTwoThreshold();

    protected abstract Component generateDefaultBossName();

    protected abstract void onEnterPhaseTwo();

    protected abstract void onSecondaryBarDepleted();

    protected abstract void onDropBossRewards(DamageSource source);

    /**
     * When true, syncs boss health + secondary posture/poise gauge to ReforgedBossHud keyed by bossEvent UUID
     * so CustomizeGuiOverlayEvent.BossEventProgress replaces the default bar cleanly with zero duplicates.
     */
    protected boolean usesCustomBossHud() {
        return false;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_BOSS_FIGHT, false);
        this.entityData.define(DATA_PHASE, 1);
        this.entityData.define(DATA_ACTION_ID, "");
        this.entityData.define(DATA_ACTION_STAGE, BossAction.ActionStage.IDLE.wireId());
        this.entityData.define(DATA_ACTION_TICK, 0);
        this.entityData.define(DATA_SECONDARY_VALUE, 100.0F);
        this.entityData.define(DATA_SECONDARY_MAX, 100.0F);
        this.entityData.define(DATA_BOSS_NAME, Component.empty());
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData groupData, @Nullable CompoundTag spawnTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, groupData, spawnTag);
        if (this.getBossName().getString().isEmpty()) {
            this.setBossName(generateDefaultBossName());
        }
        float secMax = getBaseSecondaryBarMax();
        this.setSecondaryMax(secMax);
        this.setSecondaryValue(secMax);
        applyConfigHealthScaling(1);
        return data;
    }

    public void applyConfigHealthScaling(int playerCount) {
        int clampedPlayers = Math.max(1, playerCount);
        this.scaledPlayerCount = clampedPlayers;
        double configMult = AetherReforgedConfig.BOSS_HEALTH_MULTIPLIER.get();
        double mpBonus = (clampedPlayers - 1) * AetherReforgedConfig.MULTIPLAYER_HEALTH_BONUS_PER_PLAYER.get();
        double targetMax = Math.max(20.0, this.baseMaxHealth * configMult * (1.0 + mpBonus));
        AttributeInstance attr = this.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) {
            float ratio = this.getMaxHealth() > 0 ? this.getHealth() / this.getMaxHealth() : 1.0F;
            attr.setBaseValue(targetMax);
            this.setHealth((float) Math.max(1.0, targetMax * ratio));
        }
    }

    public float scaledDamage(float baseDamage) {
        return (float) (baseDamage * AetherReforgedConfig.BOSS_DAMAGE_MULTIPLIER.get());
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            serverBossTick();
        } else if (this.isStaggered() && this.isAlive() && this.tickCount % 4 == 0) {
            double angle = this.tickCount * 0.35;
            double r = this.getBbWidth() * 0.55;
            this.level().addParticle(
                    ParticleTypes.END_ROD,
                    this.getX() + Math.cos(angle) * r,
                    this.getY() + this.getBbHeight() + 0.25,
                    this.getZ() + Math.sin(angle) * r,
                    0.0, 0.025, 0.0
            );
        }
    }

    protected final void syncBossHud() {
        if (bossEvent instanceof HudBossEvent hud && tickCount % 2 == 0) hud.syncVisiblePlayers();
    }

    protected void serverBossTick() {
        boolean customHud = this.usesCustomBossHud();
        if (this.isBossFight() && (!customHud || this.isAlive())) {
            if (this.dungeon != null) {
                // Nitrogen normally resets a room as soon as the last player leaves.
                // Keep player tracking and the room boundary while a live mob duel is in progress.
                if (BossTargets.hasMobTarget(this) && this.dungeon.roomBounds().intersects(getTarget().getBoundingBox())
                        && this.dungeon.isBossWithinRoom()) {
                    this.dungeon.trackPlayers();
                } else {
                    this.trackDungeon();
                }
                int activePlayers = Math.max(1, this.dungeon.dungeonPlayers().size());
                if (activePlayers > this.scaledPlayerCount) {
                    applyConfigHealthScaling(activePlayers);
                }
                // Tracking can reset the fight when the arena empties.
                if (customHud && !this.isBossFight()) {
                    this.syncActionStateToClients();
                    return;
                }
            }
            if (this.getPhase() == 1 && this.getHealth() / this.getMaxHealth() <= getPhaseTwoThreshold()) {
                beginPhaseTwo();
            }
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
            if (!customHud) {
                Component name = this.getBossName();
                this.bossEvent.setName(name.getString().isEmpty() ? this.getDisplayName() : name);
            }
            this.bossEvent.setVisible(true);
            syncBossHud();
        } else {
            this.bossEvent.setVisible(false);
        }
        syncActionStateToClients();
    }

    protected void beginPhaseTwo() {
        this.setPhase(2);
        this.actionController.startTransition(42);
        this.onEnterPhaseTwo();
        if (this.level() instanceof ServerLevel sl) {
            ModNetworking.broadcastCameraShake(sl, this.position(), 1.1F, 28);
        }
    }

    protected void syncActionStateToClients() {
        BossAction current = this.actionController.getCurrentAction();
        String id = current != null ? current.id() : "";
        this.entityData.set(DATA_ACTION_ID, id);
        this.entityData.set(DATA_ACTION_STAGE, this.actionController.getCurrentStage().wireId());
        this.entityData.set(DATA_ACTION_TICK, this.actionController.getActionTick());
    }

    public void startBossEncounter(@Nullable Player triggerPlayer) {
        if (this.isBossFight()) {
            return;
        }
        this.setBossFight(true);
        this.setPhase(1);
        this.actionController.reset();
        this.refillSecondaryBar();
        if (this.dungeon != null) {
            this.closeRoom();
        }
        if (triggerPlayer instanceof ServerPlayer serverPlayer) {
            com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> serverPlayer), new BossInfoPacket.Display(this.bossEvent.getId(), this.getId()));
            this.bossEvent.addPlayer(serverPlayer);
        }
        for (ServerPlayer player : this.bossEvent.getPlayers()) {
            com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new BossInfoPacket.Display(this.bossEvent.getId(), this.getId()));
        }
        if (triggerPlayer != null && !triggerPlayer.isCreative() && !triggerPlayer.isSpectator()) {
            this.setTarget(triggerPlayer);
        }
    }

    public boolean reduceSecondaryBar(float amount) {
        if (amount <= 0.0F || this.isStaggered() || this.actionController.isInTransition()) {
            return false;
        }
        float next = Math.max(0.0F, this.getSecondaryValue() - amount);
        this.setSecondaryValue(next);
        if (next <= 0.0F) {
            this.onSecondaryBarDepleted();
            return true;
        }
        return false;
    }

    public void refillSecondaryBar() {
        this.setSecondaryValue(this.getSecondaryMax());
    }

    public boolean isPositionInArena(BlockPos pos) {
        if (this.dungeon != null) {
            return this.dungeon.roomBounds().contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        }
        return this.blockPosition().distSqr(pos) <= 22.0 * 22.0;
    }

    public Vec3 getArenaCenter() {
        if (this.dungeon != null) {
            return this.dungeon.originCoordinates();
        }
        return this.position();
    }

    public AABB getArenaBounds() {
        if (this.dungeon != null) {
            return this.dungeon.roomBounds();
        }
        return this.getBoundingBox().inflate(18.0, 10.0, 18.0);
    }

    @Override
    public void reset() {
        damageBudget.reset();
        this.setBossFight(false);
        this.setPhase(1);
        this.setTarget(null);
        this.actionController.reset();
        this.setHealth(this.getMaxHealth());
        this.refillSecondaryBar();
        if (this.dungeon != null) {
            Vec3 origin = this.dungeon.originCoordinates();
            this.moveTo(origin.x, origin.y, origin.z, this.getYRot(), 0.0F);
            this.openRoom();
        }
    }

    @Override
    public void die(DamageSource source) {
        this.setDeltaMovement(Vec3.ZERO);
        if (!this.level().isClientSide()) {
            this.bossEvent.setProgress(0.0F);
            this.removeBossEvent();
            if (this.dungeon != null) {
                this.dungeon.grantAdvancements(source);
                this.tearDownRoom();
            }
            this.onDropBossRewards(source);
        }
        super.die(source);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (this.level() instanceof ServerLevel sl) {
            LOADED_BOSSES.computeIfAbsent(sl, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(this);
        }
    }

    @Override
    public void onRemovedFromWorld() {
        if (this.level() instanceof ServerLevel sl) {
            Set<RemasteredBossEntity<?>> set = LOADED_BOSSES.get(sl);
            if (set != null) {
                set.remove(this);
                if (set.isEmpty()) {
                    LOADED_BOSSES.remove(sl);
                }
            }
            if (this.usesCustomBossHud()) {
                this.removeBossEvent();
            }
        }
        super.onRemovedFromWorld();
    }

    private void removeBossEvent() {
        this.bossEvent.setVisible(false);
        for (ServerPlayer player : this.bossEvent.getPlayers()) {
            com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new BossInfoPacket.Remove(this.bossEvent.getId(), this.getId()));
        }
        this.bossEvent.removeAllPlayers();
    }

    @Override
    public void checkDespawn() {
        if (this.level().getDifficulty() == Difficulty.PEACEFUL && this.shouldDespawnInPeaceful()) {
            this.discard();
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new BossInfoPacket.Display(this.bossEvent.getId(), this.getId()));
        if (this.dungeon == null || this.dungeon.isPlayerTracked(player)) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new BossInfoPacket.Remove(this.bossEvent.getId(), this.getId()));
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void onDungeonPlayerAdded(@Nullable Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            com.aetherteam.aether.network.AetherPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> serverPlayer), new BossInfoPacket.Display(this.bossEvent.getId(), this.getId()));
            this.bossEvent.addPlayer(serverPlayer);
        }
    }

    @Override
    public void onDungeonPlayerRemoved(@Nullable Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            this.bossEvent.removePlayer(serverPlayer);
        }
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // --- Accessors ---

    @Override
    public Component getBossName() {
        Component custom = this.entityData.get(DATA_BOSS_NAME);
        return custom.getString().isEmpty() ? this.getDisplayName() : custom;
    }

    @Override
    public void setBossName(Component name) {
        this.entityData.set(DATA_BOSS_NAME, name);
        if (!this.usesCustomBossHud()) {
            this.bossEvent.setName(name);
        }
    }

    @Override
    public boolean isBossFight() {
        return this.entityData.get(DATA_BOSS_FIGHT);
    }

    @Override
    public void setBossFight(boolean fight) {
        this.entityData.set(DATA_BOSS_FIGHT, fight);
        this.bossEvent.setVisible(fight);
    }

    @Override
    @Nullable
    public BossRoomTracker<T> getDungeon() {
        return this.dungeon;
    }

    @Override
    public void setDungeon(@Nullable BossRoomTracker<T> dungeon) {
        this.dungeon = dungeon;
    }

    @Override
    public int getDeathScore() {
        return this.deathScore;
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, Math.max(1, Math.min(2, phase)));
    }

    public String getActiveActionId() {
        return this.entityData.get(DATA_ACTION_ID);
    }

    public BossAction.ActionStage getActiveActionStage() {
        return BossAction.ActionStage.fromWireId(this.entityData.get(DATA_ACTION_STAGE));
    }

    public int getActiveActionTick() {
        return this.entityData.get(DATA_ACTION_TICK);
    }

    public boolean isStaggered() {
        return this.getActiveActionStage() == BossAction.ActionStage.STAGGERED || this.actionController.isStaggered();
    }

    public float getSecondaryValue() {
        return this.entityData.get(DATA_SECONDARY_VALUE);
    }

    public void setSecondaryValue(float value) {
        this.entityData.set(DATA_SECONDARY_VALUE, Math.max(0.0F, Math.min(this.getSecondaryMax(), value)));
    }

    public float getSecondaryMax() {
        return this.entityData.get(DATA_SECONDARY_MAX);
    }

    public void setSecondaryMax(float max) {
        this.entityData.set(DATA_SECONDARY_MAX, Math.max(1.0F, max));
    }

    public BossActionController getActionController() {
        return this.actionController;
    }

    protected List<Player> getArenaPlayers() {
        AABB bounds = getArenaBounds().inflate(2.0);
        List<? extends Player> players = this.level().players();
        if (players.isEmpty()) {
            return List.of();
        }
        List<Player> result = new ArrayList<>();
        for (Player p : players) {
            if (p.isAlive() && !p.isSpectator() && !p.isCreative() && bounds.intersects(p.getBoundingBox())) {
                result.add(p);
            }
        }
        return result;
    }

    protected List<LivingEntity> getArenaVictims() {
        return level().getEntitiesOfClass(LivingEntity.class, getArenaBounds().inflate(2.0),
                target -> BossTargets.canHit(this, target));
    }

    protected boolean hasAssignedOpponent() {
        return BossTargets.hasMobTarget(this)
                && (this.dungeon == null || getArenaBounds().intersects(getTarget().getBoundingBox()));
    }

    protected LivingEntity acquireTarget() {
        AABB area = getArenaBounds().inflate(2.0);
        if (this.dungeon == null && hasAssignedOpponent()) return getTarget();
        return BossTargets.acquire(this, area);
    }

    protected static Component randomAetherBossTitle(String suffixKey, Random random) {
        String name = BossNameGenerator.generateBossName(net.minecraft.util.RandomSource.create(random.nextLong())).getString();
        return Component.literal(name + ", ").append(Component.translatable(suffixKey));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.addBossSaveData(tag);
        tag.putInt("ReforgedPhase", this.getPhase());
        tag.putFloat("ReforgedSecondary", this.getSecondaryValue());
        tag.putFloat("ReforgedSecondaryMax", this.getSecondaryMax());
        tag.putDouble("ReforgedBaseMaxHealth", this.baseMaxHealth);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.readBossSaveData(tag);
        if (tag.contains("ReforgedPhase")) {
            this.setPhase(tag.getInt("ReforgedPhase"));
        }
        if (tag.contains("ReforgedSecondaryMax")) {
            this.setSecondaryMax(tag.getFloat("ReforgedSecondaryMax"));
        }
        if (tag.contains("ReforgedSecondary")) {
            this.setSecondaryValue(tag.getFloat("ReforgedSecondary"));
        }
        if (tag.contains("ReforgedBaseMaxHealth")) {
            this.baseMaxHealth = tag.getDouble("ReforgedBaseMaxHealth");
        }
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeUtf(this.getBossName().getString());
        buffer.writeInt(this.getPhase());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        String name = buffer.readUtf();
        if (!name.isEmpty()) {
            this.setBossName(Component.literal(name));
        }
        this.setPhase(buffer.readInt());
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public ResourceLocation getBossBarTexture() {
        return switch (getBossTheme()) {
            case BRONZE -> new ResourceLocation("aether", "boss_bar/slider");
            case SILVER, DIAMOND -> new ResourceLocation("aether", "boss_bar/valkyrie_queen");
            case GOLD, SOLAR_SERVANT -> new ResourceLocation("aether", "boss_bar/sun_spirit");
        };
    }

    public ResourceLocation getBossBarBackgroundTexture() {
        return switch (getBossTheme()) {
            case BRONZE -> new ResourceLocation("aether", "boss_bar/slider_background");
            case SILVER, DIAMOND -> new ResourceLocation("aether", "boss_bar/valkyrie_queen_background");
            case GOLD, SOLAR_SERVANT -> new ResourceLocation("aether", "boss_bar/sun_spirit_background");
        };
    }

    private static final class HudBossEvent extends ServerBossEvent {
        private final RemasteredBossEntity<?> boss;

        private HudBossEvent(RemasteredBossEntity<?> boss, Component name, BossBarColor color) {
            super(name, color, BossBarOverlay.PROGRESS);
            this.boss = boss;
        }

        @Override
        public void addPlayer(ServerPlayer player) {
            if (this.isVisible() && !this.getPlayers().contains(player)) {
                this.sendHudSync(player, true);
            }
            super.addPlayer(player);
        }

        @Override
        public void removePlayer(ServerPlayer player) {
            boolean wasReceivingBar = this.isVisible() && this.getPlayers().contains(player);
            super.removePlayer(player);
            if (wasReceivingBar) {
                this.sendHudSync(player, false);
            }
        }

        @Override
        public void setVisible(boolean visible) {
            if (this.isVisible() == visible) {
                return;
            }
            // Prime the custom HUD before ADD and clear it after REMOVE on the same connection.
            if (visible) {
                for (ServerPlayer player : this.getPlayers()) {
                    this.sendHudSync(player, true);
                }
            }
            super.setVisible(visible);
            if (!visible) {
                for (ServerPlayer player : this.getPlayers()) {
                    this.sendHudSync(player, false);
                }
            }
        }

        private void syncVisiblePlayers() {
            for (ServerPlayer player : this.getPlayers()) {
                this.sendHudSync(player, true);
            }
        }

        private void sendHudSync(ServerPlayer player, boolean active) {
            float health = active ? Mth.clamp(this.boss.getHealth() / this.boss.getMaxHealth(), 0.0F, 1.0F) : 0.0F;
            float secondary = active ? Mth.clamp(this.boss.getSecondaryValue() / this.boss.getSecondaryMax(), 0.0F, 1.0F) : 0.0F;
            ModNetworking.sendHudSync(player, this.getId(), active, this.boss.getBossTheme(),
                    this.getName().getString(), health, secondary, this.boss.getSecondaryBarLabelKey(),
                    this.boss.getPhase(), active && this.boss.isStaggered());
        }
    }
}
