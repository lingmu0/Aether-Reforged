package net.xuwu.aetherreforged.entity.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.lunar.StarTrials;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.state.BoneSnapshot;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animatable.model.CoreGeoModel;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static net.xuwu.aetherreforged.entity.lunar.GuardianCombat.flat;
import static net.xuwu.aetherreforged.entity.lunar.GuardianSkill.*;

/** Trial guardians and their independent spawn-egg variants share equipment, stats and combat. */
public final class StarGuardian extends Skeleton implements GeoEntity {
    public static final EntityDimensions HEAVY = EntityDimensions.scalable(1.56F, 3.12F);
    private static final GuardianSkill[] SKILLS = GuardianSkill.values();
    private static final EntityDataAccessor<Integer> SLOT = SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<BlockPos>> CITY = SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<BlockPos> CAST_BASE = SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> SKILL = SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Vector3f> ORIGIN = vector();
    private static final EntityDataAccessor<Vector3f> FORWARD = vector();
    private static final EntityDataAccessor<Vector3f> MARK = vector();
    private static final List<EntityDataAccessor<Vector3f>> RAY_FROM;
    private static final List<EntityDataAccessor<Vector3f>> RAY_TO;

    static {
        // Keep the original six accessor IDs (three starts, then three ends). Allocate the
        // additional pair of rays last, but index the completed fan from one edge to the other.
        var starts = new ArrayList<>(List.of(vector(), vector(), vector()));
        var ends = new ArrayList<>(List.of(vector(), vector(), vector()));
        for (int n = starts.size(); n < LANCE.rayCount(); n += 2) {
            starts.add(0, vector());
            starts.add(vector());
            ends.add(0, vector());
            ends.add(vector());
        }
        RAY_FROM = List.copyOf(starts);
        RAY_TO = List.copyOf(ends);
    }

    private static EntityDataAccessor<Vector3f> vector() {
        return SynchedEntityData.defineId(StarGuardian.class, EntityDataSerializers.VECTOR3);
    }

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private final GuardianCombat combat = new GuardianCombat(this);
    private final int[] readyAt = new int[SKILLS.length];
    private final int fixedSlot;
    private GuardianSkill previous = NONE;
    private Player lockedTarget;
    private int decideAt;

    public StarGuardian(EntityType<? extends StarGuardian> type, Level level) {
        this(type, level, -1);
    }

    public StarGuardian(EntityType<? extends StarGuardian> type, Level level, int fixedSlot) {
        super(type, level);
        this.fixedSlot = fixedSlot;
        configureRole(fixedSlot < 0 ? 0 : fixedSlot);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(SLOT, -1);
        this.entityData.define(CITY, Optional.empty());
        this.entityData.define(CAST_BASE, BlockPos.ZERO);
        this.entityData.define(SKILL, NONE.ordinal());
        this.entityData.define(START, 0L);
        this.entityData.define(ORIGIN, new Vector3f());
        this.entityData.define(FORWARD, new Vector3f(0, 0, 1));
        this.entityData.define(MARK, new Vector3f());
        RAY_FROM.forEach(key -> this.entityData.define(key, new Vector3f()));
        RAY_TO.forEach(key -> this.entityData.define(key, new Vector3f()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(SLOT)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return sentinel() ? HEAVY : super.getDimensions(pose);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return sentinel() ? 2.68F : super.getStandingEyeHeight(pose, size);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 5, true, false, this::validTarget));
    }

    // Skeleton's bow goal would bypass every telegraph, and conversion would invalidate the trial UUID.
    @Override public void reassessWeaponGoal() {}
    @Override protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {}
    @Override protected void doFreezeConversion() { setFreezeConverting(false); }
    @Override protected boolean isSunBurnTick() { return false; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
    @Override protected SoundEvent getHurtSound(DamageSource src) { return SoundEvents.AMETHYST_BLOCK_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.BEACON_DEACTIVATE; }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data, tag);
        // Undo the skeleton's random loot pickup and follow range bonus for egg and command spawns.
        setCanPickUpLoot(false);
        var followRange = getAttribute(Attributes.FOLLOW_RANGE);
        // In 1.20.1 Mob.finalizeSpawn gives this modifier a fresh UUID on each spawn.
        for (var modifier : List.copyOf(followRange.getModifiers())) {
            if ("Random spawn bonus".equals(modifier.getName())) followRange.removeModifier(modifier);
        }
        return result;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.aether_reforged." +
                (sentinel() ? "star_sentinel" : mage() ? "mirror_mage" : "star_blade"));
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack((sentinel() ? ModRegistries.STAR_SENTINEL_SPAWN_EGG
                : mage() ? ModRegistries.MIRROR_MAGE_SPAWN_EGG : ModRegistries.STAR_BLADE_SPAWN_EGG).get());
    }

    public int slot() { return entityData.get(SLOT); }
    boolean trialBound() { return entityData.get(CITY).isPresent(); }
    public boolean sentinel() { return slot() == 2; }
    public boolean mage() { return REFRACT.matches(slot()); }
    public GuardianSkill skill() { return SKILLS[entityData.get(SKILL)]; }
    public boolean guarding() { return skill() == AEGIS && AEGIS.active((int) skillAge(0)); }

    public float skillAge(float partialTick) {
        return Mth.clamp((level().getGameTime() - entityData.get(START)) + partialTick, 0, skill().duration());
    }

    public BlockPos home() {
        Optional<BlockPos> city = entityData.get(CITY);
        if (city.isPresent()) return city.get().offset(StarTrials.SPAWNS.get(slot()));
        return skill() == NONE ? blockPosition() : entityData.get(CAST_BASE);
    }

    // Local offsets preserve subpixel precision in far-away cities. Never re-aim during a wind-up.
    private Vec3 readPoint(EntityDataAccessor<Vector3f> key) {
        return Vec3.atLowerCornerOf(home()).add(new Vec3(entityData.get(key)));
    }

    private void writePoint(EntityDataAccessor<Vector3f> key, Vec3 point) {
        entityData.set(key, point.subtract(Vec3.atLowerCornerOf(home())).toVector3f());
    }

    public Vec3 origin() { return readPoint(ORIGIN); }
    public Vec3 forward() { return new Vec3(entityData.get(FORWARD)); }
    public Vec3 mark() { return readPoint(MARK); }
    public Vec3 rayStart(int index) { return readPoint(RAY_FROM.get(index)); }
    public Vec3 rayEnd(int index) { return readPoint(RAY_TO.get(index)); }
    public Vec3 relayAnchor(int index) { return Vec3.atBottomCenterOf(home().offset(index == 0 ? -6 : 6, 0, -4)); }

    void setRay(int index, Vec3 from, Vec3 to) {
        writePoint(RAY_FROM.get(index), from);
        writePoint(RAY_TO.get(index), to);
    }

    public void bind(BlockPos origin, int slot) {
        configureRole(slot);
        entityData.set(CITY, Optional.of(origin.immutable()));
        moveTo(home(), 180, 0);
    }

    private void configureRole(int slot) {
        entityData.set(SLOT, slot);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(sentinel() ? 160 : mage() ? 32 : 40);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(sentinel() ? 8 : 4);
        getAttribute(Attributes.ARMOR).setBaseValue(sentinel() ? 10 : mage() ? 3 : 6);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(28);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(sentinel() ? 0.27 : mage() ? 0.26 : 0.31);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(sentinel() ? 0.92 : mage() ? 0.35 : 0.25);
        setHealth(getMaxHealth());
        decideAt = 6 + slot % 3 * 5;
    }

    // Older trial saves carry both StarCity and StarSlot. A slot alone selects a free guardian's kit.
    record Deployment(int slot, Optional<BlockPos> city) {
        static Deployment load(CompoundTag tag, int fixedSlot) {
            if (fixedSlot >= 0) return new Deployment(fixedSlot, Optional.empty());
            int slot = tag.contains("StarSlot", Tag.TAG_ANY_NUMERIC) ? tag.getInt("StarSlot") : -1;
            if (slot < 0 || slot >= StarTrials.SPAWNS.size()) return new Deployment(0, Optional.empty());
            return new Deployment(slot, tag.contains("StarCity", Tag.TAG_LONG)
                    ? Optional.of(BlockPos.of(tag.getLong("StarCity"))) : Optional.empty());
        }

        void save(CompoundTag tag) {
            tag.putInt("StarSlot", slot);
            if (city.isPresent()) tag.putLong("StarCity", city.get().asLong());
            else tag.remove("StarCity");
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        new Deployment(slot(), entityData.get(CITY)).save(tag);
        CompoundTag cooldowns = new CompoundTag();
        for (GuardianSkill skill : SKILLS) {
            int left = readyAt[skill.ordinal()] - tickCount;
            if (left > 0) cooldowns.putInt(skill.clip(), left);
        }
        tag.put("StarCooldowns", cooldowns);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        Deployment deployment = Deployment.load(tag, fixedSlot);
        if (deployment.slot() != slot()) configureRole(deployment.slot());
        entityData.set(CITY, deployment.city());
        // Apply saved health and any user attribute overrides against the correct role's maximum.
        super.readAdditionalSaveData(tag);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        setCustomNameVisible(false);
        // Migrate the automatically assigned trial labels without removing player-written names.
        if (hasCustomName() && (getTypeName().equals(getCustomName())
                || sentinel() && Component.translatable("entity.aether_reforged.star_guardian").equals(getCustomName()))) {
            setCustomName(null);
        }
        // A reloaded entity must telegraph a fresh cast, never resume an unseen attack.
        CompoundTag cooldowns = tag.getCompound("StarCooldowns");
        for (GuardianSkill skill : SKILLS) {
            readyAt[skill.ordinal()] = tickCount + Mth.clamp(cooldowns.getInt(skill.clip()), 0, skill.cooldown());
        }
        endSkill(12);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof StarGuardian || other instanceof AstralLunarisEntity
                || other instanceof LunarMirageEntity || super.isAlliedTo(other);
    }

    boolean opponent(Player player) {
        return player.level() == level() && player.isAlive() && !player.isSpectator() && !player.isCreative()
                && !isAlliedTo(player) && canAttack(player);
    }

    private boolean validTarget(LivingEntity candidate) {
        if (!(candidate instanceof Player player) || !opponent(player)) return false;
        if (!trialBound()) return player.distanceToSqr(this) <= Mth.square(getAttributeValue(Attributes.FOLLOW_RANGE));
        BlockPos home = home();
        return Math.abs(player.getY() - home.getY()) <= 5 && player.distanceToSqr(Vec3.atBottomCenterOf(home)) <= 22 * 22;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() != null && isAlliedTo(source.getEntity())) return false;
        Vec3 pos = source.getSourcePosition();
        if (guarding() && pos != null && !source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            Vec3 delta = flat(pos.subtract(position()));
            if (AEGIS.contains(delta.length(), delta.normalize().dot(forward()))) {
                playSound(SoundEvents.SHIELD_BLOCK, 1.1F, 1.25F);
                if (level() instanceof ServerLevel level) {
                    Vec3 point = position().add(0, 1.70, 0).add(forward().scale(1.22));
                    ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.GUARD_SHARDS,
                            point, point, 2.2F, 10, 0xFF88F4FF);
                }
                return false;
            }
        }
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (hit && isAlive() && level() instanceof ServerLevel level && source.getDirectEntity() instanceof Player
                && (skill() == NOVA || skill() == REFRACT) && skillAge(0) < skill().impact() && before - getHealth() >= 5) {
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 1.25F);
            Vec3 focus = position().add(0, 1.55, 0);
            ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.GUARD_SHARDS,
                    focus, focus, 1.85F, 10, 0xFFB087FF);
            endSkill(20);
        }
        return hit;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (sentinel() && reason == RemovalReason.DISCARDED && level() instanceof ServerLevel level) {
            prisms(level).forEach(Entity::discard);
        }
        super.remove(reason);
    }

    @Override
    public void die(DamageSource source) {
        if (dead) return;
        super.die(source);
        if (!dead || !(level() instanceof ServerLevel level)) return;
        endSkill(0);
        Vec3 center = position().add(0, sentinel() ? 1.75 : 1.4, 0);
        ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.GUARD_SHARDS,
                center, center, sentinel() ? 4.8F : 2.6F, sentinel() ? 22 : 14, mage() ? 0xFFD88CFF : 0xFF7CEEFF);
        boolean credited = trialBound() && StarTrials.killed(level, entityData.get(CITY).orElseThrow(), slot(), getUUID());
        if (!sentinel()) return;
        prisms(level).forEach(Entity::discard);
        Vec3 floor = position().add(0, 0.3, 0);
        ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.GUARD_WAVE, floor, floor, 8.5F, 18, 0xCCFFD878);
        ModNetworking.broadcastCameraShake(level, position(), 0.72F, 16);
        if (credited && level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            spawnAtLocation(new ItemStack(Items.GOLDEN_APPLE, 2));
            spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 2 + random.nextInt(3)));
        }
    }

    public AABB prismRange() {
        return trialBound() ? new AABB(home()).inflate(10) : getBoundingBox().inflate(32);
    }

    public List<AstralPrismEntity> prisms(Level level) {
        return level.getEntitiesOfClass(AstralPrismEntity.class, prismRange(),
                p -> !p.isShattered() && p.ownedBy(getUUID()) && (level.isClientSide() || p.isTemporary()));
    }

    private void summon(ServerLevel level) {
        for (int i = 0; i < 2; i++) {
            Vec3 feet = relayAnchor(i);
            BlockPos anchor = BlockPos.containing(feet);
            if (!level.hasChunkAt(anchor)) continue;
            var prism = ModRegistries.ASTRAL_PRISM.get().create(level);
            if (prism == null) continue;
            prism.configure(anchor, 2 * i, getUUID());
            prism.setGuardianRelay(110);
            prism.setPos(feet);
            level.addFreshEntity(prism);
        }
        playSound(SoundEvents.BEACON_ACTIVATE, 1.15F, 1.55F);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel level)) return;
        if (trialBound() && !StarTrials.owns(level, entityData.get(CITY).orElseThrow(), slot(), getUUID())) {
            discard();
            return;
        }
        if (sentinel() && tickCount % 20 == 0 && getHealth() < getMaxHealth()) {
            int count = prisms(level).size();
            if (count > 0) heal(count * 1.5F);
        }
        BlockPos home = home();
        Vec3 spawn = Vec3.atBottomCenterOf(home);
        if (trialBound() && (Math.abs(getY() - home.getY()) > 5 || distanceToSqr(spawn) > 23 * 23)) {
            endSkill(18);
            getNavigation().stop();
            setTarget(null);
            if (level.hasChunkAt(home)) {
                setDeltaMovement(Vec3.ZERO);
                teleportTo(spawn.x, spawn.y, spawn.z);
                fallDistance = 0;
            }
            return;
        }
        if (skill() != NONE) {
            advance(level);
            return;
        }
        if (!(getTarget() instanceof Player target) || !validTarget(target)) {
            if (getTarget() != null) {
                setTarget(null);
                getNavigation().stop();
            }
            if (trialBound() && tickCount % 12 == 0 && distanceToSqr(spawn) > 2.25) {
                getNavigation().moveTo(spawn.x, spawn.y, spawn.z, 0.9);
            }
            return;
        }

        getLookControl().setLookAt(target, 35, 35);
        boolean seen = hasLineOfSight(target);
        double distance = flat(target.position().subtract(position())).length();
        if (seen && onGround() && tickCount >= decideAt) {
            GuardianSkill choice = choose(target, distance);
            if (choice != NONE && begin(choice, target, distance)) return;
            // In the archive both sidesteps can be blocked by bookcases. Keep attacking in place.
            if (choice == RIPOSTE && distance <= CUT.radius() && ready(CUT) && begin(CUT, target, distance)) return;
            decideAt = tickCount + 4;
        }
        pursue(target, distance, seen);
    }

    private boolean ready(GuardianSkill skill) {
        return skill.matches(slot()) && tickCount >= readyAt[skill.ordinal()];
    }

    private GuardianSkill choose(Player target, double distance) {
        double elevation = Math.abs(target.getY() - getY());
        if (sentinel()) {
            if (getHealth() <= getMaxHealth() * 0.72F && ready(RELAY) && prisms(level()).isEmpty()) return RELAY;
            if (distance <= 7 && ready(AEGIS) && (hurtTime > 0 || previous == BASH)) return AEGIS;
            if (distance <= QUAKE.radius() && elevation <= 1.25 && ready(QUAKE)
                    && (distance > BASH.radius() || previous != NONE)) return QUAKE;
            if (distance <= BASH.radius() && elevation <= 2.1 && ready(BASH)) return BASH;
            if (distance <= 21 && ready(LANCE)) return LANCE;
        } else if (mage()) {
            if (distance <= REPULSE.radius() && elevation <= 1.75 && ready(REPULSE)) return REPULSE;
            if (distance <= 19) {
                if (ready(NOVA) && (previous == REFRACT || !ready(REFRACT) || (previous == NONE && slot() == 9))) return NOVA;
                if (ready(REFRACT)) return REFRACT;
            }
        } else if (elevation <= 1.45) {
            if (distance >= 3.65 && distance <= 9 && ready(DASH)) return DASH;
            if (distance <= 3.05 && ready(RIPOSTE) && (previous == CUT || hurtTime > 0 || !ready(CUT))) return RIPOSTE;
            if (distance <= CUT.radius() && ready(CUT)) return CUT;
        }
        return NONE;
    }

    private void pursue(Player target, double distance, boolean seen) {
        if (tickCount % 6 != 0) return;
        if (!seen || distance > (mage() ? 14 : sentinel() ? 3.55 : 2.1)) {
            getNavigation().moveTo(target, sentinel() ? 0.97 : 1.08);
        } else if (mage()) {
            // Keep a shooting lane, drifting in opposite directions for the paired pool mages.
            Vec3 axis = flat(target.position().subtract(position())).normalize();
            double side = ((tickCount / 60 + slot()) & 1) == 0 ? 1 : -1;
            Vec3 lateral = new Vec3(-axis.z, 0, axis.x).scale(2 * side);
            Vec3 point = combat.reachable(distance < 7 ? lateral.subtract(axis.scale(2.5)) : lateral);
            getNavigation().moveTo(point.x, point.y, point.z, 0.84);
        } else {
            getNavigation().stop();
        }
    }

    private boolean begin(GuardianSkill action, Player target, double distance) {
        Vec3 bearing = flat(target.position().subtract(position())).normalize();
        if (bearing.lengthSqr() < 0.5) bearing = Vec3.directionFromRotation(0, getYRot());
        Vec3 mark = position();
        if (action == DASH) {
            mark = combat.reachable(bearing.scale(Math.min(9.25, distance + 1.15)));
            if (distanceToSqr(mark) < (distance - DASH.radius()) * (distance - DASH.radius())) return false;
        } else if (action == RIPOSTE) {
            Vec3 side = new Vec3(-bearing.z, 0, bearing.x).scale(random.nextBoolean() ? 1.25 : -1.25);
            mark = combat.reachable(side);
            if (distanceToSqr(mark) < 0.64) mark = combat.reachable(side.reverse());
            if (distanceToSqr(mark) < 0.64) return false;
            Vec3 toPlayer = flat(target.position().subtract(mark));
            if (toPlayer.lengthSqr() > 1.0e-4) bearing = toPlayer.normalize();
        } else if (action == NOVA) {
            mark = combat.ground(target.position());
        }

        lockedTarget = target;
        previous = action;
        readyAt[action.ordinal()] = tickCount + action.cooldown();
        // Keep free guards' ray and dash offsets stable on both sides while they move across blocks.
        if (!trialBound()) entityData.set(CAST_BASE, blockPosition());
        entityData.set(START, level().getGameTime());
        entityData.set(SKILL, action.ordinal());
        writePoint(ORIGIN, position());
        writePoint(MARK, mark);
        entityData.set(FORWARD, bearing.toVector3f());
        combat.lock(action, target.getBoundingBox().getCenter());
        holdFacing();
        SoundEvent windup = switch (action) {
            case BASH, QUAKE, AEGIS -> SoundEvents.ANVIL_LAND;
            case LANCE, RELAY, NOVA -> SoundEvents.BEACON_POWER_SELECT;
            default -> SoundEvents.AMETHYST_BLOCK_CHIME;
        };
        playSound(windup, 1.15F, sentinel() ? 0.86F : mage() ? 1.62F : 1.28F);
        return true;
    }

    private void holdFacing() {
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        setDeltaMovement(0, getDeltaMovement().y, 0);
        Vec3 direction = forward();
        float yaw = (float) Math.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        getLookControl().setLookAt(getX() + direction.x, getEyeY(), getZ() + direction.z);
    }

    private void advance(ServerLevel level) {
        GuardianSkill action = skill();
        int age = (int) skillAge(0);
        // A cancelled target must not transfer its wind-up to the next player. Always finish recovery.
        if (age >= action.duration()) {
            endSkill(sentinel() ? 9 : mage() ? 12 : 6);
            return;
        }
        if (age <= action.activeUntil() && (getTarget() != lockedTarget || !validTarget(lockedTarget))) {
            endSkill(15);
            return;
        }
        if (action == RIPOSTE && age > 0 && age <= 5) {
            stepToMark(6 - age);
        } else if (action == REPULSE && age > action.impact() && age <= action.impact() + 4) {
            combat.step(forward().scale(-0.55));
        }
        if (action == DASH && action.active(age)) {
            if (age == action.impact()) playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.1F, 1.5F);
            Vec3 before = position();
            stepToMark(action.activeUntil() - age + 1);
            holdFacing();
            combat.dash(level, before);
            return;
        }
        holdFacing();
        if (!action.active(age)) return;
        if (action == AEGIS) {
            if (age == action.impact()) playSound(SoundEvents.SHIELD_BLOCK, 1.15F, 0.8F);
        } else if (action == RELAY) {
            summon(level);
        } else if (action.rayCount() > 0) {
            playSound(SoundEvents.TRIDENT_THUNDER, 0.45F, sentinel() ? 1.4F : 1.85F);
            if (sentinel()) ModNetworking.broadcastCameraShake(level, position(), 0.35F, 8);
            combat.fire(level);
        } else {
            SoundEvent sound = switch (action) {
                case QUAKE -> SoundEvents.WARDEN_SONIC_BOOM;
                case BASH -> SoundEvents.IRON_GOLEM_ATTACK;
                case NOVA -> SoundEvents.AMETHYST_CLUSTER_BREAK;
                case REPULSE -> SoundEvents.AMETHYST_BLOCK_RESONATE;
                default -> SoundEvents.PLAYER_ATTACK_SWEEP;
            };
            playSound(sound, 1.15F, sentinel() ? 0.93F : 1.24F);
            if (action == QUAKE) ModNetworking.broadcastCameraShake(level, position(), 0.55F, 12);
            combat.area(level);
        }
    }

    private void stepToMark(int remainingSteps) {
        Vec3 step = flat(mark().subtract(position())).scale(1.0 / remainingSteps);
        Vec3 expected = position().add(step);
        combat.step(step);
        if (distanceToSqr(expected) > 1.0e-5) writePoint(MARK, position());
    }

    private void endSkill(int pause) {
        lockedTarget = null;
        entityData.set(SKILL, NONE.ordinal());
        decideAt = tickCount + pause;
    }

    private static final RawAnimation AMBIENT = RawAnimation.begin().thenLoop("ambient");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");
    private static final RawAnimation[] ACTIONS = Arrays.stream(SKILLS)
            .map(skill -> skill == NONE ? IDLE : RawAnimation.begin().thenPlayAndHold(skill.clip()))
            .toArray(RawAnimation[]::new);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "ambient", 0,
                state -> isAlive() ? state.setAndContinue(AMBIENT) : PlayState.STOP));
        controllers.add(new ActionController(this));
    }

    /** Blend into the first pose, then sample the same server clock as the telegraph, even after culling. */
    private static final class ActionController extends AnimationController<StarGuardian> {
        private float partial;

        ActionController(StarGuardian guardian) {
            super(guardian, "main", 2, state -> {
                if (!guardian.isAlive()) return state.setAndContinue(DEATH);
                GuardianSkill skill = guardian.skill();
                if (skill != NONE) return state.setAndContinue(ACTIONS[skill.ordinal()]);
                return state.setAndContinue(state.isMoving() ? WALK : IDLE);
            });
        }

        @Override
        public void process(CoreGeoModel<StarGuardian> model, AnimationState<StarGuardian> state,
                            Map<String, CoreGeoBone> bones, Map<String, BoneSnapshot> snapshots,
                            double tick, boolean crashIfBoneMissing) {
            partial = state.getPartialTick();
            super.process(model, state, bones, snapshots, tick, crashIfBoneMissing);
        }

        @Override
        protected double adjustTick(double tick) {
            double local = super.adjustTick(tick);
            GuardianSkill skill = animatable.skill();
            if (getAnimationState() != State.RUNNING || skill == NONE || getCurrentRawAnimation() != ACTIONS[skill.ordinal()]) {
                return local;
            }
            // The two-tick transition has already consumed the first two ticks of the tell.
            // Ease back onto the unmodified timeline by tick six, before the earliest active frame (8).
            double age = animatable.skillAge(partial);
            return age < 6 ? Math.max(0, (age - 2) * 1.5) : Math.min(age, skill.duration() - 1.0e-4);
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }
}
