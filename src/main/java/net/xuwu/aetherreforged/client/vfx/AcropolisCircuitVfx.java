package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static java.lang.Math.*;
import static net.xuwu.aetherreforged.worldgen.lunar.StarCircuit.*;

/**
 * Pure "The Illusioner" Shader-Powered VFX Engine for the Diamond Acropolis Scheme-A Trial Circuit:
 * <ul>
 *   <li><b>Sanctuary 3-Seal Rings &amp; Guide Beams</b>: Tilted gyroscopic razor {@code MODE_VECTOR_RING} seals
 *       with orbiting 4-pointed {@code MODE_STAR_FLARE} locks, plus flowing {@code MODE_SILK_RIBBON} guide rays
 *       toward every unlit node when right-clicked</li>
 *   <li><b>West Wing 4 Star Mirrors</b>: Floating 3D reflective {@code MODE_ASTRAL_MIRROR} + translucent
 *       {@code MODE_MOON_CUBE_OUTER} bezels dynamically bisecting incoming &amp; outgoing starlight beams,
 *       with spiraling {@code MODE_SILK_RIBBON} helical starlight conduits &amp; traveling photon flares</li>
 *   <li><b>East Wing Foundry Resonance</b>: Dual-layer shader node cube + 4 molten-gold hearth energy conduits</li>
 *   <li><b>North Pool Altar</b>: Floating dual-layer cosmic relic cube, concentric water-surface vector circles,
 *       and luminous spawn-rift rings during Wave 1 / Wave 2</li>
 *   <li><b>Grand City-Spanning Unlocking Spectacle</b>: 3 majestic parabolic starlight bridges arcing across
 *       the entire floating citadel through the Central Suspended Jewel into the Sanctuary Crown!</li>
 * </ul>
 * Executed inside {@link DaylightDomeRenderer#renderDomes}, inheriting 100% Vanilla + Iris/Oculus compatibility!
 */
public final class AcropolisCircuitVfx {
    private static final Vec3 EYE = Vec3.atCenterOf(RIFT).add(0, 1.22, 0);
    private static final Vec3 JEWEL = new Vec3(0.5, 39.0, -4.5);

    private static final float GOLD_R = 1.00F, GOLD_G = 0.82F, GOLD_B = 0.34F;
    private static final float CYAN_R = CataclysmLunarVfx.CYAN_R, CYAN_G = CataclysmLunarVfx.CYAN_G, CYAN_B = 1.00F;
    private static final float VIO_R  = CataclysmLunarVfx.MAGENTA_R, VIO_G  = CataclysmLunarVfx.MAGENTA_G, VIO_B  = 1.00F;

    private AcropolisCircuitVfx() {}

    public static void render(ClientLevel level, BlockPos origin, StarCircuit state,
                              Camera camera, float partialTick, PoseStack poseStack) {
        Vec3 cam = camera.getPosition();
        Vec3 base = Vec3.atLowerCornerOf(origin);
        Vec3 localEye = cam.subtract(base);
        double now = level.getGameTime() + (double) partialTick;
        float t = (float) ((now % 72000.0) * 0.05);

        Matrix4f cityMat = new Matrix4f(poseStack.last().pose())
                .translate((float) -localEye.x, (float) -localEye.y, (float) -localEye.z);

        List<Consumer<BufferBuilder>> mirrorDraws = new ArrayList<>();
        List<Consumer<BufferBuilder>> innerCubeDraws = new ArrayList<>();
        List<Consumer<BufferBuilder>> outerCubeDraws = new ArrayList<>();
        List<Consumer<BufferBuilder>> ringDraws = new ArrayList<>();
        List<Consumer<BufferBuilder>> ribbonDraws = new ArrayList<>();
        List<Consumer<BufferBuilder>> flareDraws = new ArrayList<>();

        int mask = state.active();
        double openAge = state.openedAt() < 0 ? 1000.0 : (now - state.openedAt());

        // 1. Sanctuary Rift 3-Seal Gyroscopic Rings & Guide Beams
        if (localEye.distanceToSqr(EYE) < 76.0 * 76.0 || state.guideUntil() > now) {
            for (int i = 0; i < 3; i++) {
                if ((mask & (1 << i)) != 0) continue;
                float r = i == 1 ? GOLD_R : (i == 0 ? CYAN_R : VIO_R);
                float g = i == 1 ? GOLD_G : (i == 0 ? CYAN_G : VIO_G);
                float b = i == 1 ? GOLD_B : (i == 0 ? CYAN_B : VIO_B);
                float yaw = (float) (Mth.TWO_PI * i / 3.0 + t * (i == 1 ? -0.58F : 0.44F));
                float tilt = 0.62F + 0.12F * i;
                float rad = 1.72F + 0.24F * i;
                float orbAng = t * (0.95F + i * 0.25F) + i * 2.1F;

                ringDraws.add(bb -> {
                    Matrix4f rm = new Matrix4f(cityMat)
                            .translate((float) EYE.x, (float) EYE.y, (float) EYE.z)
                            .rotateY(yaw).rotateX(tilt);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, rad, r, g, b, 0.94F);
                });
                flareDraws.add(bb -> {
                    Matrix4f rm = new Matrix4f(cityMat)
                            .translate((float) EYE.x, (float) EYE.y, (float) EYE.z)
                            .rotateY(yaw).rotateX(tilt);
                    for (int k = 0; k < 2; k++) {
                        float a = orbAng + k * Mth.PI;
                        LunarVoxelMeshes.starFlareBillboard(bb, rm, Mth.cos(a) * rad * 0.91F, 0.0F, Mth.sin(a) * rad * 0.91F,
                                0.44F, t * 1.4F + k, r, g, b, 0.96F);
                    }
                });

                if (state.guideUntil() > now) {
                    float alpha = (float) min(1.0, (state.guideUntil() - now) / 30.0) * 0.82F;
                    Vec3 dest = Vec3.atCenterOf(NODES.get(i));
                    if (i == 2) {
                        Vec3 landing = new Vec3(13.5, 30.6, 75.5);
                        Vec3 foot = new Vec3(13.5, 14.6, 58.5);
                        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, EYE, landing, 0.14F, r, g, b, alpha, t, false);
                        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, landing, foot, 0.16F, r, g, b, alpha, t + 0.3F, false);
                        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, foot, dest, 0.18F, r, g, b, alpha, t + 0.6F, false);
                        addStarFlare(flareDraws, cityMat, landing, 0.85F, t, r, g, b, alpha);
                    } else {
                        Vec3 turn = EYE.add(i == 0 ? -8 : 8, 1.2, -17);
                        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, EYE, turn, 0.15F, r, g, b, alpha, t, false);
                        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, turn, dest, 0.22F, r, g, b, alpha, t + 0.4F, false);
                        addStarFlare(flareDraws, cityMat, turn, 1.05F, t, r, g, b, alpha);
                    }
                }
            }
            if (state.open() && openAge >= 0.0 && openAge < 55.0) {
                float p = (float) (openAge / 55.0);
                float fade = 1.0F - p * p;
                float expandR = 1.2F + p * 9.5F;
                ringDraws.add(bb -> {
                    Matrix4f rm = new Matrix4f(cityMat).translate((float) EYE.x, (float) EYE.y, (float) EYE.z);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, expandR, GOLD_R, GOLD_G, GOLD_B, fade);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, expandR * 0.72F, CYAN_R, CYAN_G, CYAN_B, fade * 0.88F);
                });
                addStarFlare(flareDraws, cityMat, EYE, 3.6F * fade, t * 2.0F, GOLD_R, GOLD_G, GOLD_B, fade);
            }
        }

        // 2. West Wing 4 Floating Reflective Shader Star Mirrors & Skylight Refraction Beams
        if (localEye.distanceToSqr(Vec3.atCenterOf(WEST)) < 58.0 * 58.0) {
            queueWestMirrors(mirrorDraws, outerCubeDraws, ringDraws, ribbonDraws, flareDraws, cityMat, state, t);
        }

        // 3. North Pool Altar Dual-Layer Relic Cube, Mirror Pool Rings & Wave Rift Circles
        if (localEye.distanceToSqr(Vec3.atCenterOf(POOL)) < 54.0 * 54.0) {
            Vec3 c = Vec3.atCenterOf(POOL);
            boolean activeWave = state.poolWave() > 0;
            boolean northLit = (mask & 4) != 0;
            float cr = northLit ? GOLD_R : (activeWave ? VIO_R : CYAN_R);
            float cg = northLit ? GOLD_G : (activeWave ? VIO_G : CYAN_G);
            float cb = northLit ? GOLD_B : (activeWave ? VIO_B : CYAN_B);
            float bobY = (float) (c.y + 1.15 + 0.14 * sin(t * 2.2));

            innerCubeDraws.add(bb -> {
                Matrix4f im = new Matrix4f(cityMat).translate((float) c.x, bobY, (float) c.z)
                        .rotateY(t * 1.4F).rotateX(0.45F + t * 0.8F);
                LunarVoxelMeshes.voxelMoonCube(bb, im, 0.30F, cr * 0.65F, cg * 0.65F, cb * 0.95F, 0.98F);
            });
            outerCubeDraws.add(bb -> {
                Matrix4f om = new Matrix4f(cityMat).translate((float) c.x, bobY, (float) c.z)
                        .rotateY(-t * 1.0F).rotateZ(0.42F + t * 0.7F);
                LunarVoxelMeshes.voxelMoonCube(bb, om, 0.44F, cr, cg, cb, 0.90F);
            });
            ringDraws.add(bb -> {
                Matrix4f fm = new Matrix4f(cityMat).translate((float) c.x, (float) c.y + 0.08F, (float) c.z);
                LunarVoxelMeshes.vectorRingQuad(bb, fm, 1.85F, cr, cg, cb, 0.92F);
                LunarVoxelMeshes.vectorRingQuad(bb, fm, 1.20F, GOLD_R, GOLD_G, GOLD_B, 0.78F);
            });
            addStarFlare(flareDraws, cityMat, new Vec3(c.x, bobY, c.z), 0.72F, t, cr, cg, cb, 0.96F);

            if (activeWave) {
                double z = state.poolWave() == 1 ? 61.5 : 53.5;
                double xOff = state.poolWave() == 1 ? 4.0 : 3.0;
                for (int s : new int[]{-1, 1}) {
                    Vec3 sp = new Vec3(0.5 + s * xOff, 13.10, z);
                    ringDraws.add(bb -> {
                        Matrix4f sm = new Matrix4f(cityMat).translate((float) sp.x, (float) sp.y, (float) sp.z);
                        LunarVoxelMeshes.vectorRingQuad(bb, sm, 1.45F, VIO_R, VIO_G, VIO_B, 0.92F);
                        LunarVoxelMeshes.vectorRingQuad(bb, sm, 0.92F, CYAN_R, CYAN_G, CYAN_B, 0.78F);
                    });
                }
            }
        }

        // 4. Lit Node Columns, Dual-Layer Node Cubes & East Foundry Hearth Conduits
        for (int i = 0; i < 3; i++) {
            if ((mask & (1 << i)) == 0) continue;
            Vec3 c = Vec3.atCenterOf(NODES.get(i));
            if (i == 2) {
                emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, c, EYE, 0.34F, CYAN_R, CYAN_G, CYAN_B, 0.92F, t, true);
            } else {
                float nr = i == 0 ? CYAN_R : GOLD_R;
                float ng = i == 0 ? CYAN_G : GOLD_G;
                float nb = i == 0 ? CYAN_B : GOLD_B;
                Vec3 top = c.add(0, 14.0, 0);
                innerCubeDraws.add(bb -> {
                    Matrix4f im = new Matrix4f(cityMat).translate((float) c.x, (float) c.y + 2.2F, (float) c.z)
                            .rotateY(t * 1.1F).rotateX(0.42F);
                    LunarVoxelMeshes.voxelMoonCube(bb, im, 0.56F, nr * 0.6F, ng * 0.6F, nb, 0.98F);
                });
                outerCubeDraws.add(bb -> {
                    Matrix4f om = new Matrix4f(cityMat).translate((float) c.x, (float) c.y + 2.2F, (float) c.z)
                            .rotateY(-t * 0.85F).rotateZ(0.38F);
                    LunarVoxelMeshes.voxelMoonCube(bb, om, 0.84F, nr, ng, nb, 0.92F);
                });
                ringDraws.add(bb -> {
                    Matrix4f rm = new Matrix4f(cityMat).translate((float) c.x, (float) c.y + 2.2F, (float) c.z);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, 3.05F, nr, ng, nb, 0.94F);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, 2.10F, CYAN_R, CYAN_G, CYAN_B, 0.78F);
                });
                emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, c, top, 0.38F, nr, ng, nb, 0.92F, t, true);

                if (i == 1 && localEye.distanceToSqr(c) < 56.0 * 56.0) {
                    for (int x : new int[]{-1, 1}) {
                        for (int z : new int[]{-1, 1}) {
                            Vec3 furnace = new Vec3(56.5 + x * 2.38, -4.5, -9.5 + 7 * z);
                            Vec3 mid = furnace.add(0, 3.6, 0);
                            ringDraws.add(bb -> {
                                Matrix4f fm = new Matrix4f(cityMat).translate((float) furnace.x, (float) furnace.y, (float) furnace.z)
                                        .rotateZ(Mth.HALF_PI);
                                LunarVoxelMeshes.vectorRingQuad(bb, fm, 0.68F, GOLD_R, GOLD_G, GOLD_B, 0.92F);
                            });
                            emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, furnace, mid, 0.14F, GOLD_R, GOLD_G, GOLD_B, 0.90F, t, false);
                            emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, mid, c, 0.22F, GOLD_R, GOLD_G, GOLD_B, 0.86F, t + 0.35F, false);
                        }
                    }
                }
            }
        }

        // 5. Grand Cross-City Unlocking Starlight Arches (All 3 Nodes Lit!)
        if (state.open()) {
            float first = Mth.clamp((float) (openAge / 22.0), 0.0F, 1.0F);
            float second = Mth.clamp((float) ((openAge - 18.0) / 28.0), 0.0F, 1.0F);
            float third = Mth.clamp((float) ((openAge - 42.0) / 12.0), 0.0F, 1.0F);
            Vec3 crown = EYE.add(0, 23.0, 0);

            for (int side = -1; side <= 1; side++) {
                float r = side == 0 ? GOLD_R : CYAN_R;
                float g = side == 0 ? GOLD_G : CYAN_G;
                float b = side == 0 ? GOLD_B : CYAN_B;
                Vec3 junction = JEWEL.add(side * 3.0, 0.0, 0.0);
                if (side != 0) {
                    emitArchBeam(ribbonDraws, flareDraws, cityMat, localEye,
                            Vec3.atCenterOf(side < 0 ? WEST : EAST).add(0, 14.0, 0),
                            junction, new Vec3(0, 12, -5), 0.42F, r, g, b, 0.96F, first, t);
                } else if (first > 0.02F) {
                    emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, JEWEL.add(0, -14.0, 0), JEWEL,
                            0.44F, GOLD_R, GOLD_G, GOLD_B, first * 0.96F, t, true);
                }
                if (second > 0.02F) {
                    emitArchBeam(ribbonDraws, flareDraws, cityMat, localEye, junction, crown,
                            new Vec3(side * 16.0, side == 0 ? 19.0 : 10.0, 0), 0.48F, r, g, b, 0.96F, second, t + 0.25F);
                }
                if (third > 0.02F) {
                    emitArchBeam(ribbonDraws, flareDraws, cityMat, localEye, crown, EYE,
                            new Vec3(3.0 * side, 0.0, side == 0 ? 2.0 : -1.0), 0.26F, r, g, b, 0.82F, third, t + 0.5F);
                }
            }

            if (first > 0.02F) {
                ringDraws.add(bb -> {
                    Matrix4f jm = new Matrix4f(cityMat).translate((float) JEWEL.x, (float) JEWEL.y, (float) JEWEL.z);
                    LunarVoxelMeshes.vectorRingQuad(bb, jm, 6.2F, GOLD_R, GOLD_G, GOLD_B, first * 0.94F);
                    Matrix4f jm2 = new Matrix4f(jm).rotateX(0.38F * Mth.sin(t * 0.6F)).rotateZ(0.32F);
                    LunarVoxelMeshes.vectorRingQuad(bb, jm2, 4.8F, CYAN_R, CYAN_G, CYAN_B, first * 0.80F);
                });
            }
            if (second > 0.02F) {
                ringDraws.add(bb -> {
                    Matrix4f cm = new Matrix4f(cityMat).translate((float) crown.x, (float) crown.y, (float) crown.z);
                    LunarVoxelMeshes.vectorRingQuad(bb, cm, 7.8F, CYAN_R, CYAN_G, CYAN_B, second * 0.94F);
                    LunarVoxelMeshes.vectorRingQuad(bb, cm, 5.4F, GOLD_R, GOLD_G, GOLD_B, second * 0.84F);
                });
                addStarFlare(flareDraws, cityMat, crown, 4.2F * second, t * 0.8F, GOLD_R, GOLD_G, GOLD_B, second);
            }
        }

        // Flush all 6 Illusioner shader passes cleanly in strict depth & blend order!
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            // Pass 1A: Solid depth-masked Reflective Astral Mirrors & Cosmic Inner Cubes
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            flush(mirrorDraws, LunarSpellShaders.MODE_ASTRAL_MIRROR, t, 0.96F);
            flush(innerCubeDraws, LunarSpellShaders.MODE_MOON_CUBE_INNER, t, 0.92F);

            // Pass 1B: Translucent Plasma-Glass Wireframe Outer Bezels / Shells
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            flush(outerCubeDraws, LunarSpellShaders.MODE_MOON_CUBE_OUTER, t, 0.94F);

            // Pass 2: Additive Razor Vector Rings, Silky Plasma Beams & 4-Pointed Star-Flares
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            flush(ringDraws, LunarSpellShaders.MODE_VECTOR_RING, t, 0.90F);
            flush(ribbonDraws, LunarSpellShaders.MODE_SILK_RIBBON, t, 0.88F);
            flush(flareDraws, LunarSpellShaders.MODE_STAR_FLARE, t, 0.95F);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void queueWestMirrors(List<Consumer<BufferBuilder>> mirrorDraws,
                                         List<Consumer<BufferBuilder>> outerCubeDraws,
                                         List<Consumer<BufferBuilder>> ringDraws,
                                         List<Consumer<BufferBuilder>> ribbonDraws,
                                         List<Consumer<BufferBuilder>> flareDraws,
                                         Matrix4f cityMat, StarCircuit state, float t) {
        int linked = state.linked();
        boolean patrolClear = state.cleared(PATROL);
        Vec3 source = new Vec3(-55.5, 31.0, -16.5);
        addStarFlare(flareDraws, cityMat, source, 1.45F, t, CYAN_R, CYAN_G, CYAN_B, 0.96F);
        emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, source, Vec3.atCenterOf(MIRRORS.get(0)).add(0, 1.1, 0),
                0.18F, CYAN_R, CYAN_G, CYAN_B, 0.90F, t, true);

        for (int i = 0; i < 4; i++) {
            Vec3 pedestal = Vec3.atCenterOf(MIRRORS.get(i));
            Vec3 c = pedestal.add(0, 1.12 + 0.08 * sin(t * 2.0 + i), 0);
            Vec3 axis = Vec3.atLowerCornerOf(state.exit(i).getNormal());
            Vec3 incoming = i == 0 ? new Vec3(0, 1, 0) : (i == 1 ? new Vec3(1, 0, 0) : (i == 2 ? new Vec3(0, 1, 0) : new Vec3(0, 0, -1)));
            // Mirror surface normal bisects incoming ray source direction and outgoing exit direction!
            Vec3 bisector = incoming.add(axis);
            if (bisector.lengthSqr() < 0.02) bisector = axis;
            bisector = bisector.normalize();

            boolean isLinked = i < linked;
            float r = !patrolClear ? VIO_R : (isLinked ? GOLD_R : CYAN_R);
            float g = !patrolClear ? VIO_G : (isLinked ? GOLD_G : CYAN_G);
            float b = !patrolClear ? VIO_B : (isLinked ? GOLD_B : CYAN_B);

            Matrix4f mirrorM = LunarVoxelFx.axisMatrix(cityMat, c, bisector, 1.0F);
            mirrorDraws.add(bb -> LunarVoxelMeshes.astralMirrorSlab(bb, mirrorM, 0.56F, 0.72F, 0.055F, r, g, b, 0.98F));
            outerCubeDraws.add(bb -> LunarVoxelMeshes.astralMirrorSlab(bb, mirrorM, 0.65F, 0.81F, 0.095F,
                    isLinked ? GOLD_R : CYAN_R, isLinked ? GOLD_G : CYAN_G, isLinked ? GOLD_B : CYAN_B, 0.92F));

            // Razor Vector Ring framing the floating mirror + exit direction beacon
            ringDraws.add(bb -> {
                Matrix4f fm = new Matrix4f(mirrorM).translate(0, 0, 0.14F).rotateX(Mth.HALF_PI);
                LunarVoxelMeshes.vectorRingQuad(bb, fm, 0.86F, r, g, b, 0.92F);
                Matrix4f pm = new Matrix4f(cityMat).translate((float) pedestal.x, (float) pedestal.y + 0.55F, (float) pedestal.z);
                LunarVoxelMeshes.vectorRingQuad(bb, pm, 0.95F, r, g, b, 0.78F);
            });
            // Clear outgoing exit pointer beam + tip star-flare so player immediately reads mirror orientation!
            Vec3 pointerTip = c.add(axis.scale(1.55));
            emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, c, pointerTip, 0.11F, r, g, b, 0.94F, t + i * 0.2F, false);
            addStarFlare(flareDraws, cityMat, pointerTip, 0.42F, t * 1.6F + i, r, g, b, 0.98F);

            if (i == linked && patrolClear) {
                emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, c, c.add(axis.scale(2.8)), 0.15F, CYAN_R, CYAN_G, CYAN_B, 0.76F, t, false);
            }
            if (i >= linked) continue;

            Vec3 end = i == 3 ? c.add(0, 22.0, 0) : Vec3.atCenterOf(MIRRORS.get(i + 1)).add(0, 1.12, 0);
            emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, c, end, 0.22F, CYAN_R, CYAN_G, CYAN_B, 0.96F, t + i * 0.25F, true);
            if (i == 3) {
                ringDraws.add(bb -> {
                    Matrix4f em = new Matrix4f(cityMat).translate((float) end.x, (float) end.y, (float) end.z).rotateZ(Mth.HALF_PI);
                    LunarVoxelMeshes.vectorRingQuad(bb, em, 0.92F, GOLD_R, GOLD_G, GOLD_B, 0.96F);
                });
                emitBeamWithPulse(ribbonDraws, flareDraws, cityMat, end, Vec3.atCenterOf(WEST).add(0, 2.2, 0),
                        0.26F, GOLD_R, GOLD_G, GOLD_B, 0.98F, t, true);
            }
        }
    }

    private static void emitBeamWithPulse(List<Consumer<BufferBuilder>> ribbonDraws,
                                          List<Consumer<BufferBuilder>> flareDraws,
                                          Matrix4f cityMat, Vec3 a, Vec3 b, float width,
                                          float r, float g, float bl, float alpha, float t, boolean helix) {
        Vec3 d = b.subtract(a);
        float len = (float) d.length();
        if (len < 0.15F || alpha <= 0.01F) return;
        Matrix4f ax = LunarVoxelFx.axisMatrix(cityMat, a, d, len);
        ribbonDraws.add(bb -> {
            float vRep = Math.max(1.8F, len * 0.24F);
            LunarVoxelMeshes.laserBeamPlanes(bb, ax, 0.0F, len, width, width, 2,
                    t * 2.2F, 0.0F, vRep, r, g, bl, alpha);
            if (helix && len >= 2.5F) {
                LunarVoxelMeshes.helicalRibbon(bb, ax, 0.2F, len - 0.2F, width * 1.55F, width * 1.55F,
                        Math.max(0.055F, width * 0.34F), Math.max(2.0F, len * 0.16F), -t * 4.5F,
                        Mth.clamp((int) (len * 1.6F), 12, 36), GOLD_R, GOLD_G, GOLD_B, alpha * 0.72F);
            }
        });
        float pulsePos = (float) ((t * 0.65 + abs(a.x) * 0.07) % 1.0);
        Vec3 pt = a.lerp(b, pulsePos);
        addStarFlare(flareDraws, cityMat, pt, width * 3.0F, t * 2.0F, r, g, bl, alpha);
    }

    private static void emitArchBeam(List<Consumer<BufferBuilder>> ribbonDraws,
                                     List<Consumer<BufferBuilder>> flareDraws,
                                     Matrix4f cityMat, Vec3 localEye, Vec3 a, Vec3 b, Vec3 lift,
                                     float width, float r, float g, float bl, float alpha, float progress, float t) {
        if (progress <= 0.02F || alpha <= 0.01F) return;
        int segs = 28;
        int count = Math.max(2, (int) Math.ceil(segs * progress) + 1);
        Vec3[] pts = new Vec3[count];
        for (int i = 0; i < count; i++) {
            double f = Math.min(progress, i / (double) segs);
            pts[i] = a.lerp(b, f).add(lift.scale(4.0 * f * (1.0 - f)));
        }
        ribbonDraws.add(bb -> {
            for (int i = 0; i < pts.length - 1; i++) {
                Vec3 p0 = pts[i], p1 = pts[i + 1];
                Vec3 tan = p1.subtract(p0);
                Vec3 toCam = localEye.subtract(p0);
                Vec3 side = tan.cross(toCam);
                if (side.lengthSqr() < 1e-6) side = tan.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1e-6) continue;
                side = side.normalize().scale(width);
                float f0 = i / (float) segs;
                float f1 = (i + 1) / (float) segs;
                float a0 = alpha * (0.65F + 0.35F * Mth.sin(f0 * Mth.PI));
                float a1 = alpha * (0.65F + 0.35F * Mth.sin(f1 * Mth.PI));
                bb.addVertex(cityMat, (float) (p0.x - side.x), (float) (p0.y - side.y), (float) (p0.z - side.z))
                        .setUv(0.0F, f0 * 6.0F).setColor(r, g, bl, a0);
                bb.addVertex(cityMat, (float) (p0.x + side.x), (float) (p0.y + side.y), (float) (p0.z + side.z))
                        .setUv(1.0F, f0 * 6.0F).setColor(r, g, bl, a0);
                bb.addVertex(cityMat, (float) (p1.x + side.x), (float) (p1.y + side.y), (float) (p1.z + side.z))
                        .setUv(1.0F, f1 * 6.0F).setColor(r, g, bl, a1);
                bb.addVertex(cityMat, (float) (p1.x - side.x), (float) (p1.y - side.y), (float) (p1.z - side.z))
                        .setUv(0.0F, f1 * 6.0F).setColor(r, g, bl, a1);
            }
        });
        float pulseF = (float) ((t * 0.48) % 1.0);
        if (pulseF <= progress) {
            Vec3 pulsePt = a.lerp(b, pulseF).add(lift.scale(4.0 * pulseF * (1.0 - pulseF)));
            addStarFlare(flareDraws, cityMat, pulsePt, width * 3.4F, t * 2.2F, GOLD_R, GOLD_G, GOLD_B, alpha);
        }
    }

    private static void addStarFlare(List<Consumer<BufferBuilder>> flareDraws, Matrix4f cityMat,
                                     Vec3 pos, float size, float rot, float r, float g, float b, float alpha) {
        flareDraws.add(bb -> LunarVoxelMeshes.starFlareBillboard(bb, cityMat,
                (float) pos.x, (float) pos.y, (float) pos.z, size, rot, r, g, b, alpha));
    }

    private static void flush(List<Consumer<BufferBuilder>> list, float mode, float timeSec, float intensity) {
        if (list.isEmpty()) return;
        LunarSpellShaders.bind(mode, timeSec, intensity);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Consumer<BufferBuilder> fn : list) {
            fn.accept(buf);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
