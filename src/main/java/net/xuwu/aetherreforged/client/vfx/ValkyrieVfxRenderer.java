package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.xuwu.aetherreforged.AetherReforged;
import java.io.IOException;
import net.minecraftforge.fml.ModList;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.entity.valkyrie.ExcaliburGeometry;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity.GuardEffect;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieSeraphCloneEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Custom radiant yellow-white & golden VFX for the Redesigned Valkyrie Queen:
 * - Skill 1 (lance_charge): 1:1 whimravager WarlordChargeEffects (homing swirling energy streaks, inner hot streaks,
 *   rising floor wisps, crackling lightning arcs, dual soft-glow orbs, calm pinpoint collapse & spear-tip thrust trail)
 *   recolored to luminous yellow-white, scaled proportionally (~0.52x) for Valkyrie Queen, with NO explosion burst.
 * - Skill 2 (excalibur_ult) gathers motes into a stepped blade, swings it down and leaves gold veins.
 * - Skill 6 (honor_guard): Translucent front golden aegis barrier arc.
 */
public final class ValkyrieVfxRenderer {
    private static final ResourceLocation TEX_FLASH = new ResourceLocation("textures/particle/flash.png");
    private static final ResourceLocation TEX_GLOW = new ResourceLocation("textures/particle/glow.png");

    // Yellow-White Valkyrie palette mirroring whimravager's CORE / HOT / ENERGY / DUST roles
    private static final float[] CORE   = {1.00F, 1.00F, 0.94F};
    private static final float[] HOT    = {1.00F, 0.95F, 0.62F};
    private static final float[] ENERGY = {1.00F, 0.84F, 0.24F};
    private static final float[] DUST   = {0.96F, 0.88F, 0.56F};

    private static final DustParticleOptions CRACK_GOLD_EMBER =
            new DustParticleOptions(new Vector3f(1.00F, 0.82F, 0.12F), 0.48F);

    private static final float CHARGE_SCALE = 0.52F;

    private static final Map<Integer, Vec3> LIVE_LANCE_TIPS = new ConcurrentHashMap<>();
    private static final Map<Integer, Vec3> LIVE_GUARD_OFFSETS = new ConcurrentHashMap<>();
    private static final Map<Integer, ChargeFxState> CHARGE_STATES = new ConcurrentHashMap<>();
    // Network effects arrive via enqueueWork. All additions, updates and draws run on the client thread.
    private static final List<ChargeStreak> STREAKS = new ArrayList<>();
    private static final List<ChargeFlare> FLARES = new ArrayList<>();
    private static final List<ExcaliburSlashFx> SLASHES = new ArrayList<>();
    private static final List<GoldCrackFx> CRACKS = new ArrayList<>();
    private static final List<CrossSanctumFx> CROSS_SANCTUMS = new ArrayList<>();
    private static final List<ValkyrieSlashFx> VALKYRIE_SLASHES = new ArrayList<>();
    private static final Matrix4f BLADE_VIEW = new Matrix4f();
    private static final Matrix4f BLADE_PROJECTION = new Matrix4f();
    private static ShaderInstance bladeShader;
    private static boolean bladeCaptured;

    public static void registerBladeShader(RegisterShadersEvent event) {
        bladeShader = null;
        try {
            var id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "excalibur_light");
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new ShaderInstance(resources, id, DefaultVertexFormat.POSITION_COLOR),
                    shader -> bladeShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Using vanilla position-color shader for Excalibur", ex);
        }
    }

    private static final ExcaliburDepth BLADE_DEPTH = new ExcaliburDepth();
    private static final List<RemasteredValkyrieQueenEntity> BLADES = new ArrayList<>();
    private static final Map<RemasteredValkyrieQueenEntity, ExcaliburChargeHum> EXCALIBUR_HUMS = new HashMap<>();

    private ValkyrieVfxRenderer() {}

    public static void updateLanceTip(int entityId, Vec3 worldTipPos) {
        LIVE_LANCE_TIPS.put(entityId, worldTipPos);
    }

    public static void updateLanceGuardOffset(int entityId, Vec3 localGuardOffset) {
        LIVE_GUARD_OFFSETS.put(entityId, localGuardOffset);
    }

    public static void addExcaliburSlash(Vec3 origin, Vec3 forwardDir, float radius, int durationTicks) {
        Vec3 dir = new Vec3(forwardDir.x, 0.0, forwardDir.z);
        if (dir.lengthSqr() < 1.0e-5) {
            dir = new Vec3(0.0, 0.0, 1.0);
        } else {
            dir = dir.normalize();
        }
        float rad = Math.max(12.0F, radius);
        SLASHES.add(new ExcaliburSlashFx(origin, dir, rad, Math.max(14, durationTicks)));
    }

    public static void addCrossSanctumGrid(Vec3 center, double angleRad, double spacing,
                                           int warnTicks, float halfLen, int totalDuration) {
        ClientLevel level = Minecraft.getInstance().level;
        CROSS_SANCTUMS.add(new CrossSanctumFx(level, center, angleRad, spacing, warnTicks, halfLen, Math.max(warnTicks + 8, totalDuration)));
    }

    public static void addValkyrieSlash(Vec3 origin, Vec3 direction, float radius, int durationTicks, int styleCode) {
        GuardEffect effect = GuardEffect.byId(styleCode);
        // Do not spend geometry on distant, cosmetic flecks. Warnings always render.
        if ((effect == GuardEffect.GOLD_BITS || effect == GuardEffect.WHITE_BITS)
                && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(origin) > 48 * 48) return;
        if (effect != null || styleCode >= 0 && styleCode <= 2) {
            VALKYRIE_SLASHES.add(new ValkyrieSlashFx(origin, direction, radius, Math.max(4, durationTicks), styleCode, effect));
        }
    }

    public static void renderGuard(ValkyrieGuardEntity guard, PoseStack poses, MultiBufferSource buffers,
                                   float partialTick, Vec3 tip) {
        GuardSkillVfx.attached(guard, buffers.getBuffer(RenderType.lightning()), poses.last().pose(), partialTick, tip);
    }

    /**
     * Driven once per client tick per active RemasteredValkyrieQueenEntity:
     * - Skill 1 (lance_charge): 1:1 whimravager WarlordChargeEffects buildup -> calm -> thrust trail (no explosion).
     * - Skill 2 (excalibur_ult): Starts ONLY once hands are fully raised (tick >= EXCALIBUR_BEAM_START_TICK).
     */
    public static void tickEntityEffects(RemasteredValkyrieQueenEntity entity) {
        int id = entity.getId();
        if (!entity.isAlive() || !entity.isBossFight()) {
            CHARGE_STATES.remove(id);
            LIVE_LANCE_TIPS.remove(id);
            LIVE_GUARD_OFFSETS.remove(id);
            return;
        }
        String actionId = entity.getActiveActionId();
        BossAction.ActionStage stage = entity.getActiveActionStage();
        if (("lance_charge".equals(actionId) || "twin_seraph_cross".equals(actionId))
                && (stage == BossAction.ActionStage.WINDUP || stage == BossAction.ActionStage.ACTIVE)) {
            tickLanceCharge(entity, entity.getActiveActionTick(), RemasteredValkyrieQueenEntity.LANCE_CHARGE_WINDUP,
                    () -> entity.isAlive() && actionId.equals(entity.getActiveActionId())
                            && entity.getActiveActionStage() == BossAction.ActionStage.WINDUP);
        } else {
            CHARGE_STATES.remove(id);
        }

        if (showBlade(entity) && !BLADES.contains(entity)) BLADES.add(entity);
        if ("excalibur_ult".equals(actionId) && stage == BossAction.ActionStage.WINDUP) {
            int tick = entity.getActiveActionTick();
            if (tick >= RemasteredValkyrieQueenEntity.EXCALIBUR_GLOW_TICK) {
                spawnExcaliburChargeFlashesAndRumble(entity, tick);
                if (!entity.isSilent()) {
                    EXCALIBUR_HUMS.computeIfAbsent(entity, queen -> {
                        ExcaliburChargeHum hum = new ExcaliburChargeHum(queen);
                        Minecraft.getInstance().getSoundManager().play(hum);
                        return hum;
                    });
                }
            }
        }
    }

    public static void tickEntityEffects(ValkyrieSeraphCloneEntity clone) {
        if (clone.isRemoved() || !clone.isAlive()) {
            CHARGE_STATES.remove(clone.getId());
            LIVE_LANCE_TIPS.remove(clone.getId());
            return;
        }
        tickLanceCharge(clone, clone.getAttackAge(), clone.getWindupTicks(),
                () -> !clone.isRemoved() && clone.getAttackAge() < clone.getWindupTicks());
    }

    private static void tickLanceCharge(Entity entity, int tick, int windup, BooleanSupplier stillCharging) {
        if (tick < 0 || tick >= windup + 10
                || entity.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 64 * 64) {
            CHARGE_STATES.remove(entity.getId());
            return;
        }
        ChargeFxState state = CHARGE_STATES.computeIfAbsent(entity.getId(), id -> new ChargeFxState());
        if (state.lastTick == tick) {
            return;
        }
        if (tick < state.lastTick || state.lastTick < 0) {
            state.calmEntered = false;
            state.lastTrailTip = null;
            Vec3 cached = LIVE_LANCE_TIPS.get(entity.getId());
            if (cached != null && cached.distanceToSqr(entity.position()) > 12.25) {
                LIVE_LANCE_TIPS.remove(entity.getId());
            }
        }
        state.lastTick = tick;
        if (STREAKS.size() >= 384 || FLARES.size() >= 128) return;
        if (tick < windup - 4) {
            spawnChargeBuildup(entity, tick, stillCharging);
        } else if (tick < windup) {
            spawnChargeCalm(entity, state);
        } else {
            spawnChargeTrail(entity, state);
        }
    }

    private static void spawnExcaliburChargeFlashesAndRumble(RemasteredValkyrieQueenEntity entity, int tick) {
        RandomSource rand = entity.level().random;
        int beamTick = tick - RemasteredValkyrieQueenEntity.EXCALIBUR_BEAM_START_TICK;
        int beamDur = Math.max(1, RemasteredValkyrieQueenEntity.EXCALIBUR_WINDUP - RemasteredValkyrieQueenEntity.EXCALIBUR_BEAM_START_TICK);
        float p = Mth.clamp(beamTick / (float) beamDur, 0.0F, 1.0F);
        float ease = p * p * (3.0F - 2.0F * p);
        float grow = (float) Math.pow(p, 1.32);

        // 1. Subtle continuous screen rumble ramping up smoothly once beam ignites!
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            double dist = mc.player.position().distanceTo(entity.position());
            float prox = Mth.clamp(1.0F - (float) (dist / 54.0), 0.0F, 1.0F);
            if (prox > 0.01F) {
                float rumble = (0.05F + ease * 0.30F) * prox;
                TelegraphRenderer.requestAmbientShake(rumble);
            }
        }

        if (beamTick >= 6 && STREAKS.size() < 360) {
            for (int i = 0; i < 2 + (int) (3 * ease); i++) {
                double a = tick * ((i & 1) == 0 ? .53 : -.67) + i * 2.40;
                double radius = 1.5 + rand.nextDouble() * 3.5;
                Vec3 offset = new Vec3(Math.sin(a) * radius, -3.4 + rand.nextDouble(), Math.cos(a) * radius);
                STREAKS.add(ChargeStreak.homing(() -> entity.position().add(LIVE_GUARD_OFFSETS.getOrDefault(
                        entity.getId(), new Vec3(0, ExcaliburGeometry.HILT_HEIGHT, 0))),
                        () -> entity.isAlive() && showBlade(entity), offset, new Vec3(0, 1, 0),
                        (i % 2 == 0 ? 1 : -1) * (2.6 + rand.nextDouble() * 2.2),
                        13 + rand.nextInt(6), .045F, 1.5F, 1, .83F, .26F, .85F));
            }
        }
        // Allow the tip to form before the first star. Save the strongest flare for release.
        if (tick == RemasteredValkyrieQueenEntity.EXCALIBUR_WINDUP - 5 || (beamTick > 0 && beamTick % 18 == 0)) {
            Vec3 guard = entity.position().add(LIVE_GUARD_OFFSETS.getOrDefault(entity.getId(),
                    new Vec3(0, ExcaliburGeometry.HILT_HEIGHT, 0)));
            float size = p > 0.94F ? 2.4F : 0.75F + grow;
            FLARES.add(ChargeFlare.star(guard, 6, size, 0.1F, null, 0, true, 1, 0.98F, 0.70F, 0.92F, rand));
            FLARES.add(ChargeFlare.glow(guard, 8, size * 0.8F, 0.2F, null, 0, true, 1, 0.78F, 0.12F, 0.55F, rand));
        }
    }

    private static Vec3 resolveWorldTip(Entity entity) {
        Vec3 cached = LIVE_LANCE_TIPS.get(entity.getId());
        if (cached != null && cached.distanceToSqr(entity.position()) < 12.25) {
            return cached;
        }
        float yaw = entity instanceof ValkyrieSeraphCloneEntity clone
                ? clone.getCloneYaw() : ((RemasteredValkyrieQueenEntity) entity).yBodyRot;
        double rad = Math.toRadians(yaw);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double rx = -Math.cos(rad);
        double rz = -Math.sin(rad);
        return entity.position().add(fx * 1.9 + rx * 0.42, 1.55, fz * 1.9 + rz * 0.42);
    }

    private static void spawnChargeBuildup(Entity entity, int tick, BooleanSupplier alive) {
        RandomSource rand = entity.level().random;
        float progress = Mth.clamp(tick / 17.0F, 0.0F, 1.0F);
        float intensity = Mth.lerp((float) Math.pow(progress, 1.5), 0.15F, 1.0F);
        float s = CHARGE_SCALE;

        Supplier<Vec3> tipSupplier = () -> resolveWorldTip(entity);
        Vec3 tip = tipSupplier.get();

        int mainCount = Math.max(2, Math.round(Mth.lerp(intensity, 3, 16) * 0.42F));
        for (int i = 0; i < mainCount; i++) {
            double dist = Mth.lerp(intensity, 7.0, 3.5) * Mth.nextDouble(rand, 0.7, 1.3) * s;
            double swirl = Mth.lerp(intensity, 1.5, 4.5) * Mth.nextDouble(rand, 0.6, 1.2) * (rand.nextBoolean() ? 1.0 : -1.0);
            int life = Math.round(Mth.lerp(intensity, 16, 7)) + rand.nextInt(4);
            float width = (float) Mth.nextDouble(rand, 0.05, 0.11) * Mth.lerp(intensity, 1.0F, 1.6F) * 0.62F;
            float[] col = pickEnergyColor(rand);
            STREAKS.add(ChargeStreak.homing(
                    tipSupplier, alive, randomUnit(rand).scale(dist), randomUnit(rand),
                    swirl, life, width, 1.0F, col[0], col[1], col[2], Mth.lerp(intensity, 0.6F, 1.0F)));
        }

        int innerCount = Math.round(intensity * 6.0F * 0.48F);
        for (int i = 0; i < innerCount; i++) {
            double dist = Mth.nextDouble(rand, 0.9, 1.6) * s;
            double swirl = Mth.nextDouble(rand, 5.0, 8.0) * (rand.nextBoolean() ? 1.0 : -1.0);
            int life = 6 + rand.nextInt(3);
            STREAKS.add(ChargeStreak.homing(
                    tipSupplier, alive, randomUnit(rand).scale(dist), randomUnit(rand),
                    swirl, life, 0.048F, 2.5F, HOT[0], HOT[1], HOT[2], 1.0F));
        }

        if (intensity > 0.5F) {
            int dustCount = 1;
            for (int i = 0; i < dustCount; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0;
                double rad = Mth.nextDouble(rand, 2.0, 5.0) * s;
                Vec3 floorStart = entity.position().add(Math.cos(ang) * rad, 0.12, Math.sin(ang) * rad);
                STREAKS.add(ChargeStreak.homing(
                        tipSupplier, alive, floorStart.subtract(tip), randomUnit(rand),
                        Mth.nextDouble(rand, 0.5, 1.5), 10 + rand.nextInt(5), 0.052F, 1.0F,
                        DUST[0], DUST[1], DUST[2], 0.88F));
            }
        }

        float glowSize = Mth.lerp(intensity, 0.4F, 2.2F) * s;
        float flick = 0.35F * intensity;
        FLARES.add(ChargeFlare.glow(tip, 2, glowSize, glowSize, tipSupplier, flick, false,
                ENERGY[0], ENERGY[1], ENERGY[2], 0.72F, rand));
        FLARES.add(ChargeFlare.glow(tip, 2, glowSize * 0.45F, glowSize * 0.45F, tipSupplier, flick, false,
                CORE[0], CORE[1], CORE[2], 1.0F, rand));

        if (intensity > 0.3F && rand.nextFloat() < intensity * 0.5F) {
            Vec3 sp = tip.add(randomUnit(rand).scale(Mth.nextDouble(rand, 0.4, 1.6) * s));
            float sz = (float) Mth.nextDouble(rand, 0.2, 0.45) * s;
            FLARES.add(ChargeFlare.star(sp, 4, sz, 0.0F, null, 0.0F, true,
                    CORE[0], CORE[1], CORE[2], 1.0F, rand));
        }

        if (intensity > 0.35F && rand.nextFloat() < ((intensity - 0.35F) / 0.65F) * 0.5F) {
            int arcs = intensity > 0.8F ? 2 : 1;
            for (int i = 0; i < arcs; i++) {
                Vec3 start = tip.add(randomUnit(rand).scale(Mth.nextDouble(rand, 1.5, 3.5) * s));
                spawnCracklingArc(start, tip, s, rand);
            }
        }
    }

    private static void spawnCracklingArc(Vec3 from, Vec3 to, float scale, RandomSource rand) {
        int segs = 6;
        Vec3 prev = from;
        for (int i = 1; i <= segs; i++) {
            double t = i / (double) segs;
            Vec3 next = from.lerp(to, t);
            if (i < segs) {
                next = next.add(randomUnit(rand).scale(0.35 * scale * (1.0 - t * 0.5)));
            }
            STREAKS.add(ChargeStreak.segment(prev, next, 2 + rand.nextInt(2), 0.048F * Math.max(0.8F, scale),
                    CORE[0], HOT[1], HOT[2], 0.95F));
            prev = next;
        }
    }

    private static void spawnChargeCalm(Entity entity, ChargeFxState st) {
        RandomSource rand = entity.level().random;
        Supplier<Vec3> tipSupplier = () -> resolveWorldTip(entity);
        Vec3 tip = tipSupplier.get();
        float s = CHARGE_SCALE;

        if (!st.calmEntered) {
            st.calmEntered = true;
            FLARES.add(ChargeFlare.glow(tip, 3, 2.6F * s, 0.14F * s, tipSupplier, 0.0F, false,
                    CORE[0], CORE[1], CORE[2], 1.0F, rand));
            FLARES.add(ChargeFlare.glow(tip, 3, 3.6F * s, 0.0F, tipSupplier, 0.0F, false,
                    ENERGY[0], ENERGY[1], ENERGY[2], 0.65F, rand));
        } else {
            FLARES.add(ChargeFlare.star(tip, 2, 0.38F * s, 0.38F * s, tipSupplier, 0.0F, false,
                    CORE[0], CORE[1], CORE[2], 1.0F, rand));
            FLARES.add(ChargeFlare.glow(tip, 2, 0.22F * s, 0.22F * s, tipSupplier, 0.0F, false,
                    HOT[0], HOT[1], HOT[2], 0.90F, rand));
        }
    }

    private static void spawnChargeTrail(Entity entity, ChargeFxState st) {
        RandomSource rand = entity.level().random;
        Vec3 curTip = resolveWorldTip(entity);
        Vec3 prevTip = st.lastTrailTip;
        st.lastTrailTip = curTip;
        if (prevTip == null || prevTip.distanceToSqr(curTip) < 0.03 || prevTip.distanceToSqr(curTip) > 25.0) {
            return;
        }
        STREAKS.add(ChargeStreak.segment(prevTip, curTip, 9, 0.32F, ENERGY[0], ENERGY[1], ENERGY[2], 0.72F));
        STREAKS.add(ChargeStreak.segment(prevTip, curTip, 6, 0.12F, CORE[0], CORE[1], CORE[2], 1.0F));

        Vec3 backDir = prevTip.subtract(curTip).normalize();
        for (int i = 0; i < 3; i++) {
            Vec3 pos = prevTip.lerp(curTip, rand.nextDouble());
            Vec3 vel = backDir.scale(Mth.nextDouble(rand, 0.22, 0.55))
                    .add(randomUnit(rand).scale(0.14));
            STREAKS.add(ChargeStreak.ballistic(pos, vel, 0.82, 6 + rand.nextInt(3), 0.045F,
                    HOT[0], HOT[1], HOT[2], 0.96F));
        }
    }

    private static float[] pickEnergyColor(RandomSource rand) {
        float r = rand.nextFloat();
        if (r < 0.50F) return ENERGY;
        if (r < 0.85F) return HOT;
        return CORE;
    }

    private static Vec3 randomUnit(RandomSource rand) {
        double u = rand.nextDouble() * 2.0 - 1.0;
        double theta = rand.nextDouble() * Math.PI * 2.0;
        double r = Math.sqrt(Math.max(0.0, 1.0 - u * u));
        return new Vec3(r * Math.cos(theta), u, r * Math.sin(theta));
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (mc.isPaused()) return;
        BLADES.removeIf(queen -> queen.level() != level || !showBlade(queen));
        if (BLADES.isEmpty()) BLADE_DEPTH.release();
        EXCALIBUR_HUMS.values().removeIf(hum -> !hum.isCharging(mc));
        if (level != null) {
            CHARGE_STATES.keySet().removeIf(id -> level.getEntity(id) == null);
            LIVE_LANCE_TIPS.keySet().removeIf(id -> level.getEntity(id) == null);
            LIVE_GUARD_OFFSETS.keySet().removeIf(id -> level.getEntity(id) == null);
        }

        Iterator<ExcaliburSlashFx> sit = SLASHES.iterator();
        while (sit.hasNext()) {
            ExcaliburSlashFx fx = sit.next();
            fx.age++;
            // Wait for the block updates from the cleave before projecting onto the new surfaces.
            if (fx.age == 3 && level != null) {
                if (CRACKS.size() >= 3) CRACKS.remove(0);
                CRACKS.add(new GoldCrackFx(level, fx.origin, fx.forward, Math.min(22, fx.radius * 0.85F), 110));
            }
            if (fx.age >= fx.duration) {
                sit.remove();
            }
        }
        Iterator<GoldCrackFx> cit = CRACKS.iterator();
        while (cit.hasNext()) {
            GoldCrackFx c = cit.next();
            c.age++;
            if (c.age >= c.duration) {
                cit.remove();
            } else if (level != null && !mc.isPaused()) {
                c.tickEmbers(level);
            }
        }
        STREAKS.removeIf(s -> !s.tick());
        FLARES.removeIf(f -> !f.tick());
        CROSS_SANCTUMS.removeIf(cs -> ++cs.age >= cs.duration);
        VALKYRIE_SLASHES.removeIf(vs -> ++vs.age >= vs.duration);
    }

    public static void clearAll() {
        var soundManager = Minecraft.getInstance().getSoundManager();
        EXCALIBUR_HUMS.values().forEach(soundManager::stop);
        EXCALIBUR_HUMS.clear();
        BLADES.clear();
        bladeCaptured = false;
        BLADE_DEPTH.release();
        SLASHES.clear();
        CRACKS.clear();
        CROSS_SANCTUMS.clear();
        VALKYRIE_SLASHES.clear();
        STREAKS.clear();
        FLARES.clear();
        CHARGE_STATES.clear();
        LIVE_LANCE_TIPS.clear();
        LIVE_GUARD_OFFSETS.clear();
    }

    /**
     * Skill 6 (Honor Guard): Translucent golden-white directional shield arc on her front side.
     */
    public static void renderHonorGuardVfx(PoseStack poseStack, MultiBufferSource bufferSource, float yawDeg, float time) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        poseStack.translate(0.0, 1.85, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        Matrix4f m = poseStack.last().pose();
        float pulse = 0.42F + (float) Math.sin(time * 0.35F) * 0.08F;
        int segs = 14;
        float radius = 1.35F;
        float halfH = 1.35F;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.toRadians(-58.0 + (116.0 * i) / segs);
            double a1 = Math.toRadians(-58.0 + (116.0 * (i + 1)) / segs);
            float x0 = (float) (-Math.sin(a0) * radius);
            float z0 = (float) (Math.cos(a0) * radius);
            float x1 = (float) (-Math.sin(a1) * radius);
            float z1 = (float) (Math.cos(a1) * radius);
            vc.vertex(m, x0, -halfH, z0).color(1.0F, 0.90F, 0.38F, pulse * 0.45F).endVertex();
            vc.vertex(m, x1, -halfH, z1).color(1.0F, 0.90F, 0.38F, pulse * 0.45F).endVertex();
            vc.vertex(m, x1, halfH, z1).color(1.0F, 0.98F, 0.82F, pulse).endVertex();
            vc.vertex(m, x0, halfH, z0).color(1.0F, 0.98F, 0.82F, pulse).endVertex();
        }
        poseStack.popPose();
    }

    private static boolean showBlade(RemasteredValkyrieQueenEntity queen) {
        return queen.isAlive() && "excalibur_ult".equals(queen.getActiveActionId())
                && queen.getActiveActionTick() >= RemasteredValkyrieQueenEntity.EXCALIBUR_GLOW_TICK
                && queen.getActiveActionTick() < RemasteredValkyrieQueenEntity.EXCALIBUR_WINDUP + ExcaliburGeometry.IMPACT_TICK;
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        boolean late = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!late && event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        float partialTick = event.getPartialTick();
        if (!BLADES.isEmpty() && SolarShaderBridge.shadowPass()) return;
        if (late) {
            if (!bladeCaptured || BLADES.isEmpty()) return;
            bladeCaptured = false;
            // Vertices already contain the view transform. Never multiply the
            // event pose by itself or use the pack's fullscreen composite matrix.
            PoseStack bladePose = new PoseStack();
            bladePose.mulPoseMatrix(BLADE_VIEW);
            var stack = RenderSystem.getModelViewStack();
            var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            var sorting = RenderSystem.getVertexSorting();
            var previous = RenderSystem.getShader();
            stack.pushPose();
            try {
                stack.setIdentity();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(BLADE_PROJECTION, VertexSorting.DISTANCE_TO_ORIGIN);
                BLADE_DEPTH.composite(mc.getMainRenderTarget(), () -> {
                    for (var queen : BLADES) {
                        if (queen.level() == mc.level && showBlade(queen))
                            renderColossalExcaliburBeamWorld(bladePose, cam, queen, partialTick);
                    }
                });
            } finally {
                stack.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorting);
                RenderSystem.setShader(() -> previous);
            }
            return;
        }
        bladeCaptured = !BLADES.isEmpty();
        if (bladeCaptured) {
            BLADE_VIEW.set(poseStack.last().pose());
            var look = camera.getLookVector();
            float alignment = -(BLADE_VIEW.m02() * look.x() + BLADE_VIEW.m12() * look.y() + BLADE_VIEW.m22() * look.z());
            if (!BLADE_VIEW.isFinite() || alignment < .995F) {
                BLADE_VIEW.rotationX(camera.getXRot() * Mth.DEG_TO_RAD)
                        .rotateY((camera.getYRot() + 180) * Mth.DEG_TO_RAD);
            }
            BLADE_PROJECTION.set(event.getProjectionMatrix());
            if (!BLADE_PROJECTION.isFinite() || BLADE_PROJECTION.m23() == 0)
                BLADE_PROJECTION.set(RenderSystem.getProjectionMatrix());
            BLADE_DEPTH.capture(mc.getMainRenderTarget());
        }

        // 2. Render whimravager-style textured additive streaks & golden star-flashes
        if (!STREAKS.isEmpty() || !FLARES.isEmpty()) {
            renderChargeParticles(poseStack, camera, cam, partialTick);
        }

        // 3. Render Excalibur slam light curtain + lingering fissures + Sanctum Cross light walls + Valkyrie slashes!
        if (!SLASHES.isEmpty() || !CRACKS.isEmpty() || !CROSS_SANCTUMS.isEmpty() || !VALKYRIE_SLASHES.isEmpty()) {
            MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            Matrix4f view = poseStack.last().pose();
            poseStack.pushPose();
            poseStack.translate(-cam.x, -cam.y, -cam.z);
            Matrix4f mat = poseStack.last().pose();

            for (GoldCrackFx crack : CRACKS) {
                Vec3 local = crack.origin.subtract(cam);
                crack.render(vc, new Matrix4f(view).translate((float) local.x, (float) local.y, (float) local.z), partialTick);
            }
            for (CrossSanctumFx sanctum : CROSS_SANCTUMS) {
                renderCrossSanctum(vc, mat, sanctum, partialTick);
            }
            for (ValkyrieSlashFx vslash : VALKYRIE_SLASHES) {
                if (vslash.guardEffect != null) {
                    Vec3 relative = vslash.origin.subtract(cam);
                    Matrix4f local = new Matrix4f(view).translate((float) relative.x, (float) relative.y, (float) relative.z);
                    GuardSkillVfx.world(vc, local, vslash.guardEffect, vslash.origin, vslash.direction,
                            vslash.radius, (vslash.age + partialTick) / vslash.duration);
                } else {
                    renderValkyrieSlash(vc, mat, vslash, partialTick);
                }
            }

            for (ExcaliburSlashFx fx : SLASHES) {
                Vec3 local = fx.origin.subtract(cam);
                Matrix4f ground = new Matrix4f(view).translate((float) local.x, (float) local.y, (float) local.z);
                ground.rotateY((float) Math.atan2(fx.forward.x, fx.forward.z));
                float progress = Mth.clamp((fx.age + partialTick) / fx.duration, 0, 1);
                ExcaliburLight.cut(vc, ground, fx.radius, progress);
                float radius = 1.5F + Math.min(1, progress * 1.55F) * fx.radius;
                float fade = (1 - progress) * (1 - progress);
                ground.translate(0, 0.10F, 0);
                drawHorizontalRing(vc, ground, radius, radius - 0.52F, 32, 1, 0.80F, 0.15F, 0.80F * fade);
                drawHorizontalRing(vc, ground, radius - 0.64F, radius - 0.78F, 32, 1, 0.98F, 0.66F, fade);
                drawVerticalRingWall(vc, ground, radius, 2.8F * fade, 32, 1, 0.82F, 0.23F, 0.40F * fade);
            }

            poseStack.popPose();
            bufferSource.endBatch(RenderType.lightning());
        }
    }

    private static void renderColossalExcaliburBeamWorld(PoseStack poses, Vec3 cam,
                                                         RemasteredValkyrieQueenEntity queen, float partialTick) {
        int start = RemasteredValkyrieQueenEntity.EXCALIBUR_BEAM_START_TICK;
        int windup = RemasteredValkyrieQueenEntity.EXCALIBUR_WINDUP;
        float tick = queen.getActiveActionTick() + partialTick;
        float progress = Mth.clamp((tick - start) / (windup - start), 0, 1);
        float swing = Mth.clamp((tick - windup + 3) / (3 + ExcaliburGeometry.IMPACT_TICK), 0, 1);
        swing = swing * swing * (3 - 2 * swing);
        Vec3 guard = LIVE_GUARD_OFFSETS.getOrDefault(queen.getId(), new Vec3(0, ExcaliburGeometry.HILT_HEIGHT, 0));
        Vec3 origin = queen.getPosition(partialTick).add(guard);
        Vec3 hilt = origin.subtract(cam);
        Matrix4f local = new Matrix4f(poses.last().pose()).translate((float) hilt.x, (float) hilt.y, (float) hilt.z);
        float yaw = Mth.rotLerp(partialTick, queen.yBodyRotO, queen.yBodyRot) * Mth.DEG_TO_RAD;
        local.rotateY(-yaw);
        float age = tick - start;
        var ignition = ExcaliburLight.ignition(age);
        Matrix4f blade = new Matrix4f(local);
        float lanceLength = 2.375F;
        Vec3 tip = LIVE_LANCE_TIPS.get(queen.getId());
        if (ignition.bloom() < 1 && tip != null) {
            // The renderer samples both endpoints from the animated lance in world space.
            Vec3 axis = tip.subtract(origin).yRot(yaw);
            if (axis.y > 0 && axis.lengthSqr() > 1 && axis.lengthSqr() < 25) {
                lanceLength = (float) axis.length();
                Vec3 dir = axis.normalize().lerp(new Vec3(0, 1, 0), ignition.bloom());
                blade.rotate(new Quaternionf().rotationTo(0, 1, 0, (float) dir.x, (float) dir.y, (float) dir.z));
            }
        }
        blade.rotateX(swing * 98 * Mth.DEG_TO_RAD);
        ExcaliburGeometry.Pillar pillar = ExcaliburGeometry.pillar(progress);
        float length = ignition.length(pillar, lanceLength, swing);
        if (ignition.reach() <= 0) return;

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> bladeShader != null ? bladeShader : GameRenderer.getPositionColorShader());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        try {
            RenderSystem.defaultBlendFunc();
            BufferBuilder solid = Tesselator.getInstance().getBuilder();
            solid.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            ExcaliburLight.blade(solid, blade, pillar, swing, ignition, length);
            BufferUploader.drawWithShader(solid.end());

            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            BufferBuilder glow = Tesselator.getInstance().getBuilder();
            glow.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            ExcaliburLight.gather(glow, local, blade, pillar, age, (float) guard.y, swing, ignition, length);
            BufferUploader.drawWithShader(glow.end());
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void renderChargeParticles(PoseStack poseStack, Camera camera, Vec3 cam, float partialTick) {
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        Matrix4f mat = poseStack.last().pose();
        Quaternionf camRot = camera.rotation();
        Vector3f rightVec = new Vector3f(1.0F, 0.0F, 0.0F).rotate(camRot);
        Vector3f upVec = new Vector3f(0.0F, 1.0F, 0.0F).rotate(camRot);

        try {
            RenderSystem.setShaderTexture(0, TEX_FLASH);
            BufferBuilder flashBuf = Tesselator.getInstance().getBuilder();
            flashBuf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (ChargeStreak streak : STREAKS) {
                streak.emitQuad(flashBuf, mat, cam, partialTick);
            }
            for (ChargeFlare flare : FLARES) {
                if (!flare.isStar) flare.emitQuad(flashBuf, mat, cam, rightVec, upVec, partialTick);
            }
            finishChargeBatch(flashBuf);

            RenderSystem.setShaderTexture(0, TEX_GLOW);
            BufferBuilder starBuf = Tesselator.getInstance().getBuilder();
            starBuf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (ChargeFlare flare : FLARES) {
                if (flare.isStar) flare.emitQuad(starBuf, mat, cam, rightVec, upVec, partialTick);
            }
            finishChargeBatch(starBuf);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    // Even an empty batch must end before another effect or the particle engine begins.
    private static void finishChargeBatch(BufferBuilder buffer) {
        BufferBuilder.RenderedBuffer mesh = buffer.endOrDiscardIfEmpty();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void drawHorizontalRing(VertexConsumer vc, Matrix4f m, float outerR, float innerR, int segs,
                                           float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float ox0 = (float) (Math.cos(a0) * outerR), oz0 = (float) (Math.sin(a0) * outerR);
            float ox1 = (float) (Math.cos(a1) * outerR), oz1 = (float) (Math.sin(a1) * outerR);
            float ix0 = (float) (Math.cos(a0) * innerR), iz0 = (float) (Math.sin(a0) * innerR);
            float ix1 = (float) (Math.cos(a1) * innerR), iz1 = (float) (Math.sin(a1) * innerR);
            vc.vertex(m, ix0, 0, iz0).color(r, g, b, a).endVertex();
            vc.vertex(m, ox0, 0, oz0).color(r, g, b, a).endVertex();
            vc.vertex(m, ox1, 0, oz1).color(r, g, b, a).endVertex();
            vc.vertex(m, ix1, 0, iz1).color(r, g, b, a).endVertex();
        }
    }

    private static void drawVerticalRingWall(VertexConsumer vc, Matrix4f m, float rad, float h, int segs,
                                             float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float x0 = (float) (Math.cos(a0) * rad), z0 = (float) (Math.sin(a0) * rad);
            float x1 = (float) (Math.cos(a1) * rad), z1 = (float) (Math.sin(a1) * rad);
            vc.vertex(m, x0, 0, z0).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, 0, z1).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, h, z1).color(r, g, b, 0.0F).endVertex();
            vc.vertex(m, x0, h, z0).color(r, g, b, 0.0F).endVertex();
        }
    }

    // Fine golden fissures projected onto block tops and vertical faces.
    private static final class GoldCrackFx {
        final Vec3 origin;
        final int duration;
        final List<SurfaceCrackSeg> surfaceSegs = new ArrayList<>();
        int age;

        GoldCrackFx(ClientLevel level, Vec3 origin, Vec3 forward, float maxRadius, int duration) {
            this.origin = origin;
            this.duration = duration;
            Random rng = new Random(Double.doubleToLongBits(origin.x * 31.7 + origin.z * 17.3));

            double startSurfaceY = level != null ? sampleStartSurfaceY(level, origin.x, origin.z, origin.y) : origin.y;
            if (!Double.isFinite(startSurfaceY)) {
                startSurfaceY = origin.y;
            }
            Vec3 groundedOrigin = new Vec3(origin.x, startSurfaceY, origin.z);

            List<FissurePath> rawPaths = new ArrayList<>();
            double fwdAngle = Math.atan2(forward.z, forward.x);
            int primaryCount = 22;
            for (int i = 0; i < primaryCount; i++) {
                double ang = (i == 0)
                        ? fwdAngle
                        : fwdAngle + (Math.PI * 2.0 * i) / primaryCount + (rng.nextDouble() - 0.5) * 0.20;
                boolean isMainSlash = (i == 0 || i == 1 || i == primaryCount - 1);
                float len = isMainSlash
                        ? (maxRadius * (0.95F + rng.nextFloat() * 0.22F))
                        : (maxRadius * (0.52F + rng.nextFloat() * 0.42F));
                float baseWidth = isMainSlash ? 0.025F : (0.015F + rng.nextFloat() * 0.006F);
                addBranchTree(rawPaths, groundedOrigin, ang, len, baseWidth, 0, 0, rng);
            }

            // Project every 4-level fractal path directly onto live block top faces & vertical side walls!
            for (FissurePath fp : rawPaths) {
                projectPathOntoTerrain(level, fp, startSurfaceY, rng);
            }

            // Store small coordinates so sub-pixel gold lines survive far from world zero.
            this.surfaceSegs.replaceAll(seg -> seg.relativeTo(origin));
        }

        private void projectPathOntoTerrain(ClientLevel level, FissurePath path, double fallbackY, Random rng) {
            int totalPts = path.pts.size();
            if (totalPts < 2) return;
            boolean fineTwig = path.depth >= 2;

            Vec3 first = path.pts.get(0);
            double curY = level != null ? sampleStartSurfaceY(level, first.x, first.z, fallbackY) : fallbackY;
            if (!Double.isFinite(curY)) {
                return;
            }
            double curX = first.x;
            double curZ = first.z;

            for (int s = 0; s < totalPts - 1; s++) {
                Vec3 p0 = path.pts.get(s);
                Vec3 p1 = path.pts.get(s + 1);
                double segLen = Math.hypot(p1.x - p0.x, p1.z - p0.z);
                int subSteps = Math.max(1, Mth.ceil(segLen / 0.42));

                for (int k = 1; k <= subSteps; k++) {
                    double frac = k / (double) subSteps;
                    double nx = Mth.lerp(frac, p0.x, p1.x);
                    double nz = Mth.lerp(frac, p0.z, p1.z);

                    float prog0 = (s + (k - 1) / (float) subSteps) / (totalPts - 1);
                    float prog1 = (s + k / (float) subSteps) / (totalPts - 1);
                    float w0 = Math.max(0.004F, path.baseWidth * (1 - prog0 * 0.72F));
                    float w1 = Math.max(0.004F, path.baseWidth * (1 - prog1 * 0.72F));
                    float segDelay = path.startDelay + prog0 * path.revealTicks();

                    if (level == null) {
                        this.surfaceSegs.add(new SurfaceCrackSeg(
                                new Vec3(curX, curY, curZ), new Vec3(nx, curY, nz),
                                new Vec3(0.0, 1.0, 0.0), w0, w1, segDelay, fineTwig));
                        curX = nx;
                        curZ = nz;
                        continue;
                    }

                    double nextY = sampleSurfaceY(level, nx, nz, curY);
                    if (nextY == Double.POSITIVE_INFINITY) {
                        // Hit a tall vertical wall / pillar -> climb jagged cracks right UP the block's vertical side face!
                        Vec3 wallNormal = computeWallNormal(curX, curZ, nx, nz);
                        Vec3 wallAnchor = snapToBlockFace(curX, curZ, nx, nz, wallNormal);
                        if (Math.hypot(wallAnchor.x - curX, wallAnchor.z - curZ) > 0.015) {
                            this.surfaceSegs.add(new SurfaceCrackSeg(
                                    new Vec3(curX, curY, curZ), new Vec3(wallAnchor.x, curY, wallAnchor.z),
                                    new Vec3(0.0, 1.0, 0.0), w0, w0 * 0.9F, segDelay, fineTwig));
                        }
                        float climbH = (path.depth == 0 ? 1.8F : 0.9F) + rng.nextFloat() * (path.depth == 0 ? 1.8F : 0.9F);
                        emitVerticalSideCrack(wallAnchor.x, curY, wallAnchor.z, curY + climbH,
                                wallNormal, w0 * 0.9F, w0 * 0.18F, segDelay + 0.15F, fineTwig, rng, path.depth == 0);
                        return;
                    }
                    if (!Double.isFinite(nextY)) {
                        // Stepped off a sheer cliff / void edge -> crack DOWN the exposed cliff wall face and terminate!
                        Vec3 cliffNormal = computeWallNormal(nx, nz, curX, curZ);
                        Vec3 edge = snapToBlockFace(curX, curZ, nx, nz, cliffNormal.scale(-1.0));
                        if (Math.hypot(edge.x - curX, edge.z - curZ) > 0.015) {
                            this.surfaceSegs.add(new SurfaceCrackSeg(
                                    new Vec3(curX, curY, curZ), new Vec3(edge.x, curY, edge.z),
                                    new Vec3(0.0, 1.0, 0.0), w0, w0 * 0.85F, segDelay, fineTwig));
                        }
                        emitVerticalSideCrack(edge.x, curY, edge.z, curY - (1.4 + rng.nextDouble() * 1.4),
                                cliffNormal, w0 * 0.85F, w0 * 0.15F, segDelay + 0.15F, fineTwig, rng, false);
                        return;
                    }

                    double dy = nextY - curY;
                    if (Math.abs(dy) <= 0.08) {
                        // Smooth flat/top block surface!
                        this.surfaceSegs.add(new SurfaceCrackSeg(
                                new Vec3(curX, curY, curZ), new Vec3(nx, nextY, nz),
                                new Vec3(0.0, 1.0, 0.0), w0, w1, segDelay, fineTwig));
                    } else if (Math.abs(dy) <= 4.2) {
                        // Uneven block step UP or step DOWN -> crack flush across top face, then DOWN/UP the vertical block side face!
                        Vec3 stepNormal = dy > 0.0
                                ? computeWallNormal(curX, curZ, nx, nz)   // rising step: side face faces back toward cur
                                : computeWallNormal(nx, nz, curX, curZ);  // dropping ledge: side face faces forward toward next
                        Vec3 boundary = snapToBlockFace(curX, curZ, nx, nz, dy > 0.0 ? stepNormal : stepNormal.scale(-1.0));
                        // 1. Horizontal reach to block edge
                        if (Math.hypot(boundary.x - curX, boundary.z - curZ) > 0.015) {
                            this.surfaceSegs.add(new SurfaceCrackSeg(
                                    new Vec3(curX, curY, curZ), new Vec3(boundary.x, curY, boundary.z),
                                    new Vec3(0.0, 1.0, 0.0), w0, (w0 + w1) * 0.5F, segDelay, fineTwig));
                        }
                        // 2. Vertical crack etched flush into the block's vertical side face!
                        emitVerticalSideCrack(boundary.x, curY, boundary.z, nextY,
                                stepNormal, (w0 + w1) * 0.5F, (w0 + w1) * 0.5F, segDelay + 0.15F, fineTwig, rng, false);
                        // 3. Horizontal continuation onto the new block top face
                        if (Math.hypot(nx - boundary.x, nz - boundary.z) > 0.015) {
                            this.surfaceSegs.add(new SurfaceCrackSeg(
                                    new Vec3(boundary.x, nextY, boundary.z), new Vec3(nx, nextY, nz),
                                    new Vec3(0.0, 1.0, 0.0), (w0 + w1) * 0.5F, w1, segDelay + 0.25F, fineTwig));
                        }
                    } else {
                        // Sheer cliff / void edge -> crack down the exposed cliff side face and stop (never float over air!)
                        Vec3 cliffNormal = computeWallNormal(nx, nz, curX, curZ);
                        Vec3 edge = snapToBlockFace(curX, curZ, nx, nz, cliffNormal.scale(-1.0));
                        this.surfaceSegs.add(new SurfaceCrackSeg(
                                new Vec3(curX, curY, curZ), new Vec3(edge.x, curY, edge.z),
                                new Vec3(0.0, 1.0, 0.0), w0, w0 * 0.8F, segDelay, fineTwig));
                        emitVerticalSideCrack(edge.x, curY, edge.z, curY - (1.4 + rng.nextDouble() * 1.4),
                                cliffNormal, w0 * 0.8F, w0 * 0.15F, segDelay + 0.2F, fineTwig, rng, false);
                        return;
                    }
                    curX = nx;
                    curZ = nz;
                    curY = nextY;
                }
            }
        }

        private void emitVerticalSideCrack(double bx, double yFrom, double bz, double yTo,
                                           Vec3 wallNormal, float wStart, float wEnd, float delay,
                                           boolean fineTwig, Random rng, boolean addWallFork) {
            double span = Math.abs(yTo - yFrom);
            int vSegs = span >= 1.2 ? 4 : (span >= 0.55 ? 2 : 1);
            // Horizontal tangent along the vertical block side face
            double tx = -wallNormal.z;
            double tz = wallNormal.x;
            Vec3 prev = new Vec3(bx, yFrom, bz);
            for (int i = 1; i <= vSegs; i++) {
                float u = i / (float) vSegs;
                double y = Mth.lerp(u, yFrom, yTo);
                double lateralJit = (i == vSegs && !addWallFork) ? 0.0 : (rng.nextDouble() - 0.5) * 0.22;
                Vec3 next = new Vec3(bx + tx * lateralJit, y, bz + tz * lateralJit);
                float wa = Mth.lerp((i - 1) / (float) vSegs, wStart, wEnd);
                float wb = Mth.lerp(u, wStart, wEnd);
                this.surfaceSegs.add(new SurfaceCrackSeg(prev, next, wallNormal, wa, wb, delay + u * 0.5F, fineTwig));
                // Optional crisp side-branch splitting diagonally across a tall vertical wall face!
                if (addWallFork && i == 2) {
                    double forkDir = rng.nextBoolean() ? 1.0 : -1.0;
                    Vec3 forkMid = next.add(tx * forkDir * (0.35 + rng.nextDouble() * 0.35), 0.32 + rng.nextDouble() * 0.35, tz * forkDir * (0.35 + rng.nextDouble() * 0.35));
                    Vec3 forkEnd = forkMid.add(tx * forkDir * 0.35, 0.28 + rng.nextDouble() * 0.3, tz * forkDir * 0.35);
                    this.surfaceSegs.add(new SurfaceCrackSeg(next, forkMid, wallNormal, wb * 0.72F, wb * 0.45F, delay + 0.6F, true));
                    this.surfaceSegs.add(new SurfaceCrackSeg(forkMid, forkEnd, wallNormal, wb * 0.45F, wb * 0.15F, delay + 0.9F, true));
                }
                prev = next;
            }
        }

        /**
         * Wider initial surface finder for branch origins on hilly/terraced terrain (scans +-8 blocks around origin Y).
         */
        private static double sampleStartSurfaceY(ClientLevel level, double wx, double wz, double hintY) {
            double direct = sampleSurfaceY(level, wx, wz, hintY);
            if (Double.isFinite(direct)) {
                return direct;
            }
            int bx = Mth.floor(wx);
            int bz = Mth.floor(wz);
            int baseBy = Mth.floor(hintY - 0.05);
            BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
            for (int dist = 1; dist <= 8; dist++) {
                for (int sign : new int[]{1, -1}) {
                    int by = baseBy + sign * dist;
                    cur.set(bx, by, bz);
                    above.set(bx, by + 1, bz);
                    BlockState bs = level.getBlockState(cur);
                    if (isCrackableSolid(level, cur, bs) && !isCrackableSolid(level, above, level.getBlockState(above))) {
                        return by + bs.getCollisionShape(level, cur).max(Direction.Axis.Y);
                    }
                }
            }
            return Double.NaN;
        }

        /**
         * Scans live ClientLevel blocks around hintY to find exact collision-box top height (handles full blocks,
         * slabs, stairs, pillars, uneven hills, overhanging roofs).
         * Returns POSITIVE_INFINITY if hitting a tall vertical wall, NEGATIVE_INFINITY if stepping over a sheer drop/void.
         */
        private static double sampleSurfaceY(ClientLevel level, double wx, double wz, double hintY) {
            int bx = Mth.floor(wx);
            int bz = Mth.floor(wz);
            int startBy = Mth.floor(hintY - 0.05);
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(bx, startBy, bz);

            // Check whether the block right above startBy is solid (meaning we stepped UP into terrain/wall!)
            BlockPos.MutableBlockPos probeAbove = new BlockPos.MutableBlockPos(bx, startBy + 1, bz);
            BlockState aboveState = level.getBlockState(probeAbove);
            if (isCrackableSolid(level, probeAbove, aboveState)) {
                // Scan upward to find the top of this raised block / stair / hill (up to +4 blocks)
                for (int dy = 1; dy <= 4; dy++) {
                    cursor.set(bx, startBy + dy, bz);
                    BlockState bs = level.getBlockState(cursor);
                    if (!isCrackableSolid(level, cursor, bs)) {
                        cursor.set(bx, startBy + dy - 1, bz);
                        BlockState solidBelow = level.getBlockState(cursor);
                        return cursor.getY() + solidBelow.getCollisionShape(level, cursor).max(Direction.Axis.Y);
                    }
                }
                return Double.POSITIVE_INFINITY; // Tall vertical wall or pillar!
            }

            // Otherwise scan downward from startBy to find the topmost solid surface below!
            for (int dy = 0; dy >= -6; dy--) {
                cursor.set(bx, startBy + dy, bz);
                BlockState bs = level.getBlockState(cursor);
                if (isCrackableSolid(level, cursor, bs)) {
                    VoxelShape shape = bs.getCollisionShape(level, cursor);
                    return cursor.getY() + shape.max(Direction.Axis.Y);
                }
            }
            return Double.NEGATIVE_INFINITY; // Sheer void / deep drop!
        }

        private static boolean isCrackableSolid(ClientLevel level, BlockPos pos, BlockState state) {
            if (state.isAir() || !state.getFluidState().isEmpty()) {
                return false;
            }
            return !state.getCollisionShape(level, pos).isEmpty();
        }

        private static Vec3 computeWallNormal(double fromX, double fromZ, double toX, double toZ) {
            int bfx = Mth.floor(fromX), bfz = Mth.floor(fromZ);
            int btx = Mth.floor(toX), btz = Mth.floor(toZ);
            int dx = btx - bfx;
            int dz = btz - bfz;
            if (dx != 0 && dz == 0) {
                return new Vec3(-Math.signum(dx), 0.0, 0.0);
            }
            if (dz != 0 && dx == 0) {
                return new Vec3(0.0, 0.0, -Math.signum(dz));
            }
            double rdx = toX - fromX;
            double rdz = toZ - fromZ;
            if (Math.abs(rdx) >= Math.abs(rdz)) {
                return new Vec3(rdx >= 0.0 ? -1.0 : 1.0, 0.0, 0.0);
            }
            return new Vec3(0.0, 0.0, rdz >= 0.0 ? -1.0 : 1.0);
        }

        private static Vec3 snapToBlockFace(double fromX, double fromZ, double toX, double toZ, Vec3 faceNormalTowardFrom) {
            if (Math.abs(faceNormalTowardFrom.x) > 0.5) {
                int targetBx = Mth.floor(toX);
                double planeX = faceNormalTowardFrom.x < 0.0 ? targetBx : (targetBx + 1.0);
                double denom = toX - fromX;
                double t = Math.abs(denom) > 1.0e-5 ? Mth.clamp((planeX - fromX) / denom, 0.0, 1.0) : 0.5;
                return new Vec3(planeX, 0.0, Mth.lerp(t, fromZ, toZ));
            } else {
                int targetBz = Mth.floor(toZ);
                double planeZ = faceNormalTowardFrom.z < 0.0 ? targetBz : (targetBz + 1.0);
                double denom = toZ - fromZ;
                double t = Math.abs(denom) > 1.0e-5 ? Mth.clamp((planeZ - fromZ) / denom, 0.0, 1.0) : 0.5;
                return new Vec3(Mth.lerp(t, fromX, toX), 0.0, planeZ);
            }
        }

        private static void addBranchTree(List<FissurePath> out, Vec3 start, double ang, float totalLen,
                                          float startW, int depth, float startDelay, Random rng) {
            int segs = switch (depth) {
                case 0 -> 10 + rng.nextInt(3);
                case 1 -> 5 + rng.nextInt(2);
                case 2 -> 3 + rng.nextInt(2);
                default -> 2 + rng.nextInt(2);
            };
            FissurePath path = buildJaggedPath(start, ang, totalLen, startW, depth, segs, startDelay, rng);
            out.add(path);

            if (depth == 0) {
                int childCount = 6 + rng.nextInt(2);
                for (int c = 0; c < childCount; c++) {
                    int idx = Math.max(1, Math.min(path.pts.size() - 2,
                            Math.round(((c + 0.85F) / (childCount + 0.7F)) * (path.pts.size() - 1))));
                    Vec3 forkStart = path.pts.get(idx);
                    double sideSign = (c % 2 == 0) ? 1.0 : -1.0;
                    double forkAng = ang + sideSign * (0.34 + rng.nextDouble() * 0.58);
                    float childLen = totalLen * (0.21F + rng.nextFloat() * 0.21F);
                    addBranchTree(out, forkStart, forkAng, childLen, startW * 0.62F, 1, path.forkDelay(idx), rng);
                }
            } else if (depth == 1) {
                int subCount = 3 + (rng.nextFloat() < 0.35F ? 1 : 0);
                for (int c = 0; c < subCount; c++) {
                    int idx = Math.max(1, Math.min(path.pts.size() - 2,
                            Math.round(((c + 0.8F) / (subCount + 0.6F)) * (path.pts.size() - 1))));
                    Vec3 subStart = path.pts.get(idx);
                    double sideSign = (c % 2 == 0) ? 1.0 : -1.0;
                    double subAng = ang + sideSign * (0.38 + rng.nextDouble() * 0.64);
                    float subLen = totalLen * (0.28F + rng.nextFloat() * 0.24F);
                    addBranchTree(out, subStart, subAng, subLen, startW * 0.64F, 2, path.forkDelay(idx), rng);
                }
            } else if (depth == 2) {
                int microCount = 1 + (rng.nextFloat() < 0.50F ? 1 : 0);
                for (int c = 0; c < microCount; c++) {
                    int idx = Math.max(1, Math.min(path.pts.size() - 2, 1 + rng.nextInt(Math.max(1, path.pts.size() - 2))));
                    Vec3 microStart = path.pts.get(idx);
                    double sideSign = (c == 0) ? (rng.nextBoolean() ? 1.0 : -1.0) : -1.0;
                    double microAng = ang + sideSign * (0.42 + rng.nextDouble() * 0.66);
                    float microLen = totalLen * (0.32F + rng.nextFloat() * 0.26F);
                    addBranchTree(out, microStart, microAng, microLen, startW * 0.68F, 3, path.forkDelay(idx), rng);
                }
            }
        }

        private static FissurePath buildJaggedPath(Vec3 start, double ang, float totalLen, float startW,
                                                   int depth, int segs, float startDelay, Random rng) {
            List<Vec3> pts = new ArrayList<>(segs + 1);
            pts.add(start);
            double curX = start.x;
            double curZ = start.z;
            double dirX = Math.cos(ang);
            double dirZ = Math.sin(ang);
            double perpX = -dirZ;
            double perpZ = dirX;
            double stepLen = totalLen / segs;

            for (int s = 1; s <= segs; s++) {
                double jitter = (s == segs) ? 0.0 : (rng.nextDouble() - 0.5) * stepLen * 1.12;
                curX += dirX * stepLen + perpX * jitter;
                curZ += dirZ * stepLen + perpZ * jitter;
                pts.add(new Vec3(curX, start.y, curZ));
            }
            return new FissurePath(pts, startW, depth, startDelay);
        }

        void tickEmbers(ClientLevel level) {
            float prog = this.age / (float) this.duration;
            if (prog > 0.88F || this.surfaceSegs.isEmpty()) {
                return;
            }
            RandomSource rand = level.random;
            int count = (prog < 0.35F) ? 5 : 2;
            for (int i = 0; i < count; i++) {
                SurfaceCrackSeg seg = this.surfaceSegs.get(rand.nextInt(this.surfaceSegs.size()));
                if (age < seg.revealDelay) continue;
                Vec3 pt = origin.add(seg.a.lerp(seg.b, rand.nextDouble())).add(seg.normal.scale(0.08));
                level.addParticle(CRACK_GOLD_EMBER,
                        pt.x + (rand.nextDouble() - 0.5) * 0.16,
                        pt.y + 0.06,
                        pt.z + (rand.nextDouble() - 0.5) * 0.16,
                        seg.normal.x * 0.04 + (rand.nextDouble() - 0.5) * 0.02,
                        0.05 + rand.nextDouble() * 0.08,
                        seg.normal.z * 0.04 + (rand.nextDouble() - 0.5) * 0.02);
            }
        }

        void render(VertexConsumer vc, Matrix4f m, float partialTick) {
            float prog = Mth.clamp((this.age + partialTick) / this.duration, 0.0F, 1.0F);
            float fade = prog < 0.62F
                    ? 1.0F
                    : (float) Math.pow(1.0F - (prog - 0.62F) / 0.38F, 1.45);
            float emberPulse = 0.88F + 0.12F * (float) Math.sin((this.age + partialTick) * 0.18F);
            float alpha = fade * emberPulse;
            if (alpha <= 0.01F) {
                return;
            }
            float curTime = this.age + partialTick;

            // Draw every terrain-projected block-top & block-side crack ribbon flush against its exact block face!
            for (SurfaceCrackSeg seg : this.surfaceSegs) {
                if (curTime < seg.revealDelay) continue;
                float segReveal = Mth.clamp((curTime - seg.revealDelay) / 1.4F, 0.0F, 1.0F);
                Vec3 endPt = segReveal < 0.999F ? seg.a.lerp(seg.b, segReveal) : seg.b;
                drawSurfaceStrip(vc, m, seg.a, endPt, seg.normal, seg.side, 0.013F,
                        seg.w0, seg.w1, 1, 0.76F, 0.07F, alpha * (seg.fineTwig ? 0.78F : 0.94F));
                if (!seg.fineTwig) {
                    drawSurfaceStrip(vc, m, seg.a, endPt, seg.normal, seg.side, 0.016F,
                            seg.w0 * 0.36F, seg.w1 * 0.36F, 1, 0.93F, 0.40F, alpha * 0.78F);
                }
            }
        }

        private static void drawSurfaceStrip(VertexConsumer vc, Matrix4f m, Vec3 p0, Vec3 p1,
                                             Vec3 normal, Vec3 side, float lift, float w0, float w1,
                                             float r, float g, float b, float a) {
            double lx = normal.x * lift;
            double ly = normal.y * lift;
            double lz = normal.z * lift;
            vc.vertex(m, (float) (p0.x + lx - side.x * w0), (float) (p0.y + ly - side.y * w0), (float) (p0.z + lz - side.z * w0)).color(r, g, b, a).endVertex();
            vc.vertex(m, (float) (p0.x + lx + side.x * w0), (float) (p0.y + ly + side.y * w0), (float) (p0.z + lz + side.z * w0)).color(r, g, b, a).endVertex();
            vc.vertex(m, (float) (p1.x + lx + side.x * w1), (float) (p1.y + ly + side.y * w1), (float) (p1.z + lz + side.z * w1)).color(r, g, b, a * 0.86F).endVertex();
            vc.vertex(m, (float) (p1.x + lx - side.x * w1), (float) (p1.y + ly - side.y * w1), (float) (p1.z + lz - side.z * w1)).color(r, g, b, a * 0.86F).endVertex();
        }

        private record FissurePath(List<Vec3> pts, float baseWidth, int depth, float startDelay) {
            float revealTicks() {
                return depth == 0 ? 7 : 2;
            }

            float forkDelay(int index) {
                // The parent ribbon needs 1.4 ticks to reach its far end.
                return startDelay + revealTicks() * index / (pts.size() - 1) + 1.4F;
            }
        }
        private record SurfaceCrackSeg(Vec3 a, Vec3 b, Vec3 normal, float w0, float w1, float revealDelay,
                                       boolean fineTwig, Vec3 side) {
            SurfaceCrackSeg(Vec3 a, Vec3 b, Vec3 normal, float w0, float w1, float delay, boolean fine) {
                this(a, b, normal, w0, w1, delay, fine, b.subtract(a).cross(normal).normalize());
            }

            SurfaceCrackSeg relativeTo(Vec3 origin) {
                return new SurfaceCrackSeg(a.subtract(origin), b.subtract(origin), normal, w0, w1, revealDelay, fineTwig, side);
            }
        }
    }

    private static final class ExcaliburChargeHum extends AbstractTickableSoundInstance {
        private final RemasteredValkyrieQueenEntity queen;

        ExcaliburChargeHum(RemasteredValkyrieQueenEntity queen) {
            super(ModRegistries.QUEEN_CHARGE.get(), queen.getSoundSource(), SoundInstance.createUnseededRandom());
            this.queen = queen;
            this.looping = true;
            // A fixed range lets the volume rise without widening the audible area mid-charge.
            this.attenuation = Attenuation.NONE;
            tick();
        }

        boolean isCharging(Minecraft mc) {
            return mc.level == this.queen.level() && this.queen.isAlive() && !this.queen.isSilent()
                    && this.queen.isBossFight() && "excalibur_ult".equals(this.queen.getActiveActionId())
                    && this.queen.getActiveActionStage() == BossAction.ActionStage.WINDUP;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (!isCharging(mc)) {
                stop();
                return;
            }

            this.x = this.queen.getX();
            this.y = this.queen.getY() + 1.8;
            this.z = this.queen.getZ();
            float progress = Mth.inverseLerp((float) this.queen.getActiveActionTick(),
                    RemasteredValkyrieQueenEntity.EXCALIBUR_BEAM_START_TICK, RemasteredValkyrieQueenEntity.EXCALIBUR_WINDUP);
            progress = Mth.clamp(progress, 0.0F, 1.0F);
            double distance = Math.sqrt(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(this.x, this.y, this.z));
            float distanceGain = (float) Mth.clamp((44.0 - distance) / 38.0, 0.0, 1.0);
            this.volume = distanceGain * Mth.lerp(progress, 0.46F, 1.0F);
            this.pitch = Mth.lerp(progress * progress, 0.83F, 1.48F);
        }
    }

    // --- Whimravager-faithful EnergyStreak & EnergyFlare client primitives ---

    private static final class ChargeFxState {
        int lastTick = -1;
        boolean calmEntered = false;
        Vec3 lastTrailTip = null;
    }

    private enum StreakMode { HOMING, BALLISTIC, SEGMENT }

    private static final class ChargeStreak {
        final StreakMode mode;
        final int maxAge;
        final float width;
        final float stretch;
        final float r, g, b, maxAlpha;
        final boolean thinOut;

        int age;
        double x, y, z;
        double xo, yo, zo;
        double vx, vy, vz, drag;
        Supplier<Vec3> target;
        BooleanSupplier alive;
        Vector3d offset;
        Vector3d swirlAxis;
        double swirl;
        Vec3 segTail, segHead;

        private ChargeStreak(StreakMode mode, double x, double y, double z, int maxAge, float width,
                             float stretch, boolean thinOut, float r, float g, float b, float maxAlpha) {
            this.mode = mode;
            this.x = this.xo = x;
            this.y = this.yo = y;
            this.z = this.zo = z;
            this.maxAge = Math.max(1, maxAge);
            this.width = width;
            this.stretch = stretch;
            this.thinOut = thinOut;
            this.r = r;
            this.g = g;
            this.b = b;
            this.maxAlpha = maxAlpha;
        }

        static ChargeStreak homing(Supplier<Vec3> target, BooleanSupplier alive, Vec3 offset, Vec3 axis,
                                   double swirl, int life, float width, float stretch,
                                   float r, float g, float b, float alpha) {
            Vec3 start = target.get().add(offset);
            ChargeStreak s = new ChargeStreak(StreakMode.HOMING, start.x, start.y, start.z, life, width, stretch, false, r, g, b, alpha);
            s.target = target;
            s.alive = alive;
            s.offset = new Vector3d(offset.x, offset.y, offset.z);
            s.swirlAxis = new Vector3d(axis.x, axis.y, axis.z).normalize();
            s.swirl = swirl;
            return s;
        }

        static ChargeStreak ballistic(Vec3 pos, Vec3 vel, double drag, int life, float width,
                                      float r, float g, float b, float alpha) {
            ChargeStreak s = new ChargeStreak(StreakMode.BALLISTIC, pos.x, pos.y, pos.z, life, width, 1.0F, true, r, g, b, alpha);
            s.vx = vel.x;
            s.vy = vel.y;
            s.vz = vel.z;
            s.drag = drag;
            return s;
        }

        static ChargeStreak segment(Vec3 tail, Vec3 head, int life, float width,
                                    float r, float g, float b, float alpha) {
            ChargeStreak s = new ChargeStreak(StreakMode.SEGMENT, head.x, head.y, head.z, life, width, 1.0F, true, r, g, b, alpha);
            s.segTail = tail;
            s.segHead = head;
            return s;
        }

        boolean tick() {
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            if (++this.age >= this.maxAge) {
                return false;
            }
            switch (this.mode) {
                case HOMING -> {
                    if (this.alive != null && !this.alive.getAsBoolean()) {
                        return false;
                    }
                    double t = this.age / (double) this.maxAge;
                    double radial = 1.0 - t * t;
                    Vector3d cur = new Vector3d(this.offset)
                            .rotateAxis(this.swirl * t, this.swirlAxis.x, this.swirlAxis.y, this.swirlAxis.z)
                            .mul(radial);
                    Vec3 tgt = this.target.get();
                    this.x = tgt.x + cur.x;
                    this.y = tgt.y + cur.y;
                    this.z = tgt.z + cur.z;
                }
                case BALLISTIC -> {
                    this.x += this.vx;
                    this.y += this.vy;
                    this.z += this.vz;
                    this.vx *= this.drag;
                    this.vy *= this.drag;
                    this.vz *= this.drag;
                }
                case SEGMENT -> {}
            }
            return true;
        }

        void emitQuad(BufferBuilder bb, Matrix4f mat, Vec3 cam, float pt) {
            float lifeFrac = Mth.clamp((this.age + pt) / this.maxAge, 0.0F, 1.0F);
            float halfW = this.width * 0.5F * (this.thinOut ? (1.0F - lifeFrac) : 1.0F);
            if (halfW <= 0.002F) {
                return;
            }
            float fadeIn = this.mode == StreakMode.HOMING ? Mth.clamp((this.age + pt) * 0.5F, 0.0F, 1.0F) : 1.0F;
            float fadeOut = this.thinOut ? (1.0F - lifeFrac * lifeFrac) : 1.0F;
            float alpha = this.maxAlpha * fadeIn * fadeOut;
            if (alpha <= 0.01F) {
                return;
            }

            Vector3f head;
            Vector3f tail;
            if (this.mode == StreakMode.SEGMENT) {
                head = new Vector3f((float) (this.segHead.x - cam.x), (float) (this.segHead.y - cam.y), (float) (this.segHead.z - cam.z));
                tail = new Vector3f((float) (this.segTail.x - cam.x), (float) (this.segTail.y - cam.y), (float) (this.segTail.z - cam.z));
            } else {
                head = new Vector3f(
                        (float) (Mth.lerp(pt, this.xo, this.x) - cam.x),
                        (float) (Mth.lerp(pt, this.yo, this.y) - cam.y),
                        (float) (Mth.lerp(pt, this.zo, this.z) - cam.z));
                Vector3f delta = new Vector3f((float) (this.x - this.xo), (float) (this.y - this.yo), (float) (this.z - this.zo));
                tail = new Vector3f(head).sub(delta.mul(this.stretch));
            }

            Vector3f seg = new Vector3f(head).sub(tail);
            float len = seg.length();
            Vector3f toCam = new Vector3f(head).add(tail).mul(-0.5F);
            if (len < halfW * 2.0F) {
                Vector3f fallbackUp = Math.abs(toCam.y) > 0.9F * toCam.length()
                        ? new Vector3f(1.0F, 0.0F, 0.0F)
                        : new Vector3f(0.0F, 1.0F, 0.0F);
                seg = len > 1.0e-4F ? seg.normalize() : new Vector3f(fallbackUp).cross(toCam).normalize();
                if (!Float.isFinite(seg.x)) {
                    seg.set(0.0F, 1.0F, 0.0F);
                }
                Vector3f mid = new Vector3f(head).add(tail).mul(0.5F);
                head = new Vector3f(mid).add(new Vector3f(seg).mul(halfW));
                tail = new Vector3f(mid).sub(new Vector3f(seg).mul(halfW));
                seg = new Vector3f(head).sub(tail);
            }

            Vector3f side = new Vector3f(seg).cross(toCam);
            if (side.lengthSquared() < 1.0e-8F) {
                return;
            }
            side.normalize(halfW);

            Vector3f v0 = new Vector3f(tail).sub(side);
            Vector3f v1 = new Vector3f(tail).add(side);
            Vector3f v2 = new Vector3f(head).add(side);
            Vector3f v3 = new Vector3f(head).sub(side);

            bb.vertex(mat, v0.x, v0.y, v0.z).uv(0.0F, 1.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, v1.x, v1.y, v1.z).uv(1.0F, 1.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, v2.x, v2.y, v2.z).uv(1.0F, 0.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, v3.x, v3.y, v3.z).uv(0.0F, 0.0F).color(this.r, this.g, this.b, alpha).endVertex();
        }
    }

    private static final class ChargeFlare {
        final boolean isStar;
        final int maxAge;
        final float startSize, endSize;
        final Supplier<Vec3> anchor;
        final float flicker;
        final boolean fadeOut;
        final float r, g, b, maxAlpha;
        final RandomSource rand;

        int age;
        double x, y, z;
        double xo, yo, zo;
        float flickerFactor = 1.0F;

        private ChargeFlare(boolean isStar, Vec3 pos, int maxAge, float startSize, float endSize,
                            Supplier<Vec3> anchor, float flicker, boolean fadeOut,
                            float r, float g, float b, float maxAlpha, RandomSource rand) {
            this.isStar = isStar;
            this.x = this.xo = pos.x;
            this.y = this.yo = pos.y;
            this.z = this.zo = pos.z;
            this.maxAge = Math.max(1, maxAge);
            this.startSize = startSize;
            this.endSize = endSize;
            this.anchor = anchor;
            this.flicker = flicker;
            this.fadeOut = fadeOut;
            this.r = r;
            this.g = g;
            this.b = b;
            this.maxAlpha = maxAlpha;
            this.rand = rand;
            if (flicker > 0.0F) {
                this.flickerFactor = 1.0F + flicker * (rand.nextFloat() * 2.0F - 1.0F);
            }
        }

        static ChargeFlare glow(Vec3 pos, int life, float s0, float s1, Supplier<Vec3> anchor, float flicker,
                                boolean fadeOut, float r, float g, float b, float alpha, RandomSource rand) {
            return new ChargeFlare(false, pos, life, s0, s1, anchor, flicker, fadeOut, r, g, b, alpha, rand);
        }

        static ChargeFlare star(Vec3 pos, int life, float s0, float s1, Supplier<Vec3> anchor, float flicker,
                                boolean fadeOut, float r, float g, float b, float alpha, RandomSource rand) {
            return new ChargeFlare(true, pos, life, s0, s1, anchor, flicker, fadeOut, r, g, b, alpha, rand);
        }

        boolean tick() {
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            if (++this.age >= this.maxAge) {
                return false;
            }
            if (this.anchor != null) {
                Vec3 a = this.anchor.get();
                this.x = a.x;
                this.y = a.y;
                this.z = a.z;
                if (this.age == 1) {
                    this.xo = a.x;
                    this.yo = a.y;
                    this.zo = a.z;
                }
            }
            if (this.flicker > 0.0F) {
                this.flickerFactor = 1.0F + this.flicker * (this.rand.nextFloat() * 2.0F - 1.0F);
            }
            return true;
        }

        void emitQuad(BufferBuilder bb, Matrix4f mat, Vec3 cam, Vector3f rightVec, Vector3f upVec, float pt) {
            float lifeFrac = Mth.clamp((this.age + pt) / this.maxAge, 0.0F, 1.0F);
            float alpha = this.fadeOut ? this.maxAlpha * (1.0F - lifeFrac * lifeFrac) : this.maxAlpha;
            float size = Mth.lerp(lifeFrac, this.startSize, this.endSize) * this.flickerFactor;
            if (size <= 0.005F || alpha <= 0.01F) {
                return;
            }
            float cx = (float) (Mth.lerp(pt, this.xo, this.x) - cam.x);
            float cy = (float) (Mth.lerp(pt, this.yo, this.y) - cam.y);
            float cz = (float) (Mth.lerp(pt, this.zo, this.z) - cam.z);

            float rx = rightVec.x * size, ry = rightVec.y * size, rz = rightVec.z * size;
            float ux = upVec.x * size, uy = upVec.y * size, uz = upVec.z * size;

            bb.vertex(mat, cx - rx - ux, cy - ry - uy, cz - rz - uz).uv(0.0F, 1.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, cx + rx - ux, cy + ry - uy, cz + rz - uz).uv(1.0F, 1.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, cx + rx + ux, cy + ry + uy, cz + rz + uz).uv(1.0F, 0.0F).color(this.r, this.g, this.b, alpha).endVertex();
            bb.vertex(mat, cx - rx + ux, cy - ry + uy, cz - rz + uz).uv(0.0F, 0.0F).color(this.r, this.g, this.b, alpha).endVertex();
        }
    }

    private static final class ExcaliburSlashFx {
        final Vec3 origin;
        final Vec3 forward;
        final float radius;
        final int duration;
        int age;

        ExcaliburSlashFx(Vec3 origin, Vec3 forward, float radius, int duration) {
            this.origin = origin;
            this.forward = forward;
            this.radius = radius;
            this.duration = duration;
        }
    }

    // --- Skill 6 (Cross Sanctum Pillars): Terrain-conforming golden grid lines + towering vertical radiant light walls ---

    private static final class CrossSanctumFx {
        final List<List<Vec3>> lanePolylines = new ArrayList<>();
        final int warnTicks;
        final int duration;
        int age;

        CrossSanctumFx(ClientLevel level, Vec3 center, double angleRad, double spacing,
                       int warnTicks, float halfLen, int duration) {
            this.warnTicks = Math.max(4, warnTicks);
            this.duration = duration;

            double[] axisAngles = {angleRad, angleRad + Math.PI * 0.5};
            double[] offsets = {-spacing, 0.0, spacing};
            int steps = Math.max(12, Mth.ceil((halfLen * 2.0) / 1.15));

            for (double ang : axisAngles) {
                double dx = Math.cos(ang);
                double dz = Math.sin(ang);
                double px = -dz;
                double pz = dx;
                for (double off : offsets) {
                    List<Vec3> poly = new ArrayList<>(steps + 1);
                    double lastY = center.y;
                    for (int s = 0; s <= steps; s++) {
                        double t = Mth.lerp(s / (double) steps, -halfLen, halfLen);
                        double wx = center.x + px * off + dx * t;
                        double wz = center.z + pz * off + dz * t;
                        double wy = lastY;
                        if (level != null) {
                            double sampled = GoldCrackFx.sampleStartSurfaceY(level, wx, wz, center.y);
                            if (Double.isFinite(sampled)) {
                                wy = sampled;
                                lastY = sampled;
                            }
                        }
                        poly.add(new Vec3(wx, wy, wz));
                    }
                    this.lanePolylines.add(poly);
                }
            }
        }
    }

    private static void renderCrossSanctum(VertexConsumer vc, Matrix4f m, CrossSanctumFx fx, float pt) {
        float ageF = fx.age + pt;
        boolean erupted = ageF >= fx.warnTicks;

        if (!erupted) {
            // Telegraph phase: crisp shimmering slender golden filigree ground lanes tightening toward eruption!
            float p = Mth.clamp(ageF / fx.warnTicks, 0.0F, 1.0F);
            float pulse = 0.72F + 0.28F * Mth.sin(ageF * (0.45F + p * 0.75F));
            float outerW = Mth.lerp(p, 0.34F, 0.46F);
            float coreW = Mth.lerp(p, 0.06F, 0.14F);
            float alpha = Mth.clamp(ageF / 4.0F, 0.0F, 1.0F) * (0.55F + p * 0.45F) * pulse;

            for (List<Vec3> poly : fx.lanePolylines) {
                for (int i = 0; i < poly.size() - 1; i++) {
                    Vec3 a = poly.get(i);
                    Vec3 b = poly.get(i + 1);
                    Vec3 dir = new Vec3(b.x - a.x, 0.0, b.z - a.z);
                    if (dir.lengthSqr() < 1.0e-5) continue;
                    Vec3 side = new Vec3(-dir.z, 0.0, dir.x).normalize();

                    drawFlatQuad(vc, m, a.add(0, 0.04, 0), b.add(0, 0.04, 0), side.scale(outerW),
                            1.0F, 0.80F, 0.22F, alpha * 0.42F);
                    drawFlatQuad(vc, m, a.add(0, 0.06, 0), b.add(0, 0.06, 0), side.scale(coreW),
                            1.0F, 0.99F, 0.88F, alpha * 0.92F);
                }
            }
        } else {
            // Eruption phase: towering slim 7.5-block golden-white judgment light walls surging skyward!
            float eruptAge = ageF - fx.warnTicks;
            float eruptDur = Math.max(1.0F, fx.duration - fx.warnTicks);
            float ep = Mth.clamp(eruptAge / eruptDur, 0.0F, 1.0F);
            float rise = Mth.clamp(eruptAge / 3.0F, 0.0F, 1.0F);
            float fade = ep > 0.65F ? Mth.clamp((1.0F - ep) / 0.35F, 0.0F, 1.0F) : 1.0F;
            float wallH = 7.4F * (0.25F + 0.75F * rise);
            float flicker = 0.88F + 0.12F * Mth.sin(ageF * 1.65F);

            for (List<Vec3> poly : fx.lanePolylines) {
                for (int i = 0; i < poly.size() - 1; i++) {
                    Vec3 a = poly.get(i);
                    Vec3 b = poly.get(i + 1);
                    Vec3 dir = new Vec3(b.x - a.x, 0.0, b.z - a.z);
                    if (dir.lengthSqr() < 1.0e-5) continue;
                    Vec3 side = new Vec3(-dir.z, 0.0, dir.x).normalize();

                    drawFlatQuad(vc, m, a.add(0, 0.05, 0), b.add(0, 0.05, 0), side.scale(0.50),
                            1.0F, 0.86F, 0.32F, 0.78F * fade);

                    Vec3 sOut = side.scale(0.28);
                    drawVerticalSheet(vc, m, a.subtract(sOut), b.subtract(sOut), wallH,
                            1.0F, 0.82F, 0.22F, 0.44F * fade * flicker, 0.0F);
                    drawVerticalSheet(vc, m, a.add(sOut), b.add(sOut), wallH,
                            1.0F, 0.82F, 0.22F, 0.44F * fade * flicker, 0.0F);

                    drawVerticalSheet(vc, m, a, b, wallH * 0.92F,
                            1.0F, 0.99F, 0.90F, 0.88F * fade * flicker, 0.08F * fade);
                }
            }
        }
    }

    private static void drawFlatQuad(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 halfSide,
                                     float r, float g, float bl, float al) {
        vc.vertex(m, (float) (a.x - halfSide.x), (float) a.y, (float) (a.z - halfSide.z)).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) (a.x + halfSide.x), (float) a.y, (float) (a.z + halfSide.z)).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) (b.x + halfSide.x), (float) b.y, (float) (b.z + halfSide.z)).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) (b.x - halfSide.x), (float) b.y, (float) (b.z - halfSide.z)).color(r, g, bl, al).endVertex();
    }

    private static void drawVerticalSheet(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, float h,
                                          float r, float g, float bl, float aBot, float aTop) {
        vc.vertex(m, (float) a.x, (float) a.y + 0.04F, (float) a.z).color(r, g, bl, aBot).endVertex();
        vc.vertex(m, (float) b.x, (float) b.y + 0.04F, (float) b.z).color(r, g, bl, aBot).endVertex();
        vc.vertex(m, (float) b.x, (float) b.y + h, (float) b.z).color(r, g, bl, aTop).endVertex();
        vc.vertex(m, (float) a.x, (float) a.y + h, (float) a.z).color(r, g, bl, aTop).endVertex();

        vc.vertex(m, (float) b.x, (float) b.y + 0.04F, (float) b.z).color(r, g, bl, aBot).endVertex();
        vc.vertex(m, (float) a.x, (float) a.y + 0.04F, (float) a.z).color(r, g, bl, aBot).endVertex();
        vc.vertex(m, (float) a.x, (float) a.y + h, (float) a.z).color(r, g, bl, aTop).endVertex();
        vc.vertex(m, (float) b.x, (float) b.y + h, (float) b.z).color(r, g, bl, aTop).endVertex();
    }

    // --- Valkyrie Slash VFX (Uppercut Crescent, Aerial X-Slash, Giant Twin-Seraph X-Scar) ---

    private static final class ValkyrieSlashFx {
        final Vec3 origin;
        final Vec3 direction;
        final float radius;
        final int duration;
        final int style; // 0 = uppercut crescent, 1 = aerial X-slash, 2 = giant twin-seraph X scar
        final GuardEffect guardEffect;
        int age;

        ValkyrieSlashFx(Vec3 origin, Vec3 direction, float radius, int duration, int style, GuardEffect guardEffect) {
            this.origin = origin;
            this.direction = direction;
            this.radius = radius;
            this.duration = duration;
            this.style = style;
            this.guardEffect = guardEffect;
        }
    }

    private static void renderValkyrieSlash(VertexConsumer vc, Matrix4f m, ValkyrieSlashFx fx, float pt) {
        float p = Mth.clamp((fx.age + pt) / fx.duration, 0.0F, 1.0F);
        float alpha = (1.0F - p * p);
        if (alpha <= 0.01F) return;

        Vec3 fwd = new Vec3(fx.direction.x, 0.0, fx.direction.z);
        if (fwd.lengthSqr() < 1.0e-5) fwd = new Vec3(0.0, 0.0, 1.0);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);

        if (fx.style == 0) {
            int segs = 14;
            float rOuter = fx.radius * (0.72F + p * 0.45F);
            float rInner = rOuter * (0.48F + p * 0.28F);
            Vec3 tiltUp = up.scale(0.92).add(right.scale(0.38)).normalize();

            for (int i = 0; i < segs; i++) {
                double a0 = Math.toRadians(-55.0 + (155.0 * i) / segs);
                double a1 = Math.toRadians(-55.0 + (155.0 * (i + 1)) / segs);
                float env0 = (float) Math.sin((i / (float) segs) * Math.PI);
                float env1 = (float) Math.sin(((i + 1) / (float) segs) * Math.PI);

                Vec3 d0 = fwd.scale(Math.cos(a0)).add(tiltUp.scale(Math.sin(a0)));
                Vec3 d1 = fwd.scale(Math.cos(a1)).add(tiltUp.scale(Math.sin(a1)));
                Vec3 out0 = fx.origin.add(d0.scale(rOuter));
                Vec3 out1 = fx.origin.add(d1.scale(rOuter));
                Vec3 in0 = fx.origin.add(d0.scale(rInner));
                Vec3 in1 = fx.origin.add(d1.scale(rInner));

                vc.vertex(m, (float) in0.x, (float) in0.y, (float) in0.z).color(1.0F, 0.84F, 0.24F, 0.0F).endVertex();
                vc.vertex(m, (float) out0.x, (float) out0.y, (float) out0.z).color(1.0F, 0.99F, 0.90F, alpha * env0 * 0.95F).endVertex();
                vc.vertex(m, (float) out1.x, (float) out1.y, (float) out1.z).color(1.0F, 0.99F, 0.90F, alpha * env1 * 0.95F).endVertex();
                vc.vertex(m, (float) in1.x, (float) in1.y, (float) in1.z).color(1.0F, 0.84F, 0.24F, 0.0F).endVertex();

                vc.vertex(m, (float) in1.x, (float) in1.y, (float) in1.z).color(1.0F, 0.84F, 0.24F, 0.0F).endVertex();
                vc.vertex(m, (float) out1.x, (float) out1.y, (float) out1.z).color(1.0F, 0.99F, 0.90F, alpha * env1 * 0.95F).endVertex();
                vc.vertex(m, (float) out0.x, (float) out0.y, (float) out0.z).color(1.0F, 0.99F, 0.90F, alpha * env0 * 0.95F).endVertex();
                vc.vertex(m, (float) in0.x, (float) in0.y, (float) in0.z).color(1.0F, 0.84F, 0.24F, 0.0F).endVertex();
            }
        } else {
            boolean giant = (fx.style == 2);
            float halfSpan = fx.radius * (giant ? (0.85F + p * 0.28F) : (0.70F + p * 0.35F));
            float bladeW = (giant ? 0.42F : 0.26F) * (1.0F - p * 0.55F);

            Vec3 diagA = giant
                    ? fwd.add(right).normalize()
                    : right.scale(0.75).add(up.scale(0.66)).normalize();
            Vec3 diagB = giant
                    ? fwd.subtract(right).normalize()
                    : right.scale(0.75).subtract(up.scale(0.66)).normalize();
            Vec3 crossAxis = giant ? up : fwd;

            drawCrossBladeBar(vc, m, fx.origin, diagA, crossAxis, halfSpan, bladeW, alpha);
            drawCrossBladeBar(vc, m, fx.origin, diagB, crossAxis, halfSpan, bladeW, alpha);
            if (giant) {
                drawCrossBladeBar(vc, m, fx.origin, up, fwd, halfSpan * 0.78F, bladeW * 0.85F, alpha * 0.88F);
            }
        }
    }

    private static void drawCrossBladeBar(VertexConsumer vc, Matrix4f m, Vec3 center, Vec3 axis, Vec3 normalAxis,
                                          float halfLen, float halfW, float alpha) {
        Vec3 a = center.subtract(axis.scale(halfLen));
        Vec3 b = center.add(axis.scale(halfLen));
        Vec3 perp1 = axis.cross(normalAxis);
        if (perp1.lengthSqr() < 1.0e-4) perp1 = new Vec3(0, 1, 0);
        perp1 = perp1.normalize();
        Vec3 perp2 = axis.cross(perp1).normalize();

        emitDiamondSlash(vc, m, a, center, b, perp1.scale(halfW * 1.9), 1.0F, 0.82F, 0.20F, alpha * 0.58F);
        emitDiamondSlash(vc, m, a, center, b, perp2.scale(halfW * 1.9), 1.0F, 0.82F, 0.20F, alpha * 0.58F);
        emitDiamondSlash(vc, m, a, center, b, perp1.scale(halfW * 0.72), 1.0F, 1.0F, 0.94F, alpha * 0.96F);
        emitDiamondSlash(vc, m, a, center, b, perp2.scale(halfW * 0.72), 1.0F, 1.0F, 0.94F, alpha * 0.96F);
    }

    private static void emitDiamondSlash(VertexConsumer vc, Matrix4f m, Vec3 tipA, Vec3 mid, Vec3 tipB, Vec3 halfOff,
                                         float r, float g, float bl, float al) {
        Vec3 mL = mid.subtract(halfOff);
        Vec3 mR = mid.add(halfOff);
        vc.vertex(m, (float) tipA.x, (float) tipA.y, (float) tipA.z).color(r, g, bl, 0.0F).endVertex();
        vc.vertex(m, (float) mL.x, (float) mL.y, (float) mL.z).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) tipB.x, (float) tipB.y, (float) tipB.z).color(r, g, bl, 0.0F).endVertex();
        vc.vertex(m, (float) mR.x, (float) mR.y, (float) mR.z).color(r, g, bl, al).endVertex();

        vc.vertex(m, (float) mR.x, (float) mR.y, (float) mR.z).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) tipB.x, (float) tipB.y, (float) tipB.z).color(r, g, bl, 0.0F).endVertex();
        vc.vertex(m, (float) mL.x, (float) mL.y, (float) mL.z).color(r, g, bl, al).endVertex();
        vc.vertex(m, (float) tipA.x, (float) tipA.y, (float) tipA.z).color(r, g, bl, 0.0F).endVertex();
    }
}
