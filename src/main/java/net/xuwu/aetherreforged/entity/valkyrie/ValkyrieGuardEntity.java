package net.xuwu.aetherreforged.entity.valkyrie;

import net.xuwu.aetherreforged.combat.BossTargets;
import net.minecraft.world.entity.LivingEntity;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.item.AetherItems;
import net.minecraft.core.Direction;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ValkyrieGuardEntity extends Monster implements GeoEntity {
    public static final int ARENA_GUARD_COUNT = 6;
    private static final int LEAP_TICKS = 22;
    private static final float MELEE_REACH = 3.0F;
    private static final float SKYBOLT_RADIUS = 1.8F;
    private static final float SLAM_RADIUS = 4.5F;
    private static final float DIVE_RADIUS = 3.0F;
    private static final String NAME_KEY = "entity.aether_reforged.valkyrie_guard.";
    private static final String ARCHETYPE_TAG = "GuardArchetype";
    public enum Stance {
        ACTIVE, PERCHED, LEAPING
    }

    // Stable wire IDs in the existing Valkyrie telegraph payload. 0–2 belong to the Queen.
    public enum GuardEffect {
        TWIN_CUT(10), TWIN_RISE(11), WING_FAN(12), WIND_BURST(13), SKY_RUNE(14),
        SKY_STRIKE(15), COUNTER(16), SLAM(17), FLANK(18), LANDING(19),
        WARNING(20), GOLD_BITS(21), WHITE_BITS(22);

        private final int id;

        GuardEffect(int id) {
            this.id = id;
        }

        public static @Nullable GuardEffect byId(int id) {
            for (GuardEffect effect : values()) {
                if (effect.id == id) return effect;
            }
            return null;
        }

        void send(ServerLevel level, Vec3 origin, Vec3 direction, float radius, int ticks) {
            ModNetworking.broadcastValkyrieSlash(level, origin, direction, radius, ticks, this.id);
        }
    }

    // These IDs are saved in NBT and match the throne room's pillar order.
    public enum GuardArchetype {
        VANGUARD_LANCER("vanguard_lancer", Attack.SPEAR_LUNGE, Attack.TWIN_PIERCE),
        GALE_PLUME("gale_plume", Attack.WING_WIND_SLASH, Attack.GALE_BACKSTEP),
        STORM_HERALD("storm_herald", Attack.SKYBOLT_MARK, Attack.RADIANT_ORBS),
        AEGIS_WARDEN("aegis_warden", Attack.AEGIS_BRACE, Attack.HALBERD_SLAM),
        MIRAGE_BLADE("mirage_blade", Attack.FLANK_BLINK_SLASH, Attack.WHIRLWIND_SPIN),
        DAWNBRINGER("dawnbringer", Attack.HEAVEN_JAVELIN, Attack.DAWN_DIVE);

        private static final GuardArchetype[] BY_ID = values();
        private final String translationKey;
        private final Attack skillA;
        private final Attack skillB;

        GuardArchetype(String name, Attack skillA, Attack skillB) {
            this.translationKey = NAME_KEY + name;
            this.skillA = skillA;
            this.skillB = skillB;
        }

        public int id() {
            return this.ordinal();
        }

        public static GuardArchetype byId(int id) {
            return BY_ID[Mth.clamp(id, 0, BY_ID.length - 1)];
        }

        public String translationKey() {
            return this.translationKey;
        }

        public Attack skillA() {
            return this.skillA;
        }

        public Attack skillB() {
            return this.skillB;
        }
    }

    public enum Attack {
        NONE(0, 0, "idle", ""),
        MELEE(20, MELEE_REACH, "melee_attack", "melee"),
        SPEAR_LUNGE(27, 7.2, "skill_spear_lunge", "spear_lunge"),
        TWIN_PIERCE(30, 3.6, "skill_twin_pierce", "twin_pierce"),
        WING_WIND_SLASH(27, 12.0, "skill_wing_wind_slash", "wing_wind_slash"),
        GALE_BACKSTEP(28, 3.5, "skill_gale_backstep", "gale_backstep"),
        SKYBOLT_MARK(28, 12.0, "skill_cast_bolt", "skybolt_mark"),
        RADIANT_ORBS(27, 12.0, "skill_radiant_orbs", "radiant_orbs"),
        AEGIS_BRACE(29, 4.0, "skill_aegis_guard", "aegis_brace"),
        HALBERD_SLAM(30, SLAM_RADIUS, "skill_ground_slam", "halberd_slam"),
        FLANK_BLINK_SLASH(27, 8.0, "skill_flank_blink_slash", "flank_blink_slash"),
        WHIRLWIND_SPIN(28, 5.5, "skill_whirlwind", "whirlwind_spin"),
        HEAVEN_JAVELIN(26, 14.0, "skill_javelin", "heaven_javelin"),
        DAWN_DIVE(33, 8.0, "skill_dawn_dive", "dawn_dive");

        private static final Attack[] BY_ID = values();
        private final int duration;
        private final double maxRange;
        private final String animationName;
        private final String translationKey;
        private final RawAnimation animation;

        Attack(int duration, double maxRange, String animation, String name) {
            this.duration = duration;
            this.maxRange = maxRange;
            this.animationName = animation;
            this.translationKey = NAME_KEY + "skill." + name;
            this.animation = RawAnimation.begin().thenPlayAndHold(animation);
        }

        private boolean inRange(double distance) {
            return distance <= this.maxRange;
        }

        public String animationName() {
            return this.animationName;
        }

        public int durationTicks() {
            return this.duration;
        }

        public String translationKey() {
            return this.translationKey;
        }
    }

    private static final EntityDataAccessor<Integer> DATA_STANCE =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_ATTACK_START =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> DATA_ATTACK_YAW =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> DATA_BLINK =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> DATA_ARCHETYPE =
            SynchedEntityData.defineId(ValkyrieGuardEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation PERCH_ANIMATION = RawAnimation.begin().thenLoop("perch_idle");
    private static final RawAnimation LEAP_ANIMATION = RawAnimation.begin().thenPlayAndHold("leap_down");
    private static final RawAnimation WALK_ANIMATION = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation IDLE_ANIMATION = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation DEATH_ANIMATION = RawAnimation.begin().thenPlayAndHold("death");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final Set<UUID> attackHits = new HashSet<>();
    @Nullable
    private UUID queenId;
    private int guardSlot = -1;
    private Vec3 perch = Vec3.ZERO;
    private Vec3 arenaCenter = Vec3.ZERO;
    private Vec3 landing = Vec3.ZERO;
    private int leapTick;
    private int attackTick;
    private int recovery;
    private int skillCooldown;
    private boolean secondSkillNext;
    private boolean braceCountered;
    private Vec3 attackDirection = Vec3.ZERO;
    private Vec3 lockedAim = Vec3.ZERO;
    private Vec3 lockedFeet = Vec3.ZERO;
    private Vec3 lockedGround = Vec3.ZERO;
    private Vec3 attackStart = Vec3.ZERO;

    public ValkyrieGuardEntity(EntityType<? extends ValkyrieGuardEntity> type, Level level) {
        super(type, level);
        if (!level.isClientSide()) {
            this.setArchetype(GuardArchetype.byId(this.random.nextInt(GuardArchetype.BY_ID.length)));
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 42.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.29)
                .add(Attributes.FOLLOW_RANGE, 25.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_STANCE, Stance.ACTIVE.ordinal());
        this.entityData.define(DATA_ATTACK, Attack.NONE.ordinal());
        this.entityData.define(DATA_ATTACK_START, 0L);
        this.entityData.define(DATA_ATTACK_YAW, 0.0F);
        this.entityData.define(DATA_BLINK, new CompoundTag());
        this.entityData.define(DATA_ARCHETYPE, GuardArchetype.VANGUARD_LANCER.id());
    }

    public void setArchetype(GuardArchetype archetype) {
        this.entityData.set(DATA_ARCHETYPE, archetype.id());
    }

    public GuardArchetype getArchetype() {
        return GuardArchetype.byId(this.entityData.get(DATA_ARCHETYPE));
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable(this.getArchetype().translationKey());
    }

    public void assignPerch(UUID queen, int slot, Vec3 perch, Vec3 center, Vec3 landing) {
        this.queenId = queen;
        this.guardSlot = slot;
        this.perch = perch;
        this.arenaCenter = center;
        this.landing = landing;
        this.setPersistenceRequired();
        this.returnToPerch();
    }

    public boolean isGuardOf(UUID queen) {
        return queen.equals(this.queenId);
    }

    public int guardPair() {
        return this.guardSlot / 2;
    }

    public void callDown(LivingEntity challenger) {
        if (!this.isAlive() || this.stance() != Stance.PERCHED) return;
        if (!BossTargets.hasMobTarget(this)) this.setTarget(challenger);
        this.entityData.set(DATA_STANCE, Stance.LEAPING.ordinal());
        this.leapTick = 0;
        this.face(this.landing);
        this.playSound(SoundEvents.PHANTOM_FLAP, 1.35F, 1.12F);
        if (this.level() instanceof ServerLevel level) {
            featherBurst(level, 18);
        }
    }

    public void returnToPerch() {
        this.setTarget(null);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(DATA_ATTACK, Attack.NONE.ordinal());
        this.entityData.set(DATA_STANCE, Stance.PERCHED.ordinal());
        this.setNoGravity(true);
        this.moveTo(this.perch.x, this.perch.y, this.perch.z, yawTowards(this.perch, this.arenaCenter), 0.0F);
        this.face(this.arenaCenter);
        this.leapTick = 0;
        this.recovery = 0;
        this.skillCooldown = 0;
        this.secondSkillNext = false;
    }

    private Stance stance() {
        return Stance.values()[this.entityData.get(DATA_STANCE)];
    }

    public Attack attack() {
        return Attack.BY_ID[this.entityData.get(DATA_ATTACK)];
    }

    public float attackAge(float partialTick) {
        long elapsed = this.level().getGameTime() - this.entityData.get(DATA_ATTACK_START);
        return Mth.clamp(elapsed + partialTick, 0.0F, this.attack().duration);
    }

    public float attackYaw() {
        return this.entityData.get(DATA_ATTACK_YAW);
    }

    public record Blink(Vec3 from, Vec3 to, float fromYaw) {}

    public @Nullable Blink blink() {
        if (this.attack() != Attack.FLANK_BLINK_SLASH) return null;
        CompoundTag data = this.entityData.get(DATA_BLINK);
        if (data.isEmpty()) return null;
        return new Blink(readVector(data, "From"), readVector(data, "To"), data.getFloat("Yaw"));
    }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide() && this.isAlive() && this.stance() == Stance.PERCHED) {
            return;
        }
        super.aiStep();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
            return;
        }
        switch (this.stance()) {
            case PERCHED -> {
                if (this.getTarget() != null && hasAssignedOpponent(level)) {
                    this.callDown(getTarget());
                    return;
                }
                if (this.position().distanceToSqr(this.perch) > 1.0E-4) {
                    this.setPos(this.perch.x, this.perch.y, this.perch.z);
                }
                if (this.getDeltaMovement().lengthSqr() > 0.0) {
                    this.setDeltaMovement(Vec3.ZERO);
                }
                if (this.tickCount <= 2) {
                    this.face(this.arenaCenter);
                }
            }
            case LEAPING -> this.tickLeap(level);
            case ACTIVE -> this.tickCombat(level);
        }
    }

    private void tickLeap(ServerLevel level) {
        this.leapTick++;
        double progress = this.leapTick / (double) LEAP_TICKS;
        double travel = Mth.smoothstep(progress);
        Vec3 floor = floorLanding(level);
        Vec3 desired = this.perch.lerp(floor, travel).add(0.0, Math.sin(progress * Math.PI) * 2.35, 0.0);
        this.setDeltaMovement(Vec3.ZERO);
        this.move(MoverType.SELF, desired.subtract(this.position()));
        if (this.leapTick % 4 == 0) {
            featherBurst(level, 3);
        }
        if (this.leapTick >= LEAP_TICKS) {
            this.entityData.set(DATA_STANCE, Stance.ACTIVE.ordinal());
            this.setNoGravity(false);
            this.recovery = 7 + 8 * (this.guardSlot & 1);
            this.playSound(SoundEvents.ARMOR_EQUIP_IRON, 1.2F, 0.85F);
            featherBurst(level, 10);
        }
    }

    private Vec3 floorLanding(ServerLevel level) {
        var hit = level.clip(new ClipContext(this.landing.add(0.0, 3.0, 0.0), this.landing.add(0.0, -3.0, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : this.landing;
    }

    private void tickCombat(ServerLevel level) {
        var queen = this.arenaQueen(level);
        AABB bounds = this.combatBounds(queen);
        if (this.queenId != null && (queen == null
                || !queen.isGauntletPairEngaged(this.guardPair()) && !hasAssignedOpponent(level))) {
            this.returnToPerch();
            return;
        }
        if (!bounds.contains(this.position())) {
            var landing = floorLanding(level);
                this.moveTo(landing.x, landing.y, landing.z, this.getYRot(), 0.0F);
        }
        if (this.skillCooldown > 0) {
            this.skillCooldown--;
        }
        if (this.attack() != Attack.NONE) {
            this.tickAttack(level, bounds);
            return;
        }
        if (this.recovery > 0) {
            this.recovery--;
        }
        LivingEntity victim = queen == null && BossTargets.hasMobTarget(this)
                ? getTarget() : BossTargets.acquire(this, bounds);
        if (victim == null) {
            this.getNavigation().stop();
            return;
        }

        double distance = this.distanceTo(victim);
        if (this.recovery == 0 && this.getSensing().hasLineOfSight(victim)) {
            Attack next = this.chooseAttack(distance);
            if (next != Attack.NONE) {
                this.beginAttack(level, next, victim);
                return;
            }
        }
        if (distance > 2.2) {
            this.getNavigation().moveTo(victim, 1.05);
            this.getLookControl().setLookAt(victim, 24.0F, 20.0F);
        } else {
            this.getNavigation().stop();
            this.face(victim.position());
        }
    }

    @Nullable
    private RemasteredValkyrieQueenEntity arenaQueen(ServerLevel level) {
        return this.queenId != null && level.getEntity(this.queenId) instanceof RemasteredValkyrieQueenEntity queen ? queen : null;
    }

    private AABB combatBounds(@Nullable RemasteredValkyrieQueenEntity queen) {
        return queen == null ? this.getBoundingBox().inflate(22.0, 10.0, 22.0) : queen.getArenaBounds();
    }

    private Attack chooseAttack(double distance) {
        if (this.skillCooldown == 0 && this.onGround()) {
            GuardArchetype archetype = this.getArchetype();
            Attack preferred = this.secondSkillNext ? archetype.skillB() : archetype.skillA();
            Attack other = this.secondSkillNext ? archetype.skillA() : archetype.skillB();
            if (preferred.inRange(distance)) {
                return preferred;
            }
            if (other.inRange(distance)) {
                return other;
            }
        }
        return Attack.MELEE.inRange(distance) ? Attack.MELEE : Attack.NONE;
    }

    private boolean hasAssignedOpponent(ServerLevel level) {
        return BossTargets.hasMobTarget(this) && canFight(getTarget(), combatBounds(arenaQueen(level)));
    }

    private boolean canFight(LivingEntity target, AABB bounds) {
        return BossTargets.canHit(this, target) && bounds.intersects(target.getBoundingBox());
    }

    private void beginAttack(ServerLevel level, Attack attack, LivingEntity target) {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        this.face(target.position());
        this.attackDirection = Vec3.directionFromRotation(0.0F, this.getYRot());
        this.lockedAim = target.getBoundingBox().getCenter();
        this.lockedFeet = target.position();
        this.attackStart = this.position();
        this.attackTick = 0;
        this.attackHits.clear();
        this.braceCountered = false;
        this.entityData.set(DATA_ATTACK_START, level.getGameTime());
        this.entityData.set(DATA_ATTACK_YAW, this.getYRot());
        if (attack == Attack.FLANK_BLINK_SLASH) this.entityData.set(DATA_BLINK, new CompoundTag());
        this.entityData.set(DATA_ATTACK, attack.ordinal());
        if (attack != Attack.MELEE) {
            this.secondSkillNext = attack == this.getArchetype().skillA();
            this.skillCooldown = attack.duration + 31 + this.random.nextInt(13);
        }
        switch (attack) {
            case SKYBOLT_MARK -> {
                this.lockedGround = this.surfaceBelowTarget(level);
                GuardEffect.SKY_RUNE.send(level, this.lockedGround, this.attackDirection, SKYBOLT_RADIUS, 16);
                this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.50F);
            }
            case DAWN_DIVE -> {
                this.lockedGround = this.surfaceBelowTarget(level);
                GuardEffect.WARNING.send(level, this.lockedGround, this.attackDirection, DIVE_RADIUS, 22);
                this.playSound(SoundEvents.PHANTOM_FLAP, 1.0F, 1.10F);
            }
            case HALBERD_SLAM -> {
                GuardEffect.WARNING.send(level, this.attackStart, this.attackDirection, SLAM_RADIUS, 18);
                this.playSound(SoundEvents.TRIDENT_RETURN, 0.9F, 0.90F);
            }
            case WING_WIND_SLASH, GALE_BACKSTEP -> this.playSound(SoundEvents.PHANTOM_FLAP, 0.9F, 1.30F);
            case MELEE -> this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.65F, 1.15F);
            default -> this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.85F, 1.25F);
        }
    }

    private void tickAttack(ServerLevel level, AABB bounds) {
        Attack attack = this.attack();
        int tick = ++this.attackTick;
        this.getNavigation().stop();
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        this.face(this.position().add(this.attackDirection));
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        switch (attack) {
            case MELEE -> {
                if (tick == 8) {
                    this.thrust(level, bounds, this.position(), MELEE_REACH, 0.50, 0.0, damage, 0.0);
                    this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.35F);
                    sparkle(level, this.weaponTip(), GuardEffect.WHITE_BITS, 9);
                }
            }
            case SPEAR_LUNGE -> this.tickSpearLunge(level, bounds, tick, damage);
            case TWIN_PIERCE -> this.tickTwinPierce(level, bounds, tick, damage);
            case WING_WIND_SLASH -> {
                if (tick < 14 && tick % 3 == 0) {
                    this.featherBurst(level, 3);
                } else if (tick == 14) {
                    this.fireWingFan(level, damage);
                }
            }
            case GALE_BACKSTEP -> this.tickGaleBackstep(level, bounds, tick, damage);
            case SKYBOLT_MARK -> this.tickSkybolt(level, bounds, tick, damage);
            case RADIANT_ORBS -> this.tickRadiantOrbs(level, bounds, tick, damage);
            case AEGIS_BRACE -> { } // Reactive. The counter originates in hurt().
            case HALBERD_SLAM -> this.tickHalberdSlam(level, bounds, tick, damage);
            case FLANK_BLINK_SLASH -> this.tickFlankBlink(level, bounds, tick, damage);
            case WHIRLWIND_SPIN -> this.tickWhirlwind(level, bounds, tick, damage);
            case HEAVEN_JAVELIN -> this.tickJavelin(level, tick, damage);
            case DAWN_DIVE -> this.tickDawnDive(level, bounds, tick, damage);
            case NONE -> { }
        }
        if (tick >= attack.duration) {
            this.entityData.set(DATA_ATTACK, Attack.NONE.ordinal());
            this.recovery = 12 + this.random.nextInt(8);
        }
    }

    private void tickSpearLunge(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick >= 12 && tick <= 16) {
            if (tick == 12) {
                this.playSound(SoundEvents.TRIDENT_THROW, 1.05F, 1.35F);
            }
            Vec3 start = this.position();
            this.moveWithin(bounds, this.attackDirection.scale(1.2));
            double reach = this.position().subtract(start).length() + 1.25;
            this.thrust(level, bounds, start, reach, 0.28, 0.0, damage + 1.5F, 0.0);
        }
    }

    private void tickTwinPierce(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick == 8 || tick == 19) {
            boolean rising = tick == 19;
            this.attackHits.clear();
            this.moveWithin(bounds, this.attackDirection.scale(rising ? 0.32 : 0.48));
            this.thrust(level, bounds, this.position(), 3.1, 0.36, rising ? 0.5 : 0.0,
                    damage * (rising ? 0.72F : 0.58F), rising ? 0.34 : 0.0);
            (rising ? GuardEffect.TWIN_RISE : GuardEffect.TWIN_CUT)
                    .send(level, this.position(), this.attackDirection, 3.1F, 7);
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, rising ? 1.6F : 1.3F);
        }
    }

    private void tickGaleBackstep(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick == 10) {
            this.attackStart = this.position();
            GuardEffect.WIND_BURST.send(level, this.attackStart, this.attackDirection, 3.5F, 8);
            this.hitArea(level, bounds, this.attackStart, 3.5, 1.4, -1.0, damage * 0.35F, 0.95, 0.08);
            this.featherBurst(level, 15);
            this.playSound(SoundEvents.PHANTOM_FLAP, 1.1F, 0.9F);
        }
        if (tick >= 10 && tick <= 20) {
            double height = Math.sin((tick - 10) * Math.PI / 10.0) * 1.05;
            this.moveWithin(bounds, this.attackDirection.scale(-4.0 / 11.0).add(0, this.attackStart.y + height - this.getY(), 0));
        }
        if (tick == 13) {
            Vec3 origin = this.projectileOrigin();
            this.fireFeather(level, origin, this.lockedAim.subtract(origin).normalize(), damage * 0.68F);
        }
    }

    private void tickSkybolt(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick == 16) {
            Vec3 ground = this.lockedGround;
            Vec3 overhead = this.clip(level, ground.add(0, 0.1, 0), ground.add(0, 9, 0));
            GuardEffect.SKY_STRIKE.send(level, ground, overhead, SKYBOLT_RADIUS, 7);
            GuardEffect.WHITE_BITS.send(level, ground.add(0, .25, 0), Vec3.ZERO, .88F, 7);
            level.playSound(null, ground.x, ground.y, ground.z, SoundEvents.LIGHTNING_BOLT_IMPACT, this.getSoundSource(), 1.0F, 1.25F);
            this.hitArea(level, bounds, ground, SKYBOLT_RADIUS, 2.3, -1.0, damage + 1.0F, 0.0, 0.0);
        }
    }

    private void tickRadiantOrbs(ServerLevel level, AABB bounds, int tick, float damage) {
        LivingEntity victim = getTarget();
        if (tick == 15 && canFight(victim, bounds)) {
            Vec3 lateral = new Vec3(-this.attackDirection.z, 0, this.attackDirection.x);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 offset = lateral.scale(side);
                Direction direction = Direction.getNearest(offset.x, 0.0, offset.z);
                var orb = new ValkyrieThunderOrbEntity(level, this, victim, damage * 0.75F, direction);
                Vec3 origin = this.clip(level, this.position().add(0, 1.65, 0), this.projectileOrigin().add(offset.scale(0.55)).add(0, 0.2, 0));
                orb.setPos(origin);
                level.addFreshEntity(orb);
            }
            this.playSound(SoundEvents.TRIDENT_THUNDER, 0.65F, 1.45F);
        }
    }

    private void tickHalberdSlam(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick >= 8 && tick <= 18) {
            double height = Math.sin((tick - 8) * Math.PI / 10.0) * 0.9;
            this.moveWithin(bounds, new Vec3(0, this.attackStart.y + height - this.getY(), 0));
        }
        if (tick == 18) {
            this.groundImpact(level, bounds, SLAM_RADIUS, damage + 1.0F, 0.45, 0.23);
        }
    }

    private void tickFlankBlink(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick == 5) {
            this.blinkToFlank(level, bounds);
        } else if (tick > 5 && tick < 15 && tick % 2 == 0) {
            sparkle(level, this.weaponTip(), GuardEffect.WHITE_BITS, 4);
        } else if (tick == 15) {
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.05F, 1.4F);
            GuardEffect.FLANK.send(level, this.position(), this.attackDirection, 3.85F, 9);
            this.hitArea(level, bounds, this.position(), 3.85, 1.45, 0.42, damage + 1.0F, 0.25, 0);
        }
    }

    private void blinkToFlank(ServerLevel level, AABB bounds) {
        Vec3 side = new Vec3(-this.attackDirection.z, 0, this.attackDirection.x).scale(this.random.nextBoolean() ? 3.45 : -3.45);
        sparkle(level, this.position().add(0, 1, 0), GuardEffect.GOLD_BITS, 14);
        for (int attempt = 0; attempt < 2; attempt++, side = side.reverse()) {
            Vec3 spot = this.findSurface(level, this.lockedFeet.add(side).add(0, 0.8, 0), 2.25);
            if (spot != null && bounds.contains(spot) && level.noCollision(this, this.getBoundingBox().move(spot.subtract(this.position())))
                    && this.clip(level, spot.add(0, 1, 0), this.lockedAim).equals(this.lockedAim)) {
                CompoundTag blink = new CompoundTag();
                putVector(blink, "From", this.position());
                putVector(blink, "To", spot);
                blink.putFloat("Yaw", this.getYRot());
                this.entityData.set(DATA_BLINK, blink);
                this.teleportTo(spot.x, spot.y, spot.z);
                this.face(this.lockedAim);
                this.entityData.set(DATA_ATTACK_YAW, this.getYRot());
                this.attackDirection = Vec3.directionFromRotation(0.0F, this.getYRot());
                break;
            }
        }
        sparkle(level, this.weaponTip(), GuardEffect.WHITE_BITS, 14);
        this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.7F, 1.5F);
    }

    private void tickWhirlwind(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick < 10 && tick % 3 == 0) {
            sparkle(level, this.weaponTip(), GuardEffect.GOLD_BITS, 3);
        } else if (tick >= 10 && tick <= 19) {
            if (tick == 10) {
                this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.88F);
            }
            this.moveWithin(bounds, this.attackDirection.scale(0.30));
            this.hitArea(level, bounds, this.position(), 2.65, 1.35, -1.0, damage + 0.5F, 0.3, 0.0);
        }
    }

    private void tickJavelin(ServerLevel level, int tick, float damage) {
        if (tick == 14) {
            Vec3 origin = this.position().add(0, 1.7, 0);
            Vec3 velocity = this.lockedAim.subtract(origin).normalize().scale(1.7);
            level.addFreshEntity(ValkyrieHeavenSpearEntity.thrown(level, this, origin, velocity, damage + 1.0F));
            this.playSound(SoundEvents.TRIDENT_THROW, 1.1F, 1.17F);
        }
    }

    private void tickDawnDive(ServerLevel level, AABB bounds, int tick, float damage) {
        if (tick >= 5 && tick <= 13) {
            double height = 4.0 * Mth.smoothstep((tick - 4) / 9.0);
            this.moveWithin(bounds, new Vec3(0, this.attackStart.y + height - this.getY(), 0));
            this.featherBurst(level, 2);
            if (tick == 13) {
                this.attackStart = this.position();
            }
        } else if (tick >= 14 && tick <= 22) {
            double progress = (tick - 13) / 9.0;
            Vec3 horizontal = this.lockedGround.subtract(this.attackStart).multiply(1, 0, 1).scale(1.0 / 9.0);
            double y = Mth.lerp(progress * progress, this.attackStart.y, this.lockedGround.y);
            this.moveWithin(bounds, horizontal.add(0, y - this.getY(), 0));
            sparkle(level, this.position().add(0, 1.15, 0), GuardEffect.WHITE_BITS, 6);
            if (tick == 22 && this.position().distanceToSqr(this.lockedGround) < 0.81) {
                this.groundImpact(level, bounds, DIVE_RADIUS, damage + 2.0F, 0.5, 0.18);
            }
        }
    }

    private void fireWingFan(ServerLevel level, float damage) {
        GuardEffect.WING_FAN.send(level, this.position(), this.attackDirection, 2.55F, 10);
        Vec3 origin = this.projectileOrigin();
        Vec3 aim = this.lockedAim.subtract(origin).normalize();
        for (int blade = -1; blade <= 1; blade++) {
            this.fireFeather(level, origin, aim.yRot(blade * 0.16F), damage * 0.72F);
        }
        this.playSound(SoundEvents.PHANTOM_FLAP, 1.3F, 0.96F);
        this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.6F);
        this.featherBurst(level, 15);
    }

    private Vec3 projectileOrigin() {
        Vec3 center = this.position().add(0.0, 1.28, 0.0);
        return this.clip(this.level(), center, center.add(this.attackDirection.scale(0.55)));
    }

    private void fireFeather(ServerLevel level, Vec3 origin, Vec3 direction, float damage) {
        level.addFreshEntity(new ValkyrieFeatherBladeEntity(level, this, origin, direction.scale(0.95), damage));
    }

    private Vec3 weaponTip() {
        return this.position().add(0, 1.15, 0).add(this.attackDirection.scale(1.28));
    }

    private void moveWithin(AABB bounds, Vec3 step) {
        if (bounds.contains(this.position().add(step))) {
            this.setDeltaMovement(Vec3.ZERO);
            this.move(MoverType.SELF, step);
        }
    }

    private Vec3 surfaceBelowTarget(ServerLevel level) {
        Vec3 floor = this.findSurface(level, this.lockedFeet, 5.0);
        return floor != null ? floor : this.lockedFeet;
    }

    @Nullable
    private Vec3 findSurface(ServerLevel level, Vec3 point, double depth) {
        var hit = level.clip(new ClipContext(point.add(0, 0.1, 0), point.add(0, -depth, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null;
    }

    private Vec3 clip(Level level, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
    }

    private void thrust(ServerLevel level, AABB bounds, Vec3 start, double reach, double width,
                        double rise, float damage, double lift) {
        Vec3 from = start.add(0, 1.0, 0);
        Vec3 end = this.clip(level, from, from.add(this.attackDirection.scale(reach)).add(0, rise, 0));
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(width + 0.5),
                candidate -> canFight(candidate, bounds))) {
            AABB hitbox = victim.getBoundingBox().inflate(width);
            if (hitbox.contains(from) || hitbox.clip(from, end).isPresent()) {
                this.impactVictim(victim, start, damage, 0, lift);
            }
        }
    }

    private void hitArea(ServerLevel level, AABB bounds, Vec3 center, double radius, double height,
                         double minDot, float damage, double push, double lift) {
        Vec3 traceStart = center.add(0, 0.55, 0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, height, radius),
                candidate -> canFight(candidate, bounds))) {
            Vec3 delta = victim.position().subtract(center);
            Vec3 horizontal = delta.multiply(1.0, 0.0, 1.0);
            Vec3 traceEnd = victim.getBoundingBox().getCenter();
            if (Math.abs(delta.y) <= height && horizontal.lengthSqr() <= radius * radius
                    && (minDot <= -1.0 || horizontal.normalize().dot(this.attackDirection) >= minDot)
                    && this.clip(level, traceStart, traceEnd).equals(traceEnd)) {
                this.impactVictim(victim, center, damage, push, lift);
            }
        }
    }

    private void impactVictim(LivingEntity victim, Vec3 center, float damage, double push, double lift) {
        if (this.attackHits.add(victim.getUUID()) && (damage == 0 || victim.hurt(this.damageSources().mobAttack(this), damage))) {
            if (push > 0) {
                victim.knockback(push, center.x - victim.getX(), center.z - victim.getZ());
            }
            if (lift > 0) {
                victim.push(0, lift, 0);
            }
            if (push > 0 || lift > 0) {
                victim.hurtMarked = true;
            }
        }
    }

    private void groundImpact(ServerLevel level, AABB bounds, float radius, float damage, double push, double lift) {
        Vec3 floor = this.findSurface(level, this.position(), 0.75);
        if (floor == null || !bounds.contains(floor)) {
            return;
        }
        (this.attack() == Attack.HALBERD_SLAM ? GuardEffect.SLAM : GuardEffect.LANDING)
                .send(level, floor, this.attackDirection, radius, 10);
        sparkle(level, floor.add(0, 0.35, 0), GuardEffect.WHITE_BITS, 22);
        this.playSound(SoundEvents.TRIDENT_HIT_GROUND, 1.15F, 0.90F);
        this.hitArea(level, bounds, floor, radius, 1.15, -1.0, damage, push, lift);
    }

    private void featherBurst(ServerLevel level, int count) {
        sparkle(level, this.position().add(0, 1.1, 0), GuardEffect.GOLD_BITS, count);
    }

    private static void sparkle(ServerLevel level, Vec3 point, GuardEffect effect, int count) {
        effect.send(level, point, Vec3.ZERO, Math.min(.90F, .16F + count * .04F), 7);
    }

    private void face(Vec3 toward) {
        float yaw = yawTowards(this.position(), toward);
        this.setYRot(yaw);
        this.yHeadRot = yaw;
        this.yBodyRot = yaw;
    }

    private static float yawTowards(Vec3 from, Vec3 toward) {
        return (float) Math.toDegrees(Mth.atan2(toward.z - from.z, toward.x - from.x)) - 90.0F;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source)
                || this.stance() == Stance.PERCHED && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean hurt(DamageSource source, float damage) {
        if (!(this.level() instanceof ServerLevel level) || this.attack() != Attack.AEGIS_BRACE
                || this.attackTick < 4 || this.attackTick > 22 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, damage);
        }
        Vec3 origin = source.getSourcePosition();
        if (origin == null || origin.subtract(this.position()).multiply(1, 0, 1).normalize().dot(this.attackDirection) < 0.50) {
            return super.hurt(source, damage);
        }
        boolean damaged = super.hurt(source, damage * 0.45F);
        if (damaged && this.isAlive() && !this.braceCountered) {
            this.braceCountered = true;
            AABB bounds = this.combatBounds(this.arenaQueen(level));
            this.hitArea(level, bounds, this.position(), 3.8, 1.5, 0.50, 0.0F, 1.10, 0.07);
            GuardEffect.COUNTER.send(level, this.position(), this.attackDirection, 3.8F, 8);
            this.playSound(SoundEvents.SHIELD_BLOCK, 1.05F, 1.25F);
        }
        return damaged;
    }

    @Override
    public boolean isPushable() {
        return this.stance() == Stance.ACTIVE && super.isPushable();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return this.queenId == null;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    boolean hasLiveCombatProjectiles(ServerLevel level) {
        if (!this.isAlive() || this.stance() != Stance.ACTIVE) {
            return false;
        }
        var queen = this.arenaQueen(level);
        return this.queenId == null || queen != null && (queen.isGauntletPairEngaged(this.guardPair()) || hasAssignedOpponent(level));
    }

    boolean canHitWithProjectile(Entity target) {
        return this.level() instanceof ServerLevel level && target instanceof LivingEntity victim
                && canFight(victim, this.combatBounds(this.arenaQueen(level)));
    }

    @Override
    public void die(DamageSource source) {
        if (this.dead) {
            return;
        }
        super.die(source);
        if (this.dead && this.level() instanceof ServerLevel level) {
            this.getNavigation().stop();
            this.setNoGravity(false);
            this.spawnAtLocation(new ItemStack(AetherItems.VICTORY_MEDAL.get(), 1));
            if (this.queenId != null && level.getEntity(this.queenId) instanceof RemasteredValkyrieQueenEntity queen) {
                queen.recordGuardDefeated(this.guardSlot);
            }
        }
    }

    @Override
    protected void tickDeath() {
        if (++this.deathTime >= 28 && this.level() instanceof ServerLevel) {
            this.remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return AetherSoundEvents.ENTITY_VALKYRIE_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return AetherSoundEvents.ENTITY_VALKYRIE_DEATH.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(ARCHETYPE_TAG, this.getArchetype().id());
        if (this.queenId != null) {
            tag.putUUID("GuardQueen", this.queenId);
            tag.putInt("GuardSlot", this.guardSlot);
            tag.putInt("GuardPair", this.guardPair());
            putVector(tag, "GuardPerch", this.perch);
            putVector(tag, "GuardCenter", this.arenaCenter);
            putVector(tag, "GuardLanding", this.landing);
            tag.putInt("GuardStance", this.stance().ordinal());
            tag.putInt("GuardLeap", this.leapTick);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("GuardQueen")) {
            this.queenId = tag.getUUID("GuardQueen");
            this.guardSlot = tag.getInt("GuardSlot");
            this.perch = readVector(tag, "GuardPerch");
            this.arenaCenter = readVector(tag, "GuardCenter");
            this.landing = readVector(tag, "GuardLanding");
            Stance stance = Stance.values()[Mth.clamp(tag.getInt("GuardStance"), 0, Stance.values().length - 1)];
            this.entityData.set(DATA_STANCE, stance.ordinal());
            this.setNoGravity(stance != Stance.ACTIVE);
            this.leapTick = Mth.clamp(tag.getInt("GuardLeap"), 0, LEAP_TICKS - 1);
        }
        if (tag.contains(ARCHETYPE_TAG, Tag.TAG_ANY_NUMERIC)) {
            int archetype = tag.getInt(ARCHETYPE_TAG);
            if (archetype >= 0 && archetype < GuardArchetype.BY_ID.length) {
                this.setArchetype(GuardArchetype.byId(archetype));
                return;
            }
        }
        if (this.guardSlot >= 0 && this.guardSlot < ARENA_GUARD_COUNT) {
            this.setArchetype(GuardArchetype.byId(this.guardSlot));
        }
    }

    private static void putVector(CompoundTag tag, String key, Vec3 vector) {
        tag.putDouble(key + "X", vector.x);
        tag.putDouble(key + "Y", vector.y);
        tag.putDouble(key + "Z", vector.z);
    }

    private static Vec3 readVector(CompoundTag tag, String key) {
        return new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z"));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "guard", 3, state -> {
            RawAnimation animation = this.isDeadOrDying() ? DEATH_ANIMATION : switch (this.stance()) {
                case PERCHED -> PERCH_ANIMATION;
                case LEAPING -> LEAP_ANIMATION;
                case ACTIVE -> this.attack() != Attack.NONE
                        ? this.attack().animation
                        : (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 0.003 ? WALK_ANIMATION : IDLE_ANIMATION);
            };
            // The spin finishes at 360°. Its last pose already matches idle. Interpolating back
            // to 0° would animate an entire reverse revolution during the three transition ticks.
            boolean leavingSpin = state.getController().getCurrentRawAnimation() == Attack.WHIRLWIND_SPIN.animation;
            if (this.isDeadOrDying() || this.stance() == Stance.LEAPING || this.attack() != Attack.NONE || leavingSpin) {
                state.getController().transitionLength(0);
            } else {
                state.getController().transitionLength(3);
            }
            return state.setAndContinue(animation);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
