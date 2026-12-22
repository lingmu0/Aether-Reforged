package net.xuwu.aetherreforged;

import net.xuwu.aetherreforged.compat.AccessoryMode;

import com.aetherteam.aether.world.structure.SilverDungeonStructure;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.BossActionController;
import net.xuwu.aetherreforged.combat.CombatGeometry;
import net.xuwu.aetherreforged.entity.sunspirit.SolarAltar;
import net.xuwu.aetherreforged.entity.sunspirit.SolarArmillary;
import net.xuwu.aetherreforged.entity.valkyrie.ExcaliburGeometry;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity.Attack;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity.GuardArchetype;
import net.xuwu.aetherreforged.network.ModNetworking.SeamlessTransferPayload;
import net.xuwu.aetherreforged.network.ModNetworking.LunarCollapsePayload;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader;
import net.xuwu.aetherreforged.worldgen.structure.DungeonAltitude;
import net.xuwu.aetherreforged.worldgen.structure.SilverAcropolisLayout;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.Keyframe;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipFile;

/**
 * Pure Java verification suite for combat geometry, boss action state machines,
 * GeckoLib model/animation parity, textures, and Aether dungeon structure overrides.
 */
public final class AetherReforgedVerificationTest {
    public static void main(String[] args) throws Exception {
        testCombatGeometry();
        net.xuwu.aetherreforged.core.DungeonAndDashTest.verify();
        net.xuwu.aetherreforged.combat.AetherGearTest.verify();
        verifyBossNames();
        var budget = new net.xuwu.aetherreforged.combat.BossDamageBudget();
        assertTrue(budget.limit(0, 24, 25, 20) == 24, "First hit");
        assertTrue(budget.limit(0, 20, 25, 20) == 1, "Burst capacity");
        assertTrue(budget.limit(0, 20, 25, 20) == 0.1F, "Minimum chip");
        assertTrue(budget.limit(5, 20, 25, 20) == 5, "Five ticks recovery");
        budget.reset();
        assertTrue(budget.limit(5, 100, 25, 20) == 25, "Reset capacity");
        assertTrue(budget.distanceFactor(16,16) == 1 && budget.distanceFactor(20,16) == .5F
                && budget.distanceFactor(24,16) == 0, "Distance falloff");
        var lunaris = net.xuwu.aetherreforged.core.AetherReforgedConfig.DIAMOND;
        assertTrue(lunaris.rangeEnabled == null && lunaris.range == null,
                "Astral Lunaris must accept ranged attacks without distance falloff");
        assertTrue(lunaris.capEnabled.getDefault() && lunaris.dynamicEnabled.getDefault()
                        && lunaris.percentEnabled.getDefault() && lunaris.hitCap.getDefault() == 45.0
                        && lunaris.recovery.getDefault() == 36.0 && lunaris.percent.getDefault() == 0.05,
                "Unexpected Astral Lunaris combat defaults");
        verifyEncounterGeometry();
        verifyLegendarySunSpiritFixes();
        net.xuwu.aetherreforged.client.vfx.ExcaliburIgnitionTest.verify();
        testBossActionController();
        testAssetAndStructureIntegrity();
        net.xuwu.aetherreforged.entity.lunar.StarGuardianTest.verify();
        verifyDungeonHeightsAndExpandedSilverHall();
        verifySolarArmillary();
        verifySeamlessTransferCodec();
        verifyMixins();
        net.xuwu.aetherreforged.client.vfx.SolarArrivalGateTest.verify();
        net.xuwu.aetherreforged.client.vfx.SolarPreviewResourcesTest.verify();
        net.xuwu.aetherreforged.worldgen.sanctum.SolarEntryTest.verify();
        System.out.println("ALL Aether: Reforged verification tests PASSED!");
    }

    private static void verifyEncounterGeometry() {
        Vec3 emitter = new Vec3(18, 73.8, -11);
        // Transform the far face of the actual +Y beam through the renderer's two rotations.
        for (int x = -38; x <= 38; x++) {
            for (int z = -38; z <= 38; z++) {
                Vec3 offset = new Vec3(x, -16.8, z);
                var aim = CombatGeometry.aimRay(emitter, emitter.add(offset));
                var end = new Quaternionf().rotateY((float) Math.toRadians(-aim.yaw()))
                        .rotateX((float) Math.toRadians(aim.pitch())).rotateX((float) (Math.PI / 2))
                        .transform(new Vector3f(0, aim.length(), 0));
                assertTrue(end.distance(x, -16.8F, z) < 1.0F / 4096, "Ray must terminate at the fire ring center");
            }
        }
        assertTrue(SolarAltar.wallFraction(20) == 1 && SolarAltar.wallFraction(410) == 0.5F
                        && SolarAltar.wallFraction(SolarAltar.WALL_LIFE) == 0
                        && SolarAltar.RETRACT > SolarAltar.WALL_SPAWN + SolarAltar.WALL_LIFE
                        && SolarAltar.CARD_END >= SolarAltar.RETRACT + SolarAltar.TRAVEL,
                "Blue wall must close fully before the altar retracts");
        Vec3 axis = new Vec3(0.6, 0, 0.8);
        for (int sign : new int[]{-1, 1}) {
            Vec3 jump = axis.scale(22 * sign).add(0, 2.15, 0);
            assertTrue(SolarAltar.touchesWall(jump, axis, 27, 4, 1.2F)
                            && !SolarAltar.touchesWall(jump.add(0, 3, 0), axis, 27, 4, 1.2F)
                            && !SolarAltar.touchesWall(jump.add(1.6, 0, -1.2), axis, 27, 4, 1.2F),
                    "Wall contact must follow both visible halves, height and width");
        }
        assertTrue(ExcaliburGeometry.insideCut(15, 20, 0.6, 0.8)
                        && ExcaliburGeometry.insideCut(4, 25, 0, 1)
                        && !ExcaliburGeometry.insideCut(5, 25, 0, 1)
                        && !ExcaliburGeometry.insideCut(0, -3, 0, 1),
                "Cleave must be wider and follow the locked direction");
        var full = ExcaliburGeometry.pillar(1);
        assertTrue(full.height() == 42 && full.radiusAt(0) < 1.5 && full.radiusAt(8) > 5 && Math.abs(full.radiusAt(42) - 14) < 1.0e-5,
                "Fully charged beam must open the roof and widen above it");
        for (double initial : new double[]{58, 64, 73}) {
            double y = initial;
            for (int t = 0; t < 36; t++) y += CombatGeometry.lowHoverVelocity(y, 64);
            assertTrue(Math.abs(y - 64.75) < 0.01, "Low flight should converge within melee height");
        }
    }

    private static void verifyLegendarySunSpiritFixes() {
        // 1. Gapped rotating blue barrier fence (Card 28 / Ability 24): panels hit, gaps are safely passable!
        Vec3 wallAxis = new Vec3(0.6, 0, 0.8);
        for (float panelCenter : SolarAltar.BLUE_PANEL_CENTERS) {
            Vec3 onPanel = wallAxis.scale(panelCenter).add(0, 1.5, 0);
            assertTrue(SolarAltar.touchesGappedBarrier(onPanel, wallAxis, SolarAltar.BLUE_HEIGHT, SolarAltar.BLUE_RADIUS),
                    "Barrier panel at " + panelCenter + " must deal damage");
            assertTrue(!SolarAltar.touchesGappedBarrier(onPanel.add(0, SolarAltar.BLUE_HEIGHT + 0.5, 0), wallAxis,
                            SolarAltar.BLUE_HEIGHT, SolarAltar.BLUE_RADIUS),
                    "Above barrier height must not hit");
            assertTrue(!SolarAltar.touchesGappedBarrier(onPanel.add(1.2, 0, -0.9), wallAxis,
                            SolarAltar.BLUE_HEIGHT, SolarAltar.BLUE_RADIUS),
                    "Outside barrier lateral thickness must not hit");
        }
        for (float gap : new float[]{-24, -18, -12, -6, 0, 6, 12, 18, 24}) {
            Vec3 inGap = wallAxis.scale(gap).add(0, 1.5, 0);
            assertTrue(!SolarAltar.touchesGappedBarrier(inGap, wallAxis, SolarAltar.BLUE_HEIGHT, SolarAltar.BLUE_RADIUS),
                    "Safe gap at " + gap + " must allow players to pass through");
        }

        // 2. Predictive laser 6-tier lead (Ability 18) using true per-tick player displacement
        double[][] leadCases = {
                {0.02, 0.0, 0.0},
                {0.08, 0.0, 1.295},
                {0.215, 0.0, 3.6},
                {0.30, 0.0, 5.0},
                {0.60, 0.0, 11.0},
                {0.90, 0.0, 14.0}
        };
        for (double[] tc : leadCases) {
            Vec3 p = SolarAltar.predictGroundPoint(10.0, -5.0, tc[0], tc[1], 57.0);
            assertTrue(Math.abs(p.x - (10.0 + tc[2])) < 1.0e-5 && Math.abs(p.z - (-5.0)) < 1.0e-5 && p.y == 57.0,
                    "Predictive ray tier mismatch for dx=" + tc[0] + ", got " + p);
        }
        Vec3 diagLead = SolarAltar.predictGroundPoint(0.0, 0.0, 0.18, 0.24, 57.0);
        assertTrue(Math.abs(diagLead.x - 3.0) < 1.0e-5 && Math.abs(diagLead.z - 4.0) < 1.0e-5,
                "Diagonal predictive ray lead must preserve heading");

        // 3. Outward spiral (Ability 15) strictly expands radius while orbiting tangentially
        Vec3 spiralPos = new Vec3(106.0, 57.0, -50.0);
        double prevR = 6.0;
        for (int t = 0; t < 30; t++) {
            Vec3 next = SolarAltar.advanceOutwardSpiral(100.0, -50.0, spiralPos.x, 57.0, spiralPos.z);
            double nextR = Math.hypot(next.x - 100.0, next.z + 50.0);
            assertTrue(nextR > prevR + 0.5, "Ability 15 spiral must expand outward each tick");
            prevR = nextR;
            spiralPos = next;
        }

        // 4. Sun/Ice Spear renderer orientation: spearhead (-12.7/16) lands at impact point, tail (+29.3/16) points high up-north!
        Vector3f tipLocal = new Vector3f(0.0F, 0.0F, -12.7F / 16.0F - 0.5F);
        Vector3f tailLocal = new Vector3f(0.0F, 0.0F, 29.3F / 16.0F - 0.5F);
        org.joml.Matrix4f embedded = new org.joml.Matrix4f()
                .rotateY((float) Math.toRadians(0.0F))
                .rotateX((float) Math.toRadians(30.0F))
                .translate(0.0F, 0.0F, -7.0F)
                .rotateY((float) Math.toRadians(180.0F))
                .scale(6.0F);
        Vector3f tipWorld = embedded.transformPosition(new Vector3f(tipLocal));
        Vector3f tailWorld = embedded.transformPosition(new Vector3f(tailLocal));
        assertTrue(tipWorld.y < tailWorld.y && tipWorld.z > tailWorld.z && tipWorld.length() < 1.2F && tailWorld.y > 6.5F,
                "Embedded spear tip must point into ground impact while tail rises behind, tip=" + tipWorld + " tail=" + tailWorld);

        org.joml.Matrix4f deflectedMat = new org.joml.Matrix4f()
                .rotateY((float) Math.toRadians(-180.0F))
                .rotateX((float) Math.toRadians(-20.0F))
                .rotateY((float) Math.toRadians(180.0F))
                .scale(6.0F);
        Vector3f defTip = deflectedMat.transformPosition(new Vector3f(tipLocal));
        Vector3f defTail = deflectedMat.transformPosition(new Vector3f(tailLocal));
        assertTrue(defTip.y > defTail.y && defTip.z < defTail.z,
                "Deflected counter ice spear must aim tip-first toward the elevated Boss, tip=" + defTip + " tail=" + defTail);

        // 5. Ability 29 vertical magic circle normal stays facing South (+Z) while rolling around Z
        Vector3f circleNormal = new Quaternionf().rotateZ((float) Math.toRadians(37.0F)).transform(new Vector3f(0, 0, 1));
        assertTrue(circleNormal.distance(0, 0, 1) < 1.0e-5F, "Ability 29 magic circle must stay vertical facing South");

        // 6. Ability 29 Lava Rays orbit exact [-10, +10]^2 perimeter and collapse strictly inward
        double[][] corners = {{-10, -10}, {-10, 10}, {10, 10}, {10, -10}};
        int[] startPhases = {60, 40, 20, 0};
        for (int shift : new int[]{0, 13, 37, 79}) {
            int stopOrbit = 210 - shift;
            for (int i = 0; i < 4; i++) {
                double rx = corners[i][0], ry = corners[i][1];
                int cyc = startPhases[i];
                for (int age = 35; age <= stopOrbit; age++) {
                    cyc = (cyc % 80) + 1;
                    if (cyc <= 20) ry += 1.0;
                    else if (cyc <= 40) rx -= 1.0;
                    else if (cyc <= 60) ry -= 1.0;
                    else rx += 1.0;
                    assertTrue(Math.abs(rx) <= 10.001 && Math.abs(ry) <= 10.001
                                    && (Math.abs(Math.abs(rx) - 10.0) < 0.001 || Math.abs(Math.abs(ry) - 10.0) < 0.001),
                            "Lava ray " + i + " left [-10,10] perimeter at age=" + age + " (" + rx + "," + ry + ")");
                }
                double distBefore = Math.hypot(rx, ry);
                double nx = rx, ny = ry;
                if (cyc <= 20) nx -= 0.6;
                else if (cyc <= 40) ny -= 0.6;
                else if (cyc <= 60) nx += 0.6;
                else ny += 0.6;
                assertTrue(Math.hypot(nx, ny) < distBefore,
                        "Lava ray " + i + " must collapse inward at shift=" + shift + " cyc=" + cyc);
            }
        }
    }

    private static void verifyBossNames() throws Exception {
        Path lang = Path.of("src/main/resources/assets/aether_reforged/lang");
        for (String locale : List.of("zh_cn", "en_us")) {
            JsonObject entries = readJson(lang.resolve(locale + ".json"));
            String prefix = locale.equals("zh_cn") ? "传奇" : "Legendary ";
            for (String id : List.of("remastered_slider", "remastered_valkyrie_queen", "legendary_sun_spirit")) {
                String name = entries.get("entity.aether_reforged." + id).getAsString();
                assertTrue(name.startsWith(prefix), "Legendary boss name missing for " + id);
                assertTrue(entries.get("item.aether_reforged." + id + "_spawn_egg").getAsString().startsWith(name),
                        "Egg display name must match " + id);
                String bar = id.equals("legendary_sun_spirit") ? ".phase2" : ".bossbar";
                assertTrue(entries.get("entity.aether_reforged." + id + bar).getAsString().equals(name),
                        "Boss bar display name must match " + id);
            }
        }
    }

    private static void testHeliosBeam() {
        Vec3 start = new Vec3(12, 73, -8);
        for (double distance : new double[]{2, 5, 12, 20, 30}) {
            for (int bearing : new int[]{-179, -90, 0, 60, 177}) {
                double yaw = Math.toRadians(bearing);
                Vec3 torso = start.add(-Math.sin(yaw) * distance, -7.1, Math.cos(yaw) * distance);
                double closest = Double.MAX_VALUE;
                for (int tick = 0; tick < 48; tick++) {
                    double sweep = yaw + Math.toRadians(-65 + 130.0 * tick / 47);
                    Vec3 beam = CombatGeometry.heliosBeamOffset(start, torso, sweep);
                    var aim = CombatGeometry.aimRay(Vec3.ZERO, beam);
                    assertTrue(aim.pitch() > 0 && beam.y < 0, "Helios must sweep downward");
                    Vec3 facing = Vec3.directionFromRotation(aim.pitch(), aim.yaw());
                    assertTrue(facing.normalize().dot(beam.normalize()) > .9999999, "Helios yaw and pitch must agree");
                    var rendered = new Quaternionf().rotateY((float) Math.toRadians(180 - aim.yaw()))
                            .rotateX((float) Math.toRadians(-aim.pitch()))
                            .transform(new Vector3f(0, 0, -aim.length()));
                    assertTrue(rendered.distance((float) beam.x, (float) beam.y, (float) beam.z) < 1.0F / 4096,
                            "Helios chest forward axis must meet the rendered beam tip");
                    closest = Math.min(closest, CombatGeometry.distanceToSegment(start, start.add(beam), torso));
                }
                assertTrue(closest <= 1.35, "Helios sweep must cross the player's torso");
            }
        }
    }

    private static void testCombatGeometry() {
        testHeliosBeam();
        var throne = new net.minecraft.world.phys.AABB(-12, 60, -12, 12, 78, 12);
        Vec3 seat = new Vec3(0, 64, 0);
        Vec3 runner = new Vec3(18, 64, 0);
        assertTrue(CombatGeometry.inQueenPursuitRange(throne, seat, runner, 40), "Queen follows through door");
        assertTrue(CombatGeometry.inQueenPursuitRange(throne, seat, new Vec3(0, 84, 0), 40), "Queen follows through roof");
        assertTrue(CombatGeometry.inQueenPursuitRange(throne, new Vec3(150, 64, 0), new Vec3(160, 64, 0), 40),
                "Queen pursuit follows the combatants, not the throne");
        assertTrue(!CombatGeometry.inQueenPursuitRange(throne, seat, new Vec3(160, 64, 0), 40),
                "Queen releases a distant teleported target");
        assertTrue(CombatGeometry.inQueenPursuitRange(throne, new Vec3(160, 64, 0), seat, 40),
                "Queen can return to remaining room participants");

        Vec3 origin = new Vec3(0, 64, 0);
        double yawSouth = CombatGeometry.yawDegreesToRad(0.0F); // forward = (0, 0, +1)

        // Sector arc check
        assertTrue(CombatGeometry.isInsideArc(origin, yawSouth, new Vec3(0, 64, 4), 0, 6, Math.toRadians(60), 2.0),
                "Target directly ahead should be inside arc");
        assertTrue(!CombatGeometry.isInsideArc(origin, yawSouth, new Vec3(0, 64, -4), 0, 6, Math.toRadians(60), 2.0),
                "Target behind boss must NOT be inside arc");
        assertTrue(!CombatGeometry.isInsideArc(origin, yawSouth, new Vec3(0, 64, 9), 0, 6, Math.toRadians(60), 2.0),
                "Target out of range must NOT be inside arc");

        // Jumpable shockwave ring check
        assertTrue(CombatGeometry.isInsideShockwaveRing(origin, new Vec3(6, 64.2, 0), 6.0, 1.0, 1.15),
                "Grounded player on ring radius should be hit");
        assertTrue(!CombatGeometry.isInsideShockwaveRing(origin, new Vec3(6, 65.5, 0), 6.0, 1.0, 1.15),
                "Jumping player above clearance height must safely jump over shockwave");

        // OBB forward thrust check
        assertTrue(CombatGeometry.isInsideObb(origin, yawSouth, new Vec3(0.8, 64.5, 5.5), 6.8, 1.4, -1.0, 2.5),
                "Target inside lance thrust corridor should be hit");
        assertTrue(!CombatGeometry.isInsideObb(origin, yawSouth, new Vec3(3.0, 64.5, 5.5), 6.8, 1.4, -1.0, 2.5),
                "Target sidestepping lance corridor must be missed");

        // Beam distance check
        double beamDist = CombatGeometry.distanceToSegment(new Vec3(0, 65, 0), new Vec3(0, 65, 20), new Vec3(0.5, 65, 10));
        assertTrue(Math.abs(beamDist - 0.5) < 1.0e-5, "Beam perpendicular distance should be exact 0.5");

        // Deflection homing assist check
        Vec3 vel = CombatGeometry.computeDeflectionVelocity(
                new Vec3(0, 65, 10), new Vec3(0, 65, 0), new Vec3(0.3, 0, -1).normalize(), 1.2, 0.78);
        assertTrue(Math.abs(vel.length() - 1.2) < 1.0e-4, "Deflection velocity magnitude should match target speed");
        assertTrue(vel.z < -1.1, "Deflection velocity should reliably aim back toward boss");
    }

    private static void testBossActionController() {
        BossActionController ctrl = new BossActionController();
        BossAction p1Slash = new BossAction("slash", "slash", 4, 3, 2, 20, 0, 8, 1, true, 10);
        BossAction p2Ultimate = new BossAction("ult", "ult", 6, 4, 4, 40, 0, 20, 2, false, 100);
        ctrl.register(p1Slash);
        ctrl.register(p2Ultimate);
        ctrl.setGlobalCooldown(0);

        Random rng = new Random(42L);
        BossAction chosenP1 = ctrl.selectNextAction(1, 5.0, rng);
        assertTrue(chosenP1 != null && chosenP1.id().equals("slash"), "Phase 1 must never select Phase 2 actions");

        AtomicInteger windups = new AtomicInteger();
        AtomicInteger actives = new AtomicInteger();
        AtomicInteger recoveries = new AtomicInteger();
        AtomicInteger completed = new AtomicInteger();

        ctrl.startAction(chosenP1);
        for (int i = 0; i < chosenP1.totalTicks(); i++) {
            ctrl.tick(new BossActionController.ActionCallbacks() {
                @Override public void onActionWindup(BossAction a, int t) { windups.incrementAndGet(); }
                @Override public void onActionActive(BossAction a, int t) { actives.incrementAndGet(); }
                @Override public void onActionRecovery(BossAction a, int t) { recoveries.incrementAndGet(); }
                @Override public void onActionComplete(BossAction a) { completed.incrementAndGet(); }
            });
        }
        assertTrue(windups.get() == 4 && actives.get() == 3 && recoveries.get() == 2 && completed.get() == 1,
                "Action stage ticks must match exact windup/active/recovery durations");
        assertTrue(ctrl.getCooldown("slash") == 20, "Completed action must enter cooldown");

        // Uninterruptible action resists soft stagger, yields to forced poise break
        ctrl.startAction(p2Ultimate);
        assertTrue(!ctrl.triggerStagger(40, false), "Non-interruptible action should resist soft stagger");
        assertTrue(ctrl.triggerStagger(40, true), "Forced poise-break stagger must succeed");
        assertTrue(ctrl.isStaggered(), "Controller should now be staggered");
    }

    private static void verifyExcaliburDamageType(Path res, Path assets) throws Exception {
        String messageId = "aether_reforged.valkyrie_excalibur";
        Path damageTypeFile = res.resolve("data/aether_reforged/damage_type/valkyrie_excalibur.json");
        assertTrue(Files.isRegularFile(damageTypeFile), "Missing Valkyrie Excalibur damage type");
        JsonObject damageType = JsonParser.parseString(Files.readString(damageTypeFile)).getAsJsonObject();
        assertTrue(messageId.equals(damageType.get("message_id").getAsString()), "Excalibur must use its own death message");
        assertTrue("never".equals(damageType.get("scaling").getAsString()), "Excalibur damage must be independent of difficulty");

        JsonPrimitive damageTypeId = new JsonPrimitive("aether_reforged:valkyrie_excalibur");
        Path minecraftDamageTags = res.resolve("data/minecraft/tags/damage_type");
        for (String name : List.of("bypasses_armor", "bypasses_cooldown", "bypasses_enchantments")) {
            Path tagFile = minecraftDamageTags.resolve(name + ".json");
            assertTrue(Files.isRegularFile(tagFile), "Missing Minecraft damage type tag " + name);
            JsonObject tag = JsonParser.parseString(Files.readString(tagFile)).getAsJsonObject();
            assertTrue(!tag.get("replace").getAsBoolean(), name + " must preserve other entries");
            assertTrue(tag.getAsJsonArray("values").contains(damageTypeId), name + " must contain the Excalibur damage type");
        }

        String deathMessageKey = "death.attack." + messageId;
        for (String locale : List.of("en_us", "zh_cn")) {
            JsonObject lang = JsonParser.parseString(Files.readString(assets.resolve("lang/" + locale + ".json"))).getAsJsonObject();
            assertTrue(lang.has(deathMessageKey) && lang.has(deathMessageKey + ".player"),
                    locale + " must define both Excalibur death messages");
        }
    }

    private static void testAssetAndStructureIntegrity() throws Exception {
        Path res = Path.of("src/main/resources");
        Path assets = res.resolve("assets/aether_reforged");
        Path dungeons = res.resolve("dungeons");
        for (String tier : List.of("bronze", "silver", "gold")) {
            assertTrue(Files.isRegularFile(dungeons.resolve(tier + "/pack.mcmeta"))
                    && !Files.exists(res.resolve("data/aether/worldgen/structure/" + tier + "_dungeon.json")),
                    "Unexpected permanent structure override " + tier);
        }

        // 1. Validate BossRush Slider standalone 3D models (22 JSONs) & textures + BossRush Sun Spirit (26 JSONs) & Solar Sanctum dimension/arena
        verifyBossRushSliderAssets(assets);
        verifyBossRushSunAssetsAndSanctum(res, assets);
        verifyExcaliburDamageType(res, assets);
        verifyEncounterEffects(assets);
        verifySolarCombatAndRewards(res, assets);
        verifyValkyrieGuardAssets(assets);
        verifyCuriosTooltipsAndPatchouli(res, assets);
        verifySilverLockSunVfxAndShieldFixes(res, assets);
        verifyDiamondDungeonAndCrossLaser(res, assets);
        verifyQueenPoses(assets);

        // 2. Validate Valkyrie Queen & Sun Spirit Geo + Animation parity + Texture + Glowmask files
        verifyBossAssets(assets, "remastered_valkyrie_queen",
                List.of("idle", "walk", "lance_combo", "lance_charge", "excalibur_ult", "aetherial_dive",
                        "cast_orbs", "honor_guard", "honor_counter", "wing_barrage", "staggered", "throne_idle", "throne_rise"),
                List.of("remastered_valkyrie_queen.png", "remastered_valkyrie_queen_glowmask.png",
                        "remastered_valkyrie_queen_ascended.png", "remastered_valkyrie_queen_ascended_glowmask.png"));

        verifyBossAssets(assets, "remastered_sun_spirit",
                List.of("idle", "solar_barrage", "flare_whip", "sun_pillars", "fire_minions", "supernova_meteor", "helios_beam", "frost_volley", "phase_transition", "frozen_stagger"),
                List.of("remastered_sun_spirit.png", "remastered_sun_spirit_glowmask.png", "remastered_sun_spirit_supernova.png", "remastered_sun_spirit_supernova_glowmask.png", "remastered_sun_spirit_frozen.png", "remastered_sun_spirit_frozen_glowmask.png"));

        // 2. Validate item/block/GUI textures & localization
        for (String rel : List.of(
                "textures/item/rematch_token.png",
                "textures/item/seraph_whistle.png",
                "textures/item/bronze_core_shard.png",
                "textures/item/valkyrie_plume.png",
                "textures/item/solar_ember.png",
                "textures/gui/valkyrie_boss_bar.png",
                "textures/entity/valkyrie_feather_blade.png",
                "lang/zh_cn.json",
                "lang/en_us.json")) {
            Path p = assets.resolve(rel);
            assertTrue(Files.exists(p) && Files.size(p) > 0, "Missing or empty asset: " + rel);
        }

        // 3. Validate Aether dungeon structure overrides & exact 1:1 BossRush Bronze Arena NBT
        verifyStructureOverride(dungeons.resolve("bronze/data/aether/worldgen/structure/bronze_dungeon.json"), "aether_reforged:bronze_sanctum");
        verifySilverThroneRoom(res, dungeons.resolve("silver/data/aether/worldgen/structure/silver_dungeon.json"));
        verifyStructureOverride(dungeons.resolve("gold/data/aether/worldgen/structure/gold_dungeon.json"), "aether_reforged:solar_citadel");
        verifyBronzeArenaNbt(res.resolve("data/aether_reforged/structure/bronze_sanctum_arena.nbt"));

        // 4. Validate Bedrock/GeckoLib animation pitch signs (prevent backwards-arm / double-wing regression!)
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "honor_guard", "arm_left", true, "Valkyrie honor_guard left arm must raise forward (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "lance_combo", "arm_right", true, "Valkyrie lance_combo right arm must swing/thrust forward (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "lance_combo", "lance", false, "Valkyrie lance_combo lance must counter-pitch forward during thrust (Bedrock rotX > 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "lance_charge", "arm_right", true, "Valkyrie lance_charge right arm must thrust forward (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "lance_charge", "lance", false, "Valkyrie lance_charge lance must extend forward horizontally (Bedrock rotX > 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "excalibur_ult", "arm_right", true, "Valkyrie excalibur_ult right arm must raise high overhead (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json"),
                "staggered", "lance", false, "Valkyrie staggered lance must plant straight down inverted (Bedrock rotX > 0)");
        verifyGeoBoneRestRotation(assets.resolve("geo/entity/remastered_valkyrie_queen.geo.json"),
                "wing_left_upper", 1, -24.0, "Valkyrie left upper wing rest pose must sweep backward");
        verifyGeoBoneRestRotation(assets.resolve("geo/entity/remastered_valkyrie_queen.geo.json"),
                "wing_right_upper", 1, 24.0, "Valkyrie right upper wing rest pose must sweep backward");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_sun_spirit.animation.json"),
                "solar_barrage", "arm_right", true, "Sun Spirit solar_barrage right arm must thrust forward (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_sun_spirit.animation.json"),
                "sun_pillars", "arm_left", true, "Sun Spirit sun_pillars left arm must raise forward-up (Bedrock rotX < 0)");
        verifyBedrockRotationSign(assets.resolve("animations/entity/remastered_sun_spirit.animation.json"),
                "supernova_meteor", "arm_right", true, "Sun Spirit supernova_meteor right arm must raise forward-up (Bedrock rotX < 0)");
    }

    private static void verifyValkyrieGuardAssets(Path assets) throws Exception {
        String id = "valkyrie_guard";
        Set<Attack> skills = verifyValkyrieGuardKits();
        var clips = new ArrayList<>(List.of("perch_idle", "leap_down", "idle", "walk", "melee_attack", "death"));
        assertTrue("melee_attack".equals(Attack.MELEE.animationName()), "Every guard keeps the ordinary melee animation");
        for (Attack skill : skills) {
            clips.add(skill.animationName());
        }
        verifyBossAssets(assets, id, clips, List.of(id + ".png", id + "_glowmask.png"));

        JsonObject geometry = readJson(assets.resolve("geo/entity/valkyrie_guard.geo.json"))
                .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject description = geometry.getAsJsonObject("description");
        int atlasWidth = description.get("texture_width").getAsInt();
        int atlasHeight = description.get("texture_height").getAsInt();
        JsonArray bones = geometry.getAsJsonArray("bones");
        var boneNames = new HashSet<String>();
        for (var entry : bones) {
            String name = entry.getAsJsonObject().get("name").getAsString();
            assertTrue(boneNames.add(name), "Duplicate Valkyrie Guard model bone " + name);
        }
        for (var entry : bones) {
            JsonObject bone = entry.getAsJsonObject();
            assertTrue(!bone.has("parent") || boneNames.contains(bone.get("parent").getAsString()),
                    "Valkyrie Guard bone has an unknown parent: " + bone.get("name"));
            if (!bone.has("cubes")) continue;
            for (var cube : bone.getAsJsonArray("cubes")) {
                var uv = cube.getAsJsonObject().get("uv");
                assertTrue(uv.isJsonObject(), "Valkyrie Guard needs per-face UVs to preserve fractional cube details");
                for (var face : uv.getAsJsonObject().entrySet()) {
                    JsonArray origin = face.getValue().getAsJsonObject().getAsJsonArray("uv");
                    JsonArray size = face.getValue().getAsJsonObject().getAsJsonArray("uv_size");
                    double u = origin.get(0).getAsDouble();
                    double v = origin.get(1).getAsDouble();
                    double endU = u + size.get(0).getAsDouble();
                    double endV = v + size.get(1).getAsDouble();
                    assertTrue(Math.min(u, endU) >= 0 && Math.max(u, endU) <= atlasWidth
                                    && Math.min(v, endV) >= 0 && Math.max(v, endV) <= atlasHeight,
                            "Valkyrie Guard " + face.getKey() + " face is outside the UV atlas: " + bone.get("name"));
                }
            }
        }
        JsonObject animations = readJson(assets.resolve("animations/entity/valkyrie_guard.animation.json"))
                .getAsJsonObject("animations");
        verifyGuardPoses(assets, animations);
        assertTrue(animations.keySet().stream().filter(clip -> clip.startsWith("skill_")).count() == skills.size(),
                "The guard animation file must contain one dedicated clip for each simple skill");
        for (String clip : clips) {
            JsonObject animation = animations.getAsJsonObject(clip);
            JsonObject animatedBones = animation.getAsJsonObject("bones");
            assertTrue(animation.get("animation_length").getAsDouble() > 0 && animatedBones.size() > 0,
                    "Empty Valkyrie Guard animation " + clip);
            assertTrue(boneNames.containsAll(animatedBones.keySet()), "Unknown bone in Valkyrie Guard animation " + clip);
        }
        var distinctSkillMotions = new HashSet<JsonObject>();
        for (Attack skill : skills) {
            JsonObject animation = animations.getAsJsonObject(skill.animationName());
            assertTrue(!animation.has("loop") || new JsonPrimitive(false).equals(animation.get("loop")),
                    "Guard skill must play once: " + skill);
            assertTrue(distinctSkillMotions.add(animation.getAsJsonObject("bones")),
                    "Guard skill must animate a dedicated motion: " + skill);
        }

        Path texturePath = assets.resolve("textures/entity/valkyrie_guard.png");
        BufferedImage texture = ImageIO.read(texturePath.toFile());
        BufferedImage mask = ImageIO.read(texturePath.resolveSibling("valkyrie_guard_glowmask.png").toFile());
        assertTrue(texture != null && texture.getWidth() == atlasWidth && texture.getHeight() == atlasHeight,
                "Guard texture size must match the GeckoLib UV atlas");
        assertTrue(mask.getWidth() == texture.getWidth() && mask.getHeight() == texture.getHeight(),
                "Guard glowmask must match the base texture dimensions");
        try (var original = SilverDungeonStructure.class.getResourceAsStream(
                "/assets/aether/textures/entity/mobs/valkyrie/valkyrie.png")) {
            assertTrue(original != null, "Missing Aether Valkyrie source texture");
            BufferedImage valkyrie = ImageIO.read(original);
            for (int y = 8; y < 16; y++) {
                for (int x = 8; x < 16; x++) {
                    assertTrue(texture.getRGB(x, y) == valkyrie.getRGB(x, y), "Guard face differs from Aether");
                }
            }
        }
        int glowingPixels = 0;
        int brightPixels = 0;
        int paintedPixels = 0;
        for (int y = 0; y < texture.getHeight(); y++) {
            for (int x = 0; x < texture.getWidth(); x++) {
                boolean painted = texture.getRGB(x, y) >>> 24 > 0;
                if (painted) paintedPixels++;
                if (mask.getRGB(x, y) >>> 24 > 0) {
                    assertTrue(painted, "Guard glowmask may only light painted texture pixels");
                    glowingPixels++;
                    int pixel = mask.getRGB(x, y);
                    if ((pixel >>> 24) >= 128 && ((pixel >> 16) & 255) > 200 && ((pixel >> 8) & 255) > 180) {
                        brightPixels++;
                    }
                }
            }
        }
        assertTrue(brightPixels > 0 && glowingPixels < paintedPixels, "Guard glowmask must light bright accents selectively");
        assertTrue("minecraft:item/template_spawn_egg".equals(readJson(assets.resolve("models/item/valkyrie_guard_spawn_egg.json"))
                .get("parent").getAsString()), "Missing Valkyrie Guard spawn egg model");

        for (String locale : List.of("en_us", "zh_cn")) {
            JsonObject lang = readJson(assets.resolve("lang/" + locale + ".json"));
            for (String key : List.of("entity.aether_reforged.valkyrie_guard", "item.aether_reforged.valkyrie_guard_spawn_egg",
                    "message.aether_reforged.valkyrie_gauntlet_begin", "message.aether_reforged.valkyrie_gauntlet_active",
                    "message.aether_reforged.valkyrie_gauntlet_wave", "message.aether_reforged.valkyrie_gauntlet_cleared",
                    "message.aether_reforged.valkyrie_interact_first", "message.aether_reforged.valkyrie_duel_begin")) {
                assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), locale + " lacks " + key);
            }
            String expectedName = "zh_cn".equals(locale) ? "武神近卫" : "Valkyrie Guard";
            assertTrue(expectedName.equals(lang.get("entity.aether_reforged.valkyrie_guard").getAsString()),
                    locale + " Valkyrie Guard name mismatch");
            assertTrue(lang.get("message.aether_reforged.valkyrie_gauntlet_wave").getAsString().contains("%s"),
                    locale + " must display the active guard pair number");

            var distinctTitles = new HashSet<String>();
            for (GuardArchetype archetype : GuardArchetype.values()) {
                String title = guardTranslation(lang, locale, archetype.translationKey());
                assertTrue(!title.equals(expectedName) && distinctTitles.add(title),
                        locale + " needs a unique title for " + archetype);
            }
            var distinctAttackNames = new HashSet<String>();
            distinctAttackNames.add(guardTranslation(lang, locale, Attack.MELEE.translationKey()));
            for (Attack skill : skills) {
                assertTrue(distinctAttackNames.add(guardTranslation(lang, locale, skill.translationKey())),
                        locale + " needs a unique name for " + skill);
            }
        }
    }

    private static void verifyLanceSocket(GeoCube cube, Direction face, float y) {
        for (var quad : cube.quads()) {
            if (quad == null || quad.direction() != face) continue;
            var center = new Vector3f();
            for (var vertex : quad.vertices()) center.add(vertex.position());
            center.mul(16.0F / quad.vertices().length);
            assertTrue(center.distance(8.8F, y, -1.0F) < 0.001F, "Detached lance effect at " + center);
            return;
        }
        throw new AssertionError("Missing lance attachment face " + face);
    }

    private static void verifySolarCombatAndRewards(Path res, Path assets) throws Exception {
        var song = readJson(assets.resolve("sounds.json")).getAsJsonObject("music.valkyrie_queen")
                .getAsJsonArray("sounds").get(0).getAsJsonObject();
        assertTrue(song.get("stream").getAsBoolean()
                && song.get("name").getAsString().equals("aether_reforged:music/valkyrie_queen"),
                "Queen battle music must stream from its own sound event");
        var musicTag = readJson(res.resolve("data/aether/tags/sound_event/boss_music.json"));
        assertTrue(!musicTag.get("replace").getAsBoolean() && musicTag.getAsJsonArray("values")
                .contains(new JsonPrimitive("aether_reforged:music.valkyrie_queen")),
                "Guard and queen music must both keep Aether boss music treatment");
        try (var track = Files.newInputStream(assets.resolve("sounds/music/valkyrie_queen.ogg"))) {
            assertTrue("OggS".equals(new String(track.readNBytes(4), StandardCharsets.US_ASCII)), "Queen BGM format");
        }
        var clips = readJson(assets.resolve("animations/entity/remastered_sun_spirit.animation.json"))
                .getAsJsonObject("animations");
        var durations = java.util.Map.of("solar_barrage", 50, "frost_volley", 54, "flare_whip", 46,
                "sun_pillars", 50, "fire_minions", 36, "supernova_meteor", 58, "helios_beam", 88,
                "phase_transition", 42);
        for (var entry : durations.entrySet()) {
            var clip = clips.getAsJsonObject(entry.getKey());
            assertTrue(Math.round(clip.get("animation_length").getAsDouble() * 20) == entry.getValue()
                    && !clip.get("loop").getAsBoolean(), "Incorrect action length or loop for " + entry.getKey());
        }
        var keys = JsonParser.parseString(Files.readString(assets.resolve("vfx/solar_focus.json"))).getAsJsonArray();
        int last = -1;
        boolean release = false;
        for (var el : keys) {
            var row = el.getAsJsonArray();
            int tick = row.get(0).getAsInt();
            assertTrue(tick > last && row.size() == 4, "Invalid solar focus track");
            last = tick;
            if (tick == 10) release = row.get(1).getAsFloat() > 1 && row.get(3).getAsFloat() > 1;
        }
        assertTrue(release && last == 20, "Solar aperture must expand on release, then recover");
        BufferedImage hud = ImageIO.read(assets.resolve("textures/gui/solar_boss_bar.png").toFile());
        assertTrue(hud.getWidth() == 256 && hud.getHeight() == 128, "Wrong solar HUD atlas dimensions");
        for (int y : new int[]{32, 42, 64, 70, 74, 117}) {
            assertTrue(hud.getRGB(112, y) >>> 24 != 0, "Missing solar HUD row " + y);
        }
        for (String item : List.of("bronze_core_shard", "valkyrie_plume", "rematch_token", "seraph_whistle")) {
            BufferedImage icon = ImageIO.read(assets.resolve("textures/item/" + item + ".png").toFile());
            assertTrue(icon.getWidth() == 16 && icon.getHeight() == 16, "Expected 16px icon for " + item);
        }
        var recipe = readJson(res.resolve("data/aether_reforged/recipe/seraph_whistle.json"));
        var inputs = new java.util.HashSet<String>();
        recipe.getAsJsonArray("ingredients").forEach(e -> inputs.add(e.getAsJsonObject().get("item").getAsString()));
        assertTrue(inputs.equals(Set.of("aether_reforged:bronze_core_shard", "aether_reforged:valkyrie_plume",
                "aether:enchanted_dart_shooter")) && recipe.getAsJsonObject("result").get("id")
                .getAsString().equals("aether_reforged:seraph_whistle"), "Wrong feather shooter recipe");
        var placement = readJson(res.resolve("dungeons/bronze/data/aether/worldgen/structure_set/bronze_dungeon.json"))
                .getAsJsonObject("placement");
        assertTrue(placement.get("spacing").getAsInt() > Math.max(6, placement.get("separation").getAsInt()),
                "Bronze dungeon spacing should be larger than the original");
    }

    private static void verifyEncounterEffects(Path assets) throws Exception {
        var sounds = readJson(assets.resolve("sounds.json"));
        for (String sound : List.of("charge", "impact")) {
            var name = sounds.getAsJsonObject("queen." + sound).getAsJsonArray("sounds")
                    .get(0).getAsJsonObject().get("name").getAsString();
            assertTrue(name.equals("aether_reforged:queen/" + sound), "Missing queen sound " + sound);
            try (var in = Files.newInputStream(assets.resolve("sounds/queen/" + sound + ".ogg"))) {
                assertTrue(new String(in.readNBytes(4), StandardCharsets.US_ASCII).equals("OggS"), "Invalid audio " + sound);
            }
        }
        var pieces = JsonParser.parseString(Files.readString(assets.resolve("vfx/solar_fracture.json"))).getAsJsonArray();
        int core = 0, eye = 0;
        for (var el : pieces) {
            var piece = el.getAsJsonObject();
            boolean center = piece.get("core").getAsBoolean();
            if (center) core++; else eye++;
            for (String track : List.of("p", "r", "s")) {
                var keys = piece.getAsJsonArray(track);
                float previous = -1;
                for (var item : keys) {
                    var key = item.getAsJsonArray();
                    float tick = key.get(0).getAsFloat();
                    assertTrue(key.size() == 4 && tick > previous && tick <= 120, "Invalid fracture timeline " + track);
                    previous = tick;
                }
            }
            var scale = piece.getAsJsonArray("s");
            assertTrue(scale.get(0).getAsJsonArray().get(1).getAsFloat() == 0
                            && scale.get(scale.size() - 1).getAsJsonArray().get(1).getAsFloat() == 0,
                    "Ice must appear and disappear within the death sequence");
        }
        assertTrue(core == 12 && eye == 79, "Missing solar fracture pieces");
        var effects = ValkyrieGuardEntity.GuardEffect.values();
        for (int i = 0; i < effects.length; i++) {
            assertTrue(ValkyrieGuardEntity.GuardEffect.byId(10 + i) == effects[i], "Changed guard effect wire ID");
        }
    }

    private static void verifyQueenPoses(Path assets) throws Exception {
        var gson = KeyFramesAdapter.GEO_GSON;
        var raw = gson.fromJson(readJson(assets.resolve("geo/entity/remastered_valkyrie_queen.geo.json")), Model.class);
        var model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
        var lance = model.getBone("lance").orElseThrow();
        assertTrue(lance.getParent().getName().equals("forearm_right") && lance.getChildBones().isEmpty()
                        && Math.abs(lance.getPivotX() - 8.8F) < 0.001F && lance.getPivotZ() == -1.0F,
                "Held and thrown lance must share a single centered mesh");
        var cubes = lance.getCubes();
        verifyLanceSocket(cubes.getFirst(), Direction.DOWN, 10);
        verifyLanceSocket(cubes.get(4), Direction.DOWN, 29);
        verifyLanceSocket(cubes.getLast(), Direction.UP, 67);
        var animations = readJson(assets.resolve("animations/entity/remastered_valkyrie_queen.animation.json")).getAsJsonObject("animations");
        var baked = gson.fromJson(animations, BakedAnimations.class);
        for (String name : List.of("throne_idle", "throne_rise", "aetherial_dive",
                "lance_charge", "twin_seraph_cross", "excalibur_ult")) {
            var clip = baked.getAnimation(name);
            boolean dive = name.equals("aetherial_dive");
            if (dive) assertTrue(clip.length() == 66, "Dive animation must match the 30 + 16 + 20 tick action");
            for (double tick = 0; tick <= clip.length(); tick += 0.5) {
                var rotations = new HashMap<String, Quaternionf>();
                for (var animation : clip.boneAnimations()) {
                    var frames = animation.rotationKeyFrames();
                    var bone = model.getBone(animation.boneName()).orElseThrow();
                    var q = new Quaternionf().rotationZYX(bone.getRotZ() + sample(frames.zKeyframes(), tick),
                            bone.getRotY() + sample(frames.yKeyframes(), tick), bone.getRotX() + sample(frames.xKeyframes(), tick));
                    assertTrue(q.isFinite(), "Nonfinite joint in " + name);
                    rotations.put(animation.boneName(), q);
                }
                boolean windup = (name.equals("lance_charge") && tick >= 12 && tick <= 21)
                        || (name.equals("twin_seraph_cross") && tick >= 10 && tick <= 23);
                if (windup || (name.equals("excalibur_ult") && tick >= 17 && tick <= 137)) {
                    var chest = new Quaternionf(rotations.get("body")).mul(rotations.get("torso"));
                    var point = new Quaternionf(chest).mul(rotations.get("arm_right")).mul(rotations.get("forearm_right"))
                            .mul(rotations.get("lance")).transform(new Vector3f(0, 1, 0));
                    if (windup) {
                        var hand = new Quaternionf(chest).mul(rotations.get("arm_left")).mul(rotations.get("forearm_left"))
                                .transform(new Vector3f(0, -1, 0));
                        var gaze = new Quaternionf(chest).mul(rotations.get("head")).transform(new Vector3f(0, 0, -1));
                        assertTrue(point.z < -.999F && hand.dot(point) > .999F && gaze.dot(point) > .999F,
                                "Charge aim mismatch in " + name + " at " + tick + ": " + point + hand + gaze);
                    } else {
                        assertTrue(point.y > .999F, "Lance must be vertical during charge at " + tick + ": " + point);
                    }
                }
                if (name.startsWith("throne_") && (tick == 0 || name.equals("throne_idle"))) {
                    for (String side : List.of("left", "right")) {
                        var thigh = rotations.get("leg_" + side);
                        var knee = thigh.transform(new Vector3f(0, -14.5F, 0.2F));
                        var ankle = new Quaternionf(thigh).mul(rotations.get("shin_" + side)).transform(new Vector3f(0, -15.5F, -0.2F)).add(knee);
                        float sign = Math.signum(model.getBone("leg_" + side).orElseThrow().getPivotX());
                        assertTrue(sign * ankle.x > 1.5F && sign * ankle.x < 4.0F,
                                "Boot must sit slightly outside the hip in " + name + " on " + side + " at " + tick + ": " + ankle);
                    }
                }
                if (dive && tick >= 30 && tick <= 34) {
                    var direction = new Quaternionf(rotations.get("body")).mul(rotations.get("torso"))
                            .mul(rotations.get("arm_right")).mul(rotations.get("forearm_right")).mul(rotations.get("lance"))
                            .transform(new Vector3f(0, 1, 0));
                    assertTrue(direction.z < -0.76F && direction.y < -0.38F && direction.y > -0.62F,
                            "Dive must lead with the lance angled down at " + tick + ": " + direction);
                }
            }
        }
    }

    private static void verifyGuardPoses(Path assets, JsonObject animations) throws Exception {
        var gson = KeyFramesAdapter.GEO_GSON;
        var raw = gson.fromJson(readJson(assets.resolve("geo/entity/valkyrie_guard.geo.json")), Model.class);
        var model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
        var head = model.getBone("head").orElseThrow();
        assertTrue(head.getPivotY() == 24 && head.getParent().getName().equals("body"), "Valkyrie neck pivot");
        for (String side : List.of("left", "right")) {
            assertTrue(model.getBone("forearm_" + side).orElseThrow().getParent().getName().equals("arm_" + side)
                            && model.getBone("shin_" + side).orElseThrow().getParent().getName().equals("leg_" + side)
                            && model.getBone("wing_" + side).orElseThrow().getParent().getName().equals("body"),
                    "Detached guard joint on " + side);
        }
        var lance = model.getBone("lance").orElseThrow();
        assertTrue(lance.getParent().getName().equals("forearm_right") && lance.getPivotY() < lance.getParent().getPivotY(),
                "The lance must pivot at the right hand");
        var baked = gson.fromJson(animations, BakedAnimations.class);
        assertTrue(baked.animations().size() == 18, "GeckoLib must bake all eighteen Guard clips");
        for (Attack attack : Attack.values()) {
            if (attack != Attack.NONE) {
                assertTrue(baked.getAnimation(attack.animationName()).length() == attack.durationTicks(),
                        "Animation length must match server ticks for " + attack);
            }
        }
        for (var clip : baked.animations().values()) {
            for (double tick = 0; tick <= clip.length(); tick += 0.25) {
                var rotations = new HashMap<String, Quaternionf>();
                for (var bone : clip.boneAnimations()) {
                    var frames = bone.rotationKeyFrames();
                    var rotation = new Quaternionf().rotationZYX(sample(frames.zKeyframes(), tick),
                            sample(frames.yKeyframes(), tick), sample(frames.xKeyframes(), tick));
                    assertTrue(rotation.isFinite(), "Invalid rotation in " + clip.name() + " at " + tick);
                    rotations.put(bone.boneName(), rotation);
                }
                var torso = new Quaternionf(rotations.get("root")).mul(rotations.get("body"));
                assertTrue(new Quaternionf(torso).mul(rotations.get("head")).transform(new Vector3f(0, 1, 0)).y > 0,
                        "Inverted head in " + clip.name() + " at " + tick);
                for (String side : List.of("left", "right")) {
                    assertTrue(rotations.get("forearm_" + side).angle() < Math.toRadians(150)
                                    && rotations.get("shin_" + side).angle() < Math.toRadians(150),
                            "Overextended limb in " + clip.name() + " at " + tick);
                }
                if ((clip.name().equals("melee_attack") && tick == 8)
                        || (clip.name().equals("skill_spear_lunge") && tick >= 12 && tick <= 16)
                        || (clip.name().equals("skill_twin_pierce") && (tick == 8 || tick == 19))) {
                    var tip = torso.mul(rotations.get("arm_right")).mul(rotations.get("forearm_right"))
                            .mul(rotations.get("lance")).transform(new Vector3f(0, 0, -1));
                    assertTrue(tip.z < -0.9F, "Lance must point forward at contact in " + clip.name() + " at " + tick);
                }
            }
        }
    }

    private static float sample(List<? extends Keyframe<?>> frames, double time) {
        if (frames.isEmpty()) return 0;
        for (var frame : frames) {
            if (time < frame.length()) {
                return (float) frame.easingType().apply(new AnimationPoint(frame, time, frame.length(),
                        frame.startValue().get(), frame.endValue().get()));
            }
            time -= frame.length();
        }
        return (float) frames.getLast().endValue().get();
    }

    private static Set<Attack> verifyValkyrieGuardKits() {
        var pillarRoles = List.of(GuardArchetype.VANGUARD_LANCER, GuardArchetype.GALE_PLUME,
                GuardArchetype.STORM_HERALD, GuardArchetype.AEGIS_WARDEN,
                GuardArchetype.MIRAGE_BLADE, GuardArchetype.DAWNBRINGER);
        var pillarSkills = List.of(
                List.of(Attack.SPEAR_LUNGE, Attack.TWIN_PIERCE), List.of(Attack.WING_WIND_SLASH, Attack.GALE_BACKSTEP),
                List.of(Attack.SKYBOLT_MARK, Attack.RADIANT_ORBS), List.of(Attack.AEGIS_BRACE, Attack.HALBERD_SLAM),
                List.of(Attack.FLANK_BLINK_SLASH, Attack.WHIRLWIND_SPIN), List.of(Attack.HEAVEN_JAVELIN, Attack.DAWN_DIVE));
        assertTrue(ValkyrieGuardEntity.ARENA_GUARD_COUNT == 6 && GuardArchetype.values().length == 6,
                "The Silver throne room needs exactly six guard archetypes");
        var skills = EnumSet.noneOf(Attack.class);
        var animationNames = new HashSet<String>();
        animationNames.add(Attack.MELEE.animationName());
        for (int slot = 0; slot < pillarRoles.size(); slot++) {
            GuardArchetype archetype = GuardArchetype.byId(slot);
            assertTrue(archetype == pillarRoles.get(slot) && archetype.id() == slot,
                    "Guard pillar needs the correct persisted archetype at slot " + slot);
            List<Attack> kit = List.of(archetype.skillA(), archetype.skillB());
            assertTrue(kit.equals(pillarSkills.get(slot)), "Unexpected kit for " + archetype + ": " + kit);
            for (Attack skill : kit) {
                assertTrue(skill != Attack.NONE && skill != Attack.MELEE && skills.add(skill),
                        "Each simple skill must belong to one guard: " + skill);
                assertTrue(animationNames.add(skill.animationName()), "Duplicate guard attack clip: " + skill.animationName());
            }
        }
        assertTrue(skills.size() == 12 && Attack.values().length == 14,
                "The guard attack table must contain twelve skills, ordinary melee and the idle sentinel");
        return skills;
    }

    private static String guardTranslation(JsonObject lang, String locale, String key) {
        var translation = lang.get(key);
        assertTrue(translation != null && translation.isJsonPrimitive() && translation.getAsJsonPrimitive().isString()
                && !translation.getAsString().isBlank(), locale + " lacks " + key);
        return translation.getAsString();
    }

    private static void verifyDungeonHeightsAndExpandedSilverHall() {
        RandomSource rng = RandomSource.create(20261214L);
        int[] terrains = {0, 40, 80, 120, 160, 200, 240};

        // 1. Gold Dungeon (Solar Citadel) elevated & strictly height-clamped (keel -22 .. Solar Crown peak +30)
        for (int terrain : terrains) {
            for (int i = 0; i < 64; i++) {
                int y = DungeonAltitude.pickGoldY(terrain, 0, 256, rng);
                assertTrue(y >= 118 && y <= 174, "Gold Dungeon Y out of elevated range: " + y);
                assertTrue(y - 22 >= 0 && y + 30 <= 255, "Gold Dungeon exceeded Aether 0..255 build height at Y=" + y);
                int tightY = DungeonAltitude.pickGoldY(terrain, 0, 180, rng);
                assertTrue(tightY - 22 >= 0 && tightY + 30 <= 179, "Gold Dungeon exceeded tight 0..180 ceiling at Y=" + tightY);
            }
        }

        // 2. Silver Dungeon (Silver Acropolis) elevated & strictly height-clamped
        for (int terrain : terrains) {
            for (int i = 0; i < 64; i++) {
                int y = DungeonAltitude.pickSilverY(terrain, 0, 256, 112, 176, 2, 34, 56, rng);
                assertTrue(y >= 112 && y <= 176, "Silver Dungeon Y out of elevated range: " + y);
                assertTrue(y - 8 >= 0 && y + SilverAcropolisLayout.LOCAL_MAX_Y <= 255,
                        "Silver Dungeon exceeded Aether 0..255 build height at Y=" + y);
                int tightY = DungeonAltitude.pickSilverY(terrain, 0, 192, 112, 176, 2, 34, 56, rng);
                assertTrue(tightY - 8 >= 0 && tightY + SilverAcropolisLayout.LOCAL_MAX_Y <= 191,
                        "Silver Dungeon exceeded tight 0..192 ceiling at Y=" + tightY);
            }
        }

        // 3. Expanded Silver Grand Throne Hall dimensions, flat floor vs elevated throne, & 4-way rotation parity
        int interiorW = SilverAcropolisLayout.ARENA_MAX_X - SilverAcropolisLayout.ARENA_MIN_X - 1;
        int interiorL = SilverAcropolisLayout.ARENA_MAX_Z - SilverAcropolisLayout.ARENA_MIN_Z - 1;
        assertTrue(interiorW == 36 && interiorL == 39,
                "Expanded Silver arena must be 36x39 interior, got " + interiorW + "x" + interiorL);
        assertTrue(SilverAcropolisLayout.THRONE_WALK_Y == SilverAcropolisLayout.ARENA_WALK_Y + 3,
                "Royal Throne must sit 3 blocks above the flat combat floor");
        assertTrue(SilverAcropolisLayout.GUARD_PERCH_Y > SilverAcropolisLayout.ARENA_WALK_Y,
                "Valkyrie Guards must perch above the flat combat floor");

        BlockPos rearOrigin = new BlockPos(120, 148, -64);
        BlockPos[] probeLocals = {
                new BlockPos(8, 5, 30),
                new BlockPos(15, 5, 30),
                new BlockPos(22, 5, 30),
                new BlockPos(15, 8, -6),
                new BlockPos(-7, -5, -13),
                new BlockPos(38, 42, 30)
        };
        for (Rotation rot : Rotation.values()) {
            for (BlockPos local : probeLocals) {
                BlockPos world = SilverAcropolisLayout.toWorld(rearOrigin, rot, local.getX(), local.getY(), local.getZ());
                BlockPos roundTrip = SilverAcropolisLayout.toLocal(rearOrigin, rot, world);
                assertTrue(local.equals(roundTrip), "Silver local/world rotation round-trip failed for " + rot + " at " + local);
            }
            var arenaBox = SilverAcropolisLayout.arenaBoundingBox(rearOrigin, rot);
            AABB roomBounds = AABB.of(arenaBox);
            BlockPos cupolaCrown = SilverAcropolisLayout.toWorld(rearOrigin, rot, 15, 42, 14);
            assertTrue(ExcaliburGeometry.insideTemple(roomBounds,
                            cupolaCrown.getX() + 0.5, cupolaCrown.getY() + 0.5, cupolaCrown.getZ() + 0.5),
                    "Excalibur roof protection/recovery must cover the Celestial Cupola for " + rot);
        }
    }

    private static void verifySilverThroneRoom(Path resources, Path structureJson) throws Exception {
        Path jar = Path.of(SilverDungeonStructure.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var aether = new ZipFile(jar.toFile())) {
            for (String crystal : List.of("fire_ball", "ice_ball")) {
                assertTrue(aether.getEntry("assets/aether/textures/entity/projectile/crystals/" + crystal + ".png") != null,
                        "Aether crystal texture missing for " + crystal);
            }
            String structureId = "data/aether/worldgen/structure/silver_dungeon.json";
            JsonObject original;
            try (var reader = new InputStreamReader(aether.getInputStream(aether.getEntry(structureId)), StandardCharsets.UTF_8)) {
                original = JsonParser.parseReader(reader).getAsJsonObject();
            }
            JsonObject override = readJson(structureJson);
            assertTrue(new JsonPrimitive("aether_reforged:silver_acropolis").equals(override.remove("type")),
                    "Silver Dungeon must resolve to the throne-room structure wrapper");
            original.remove("type");
            // Validate elevated height settings are higher than vanilla yet strictly under Aether's 0..255 build height
            int origMinY = original.remove("minY").getAsInt();
            int origMaxY = original.remove("maxY").getAsInt();
            int origAboveTerrain = original.remove("aboveTerrain").getAsInt();
            original.remove("rangeY");
            int newMinY = override.remove("minY").getAsInt();
            int newMaxY = override.remove("maxY").getAsInt();
            int newAboveTerrain = override.remove("aboveTerrain").getAsInt();
            int newRangeY = override.remove("rangeY").getAsInt();
            assertTrue(newMinY > origMinY && newMaxY > origMaxY && newAboveTerrain > origAboveTerrain && newRangeY > 0,
                    "Silver Dungeon override must raise generation altitude above vanilla");
            assertTrue(newMaxY + SilverAcropolisLayout.LOCAL_MAX_Y <= 255,
                    "Silver Dungeon maximum cupola peak must stay strictly below Aether build ceiling 255");
            assertTrue(original.equals(override),
                    "The Silver Dungeon override must preserve every non-height Aether placement and processor setting");

            String templateId = "data/aether/structure/silver_dungeon/boss_room.nbt";
            CompoundTag oldRoom;
            try (var stream = aether.getInputStream(aether.getEntry(templateId))) {
                oldRoom = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
            }
            Path thronePath = resources.resolve("data/aether_reforged/structure/silver_dungeon/throne_room.nbt");
            CompoundTag throneRoom = NbtIo.readCompressed(thronePath, NbtAccounter.unlimitedHeap());
            ListTag size = throneRoom.getList("size", Tag.TAG_INT);
            assertTrue(size.equals(oldRoom.getList("size", Tag.TAG_INT)), "Silver throne room must have the original template's bounds");
            assertTrue(throneRoom.getList("entities", Tag.TAG_COMPOUND).isEmpty(),
                    "Silver throne room mobs must be placed through the linked structure markers");

            var originalBlocks = silverRoomBlocks(oldRoom);
            var throneBlocks = silverRoomBlocks(throneRoom);
            // Check the actual roof at the arena center with the Queen at charge height.
            int roofY = size.getInt(1) - 1;
            float aboveHilt = roofY + 0.5F - (3 + 1.85F + ExcaliburGeometry.HILT_HEIGHT);
            var pillar = ExcaliburGeometry.pillar(1);
            var bounds = new net.minecraft.world.phys.AABB(0, 0, 0, size.getInt(0), size.getInt(1), size.getInt(2));
            for (int layer = 0; layer <= 8; layer++) {
                assertTrue(ExcaliburGeometry.insideTemple(bounds, 10.5, roofY + layer + .5, 16.5),
                        "Locked ceiling layer " + layer + " was excluded from the charge");
            }
            assertTrue(!ExcaliburGeometry.insideTemple(bounds, -.5, roofY + 2, 16.5)
                    && !ExcaliburGeometry.insideTemple(bounds, 10.5, bounds.maxY + 43, 16.5),
                    "The temple exception must be bounded");
            int roofHits = 0;
            for (var entry : throneBlocks.entrySet()) {
                BlockPos pos = entry.getKey();
                if (pos.getY() != roofY || Math.hypot(pos.getX() - 10, pos.getZ() - 16) > pillar.radiusAt(aboveHilt)) continue;
                String id = entry.getValue().name();
                if (id.equals("aether:locked_angelic_stone") || id.equals("aether:locked_light_angelic_stone")) roofHits++;
            }
            assertTrue(aboveHilt > 0 && aboveHilt < pillar.height() && roofHits >= 80,
                    "The pillar should intersect the locked roof over the Silver arena");
            for (var entry : originalBlocks.entrySet()) {
                BlockPos pos = entry.getKey();
                RoomBlock block = entry.getValue();
                if (pos.getX() == 0 || pos.getX() == size.getInt(0) - 1 || pos.getZ() == 0 || pos.getZ() == size.getInt(2) - 1
                        || pos.getY() == size.getInt(1) - 1 || block.name().contains("doorway") || block.name().equals("aether:treasure_chest")
                        || "Treasure Chest".equals(block.data().getString("metadata"))) {
                    assertTrue(block.equals(throneBlocks.get(pos)), "Silver throne room changed the shell, doorway or chest at " + pos);
                }
            }
            var markers = new HashMap<String, BlockPos>();
            for (var entry : throneBlocks.entrySet()) {
                RoomBlock block = entry.getValue();
                if ("DATA".equals(block.data().getString("mode"))) {
                    String metadata = block.data().getString("metadata");
                    assertTrue(markers.put(metadata, entry.getKey()) == null, "Repeated Silver throne room marker " + metadata);
                }
            }
            assertTrue(markers.size() == ValkyrieGuardEntity.ARENA_GUARD_COUNT + 2,
                    "Silver throne room needs six guard markers, one Queen marker and the original chest marker");
            assertTrue(new BlockPos(11, 6, 4).equals(markers.get("Queen Throne"))
                            && new BlockPos(10, 2, 8).equals(markers.get("Treasure Chest")),
                    "Silver throne and treasure chest need their expected placement markers");
            int[] pairZ = {21, 16, 11};
            int[] landingZ = {20, 16, 12};
            for (int pair = 0; pair < pairZ.length; pair++) {
                for (int side = 0; side < 2; side++) {
                    String marker = "Guard " + (pair * 2 + side);
                    BlockPos expected = new BlockPos(side == 0 ? 5 : 16, pair == 2 ? 7 : 6, pairZ[pair]);
                    assertTrue(expected.equals(markers.get(marker)), "Misaligned Silver throne room marker " + marker);
                    assertTrue("aether:pillar_top".equals(throneBlocks.get(expected.below()).name()), marker + " must stand on a flat capital");
                    assertTrue("aether:pillar".equals(throneBlocks.get(expected.below(2)).name()), marker + " needs an intact pillar shaft");
                    for (int y = 1; y <= 3; y++) {
                        assertTrue("minecraft:air".equals(throneBlocks.get(expected.above(y)).name()), marker + " must have room to leap");
                    }
                    BlockPos landing = new BlockPos(side == 0 ? 8 : 13, pair == 2 ? 3 : 2, landingZ[pair]);
                    assertTrue("aether:locked_angelic_stone".equals(throneBlocks.get(landing.below()).name()),
                            marker + " must land on the arena floor");
                    for (int y = 0; y < 3; y++) {
                        assertTrue("minecraft:air".equals(throneBlocks.get(landing.above(y)).name()),
                                marker + " needs standing clearance at its wave landing point");
                    }
                }
            }
        }
    }

    private static Map<BlockPos, RoomBlock> silverRoomBlocks(CompoundTag template) {
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        ListTag blocks = template.getList("blocks", Tag.TAG_COMPOUND);
        var result = new HashMap<BlockPos, RoomBlock>();
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompound(i);
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            BlockPos position = new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
            assertTrue(result.put(position, new RoomBlock(palette.getCompound(block.getInt("state")), block.getCompound("nbt"))) == null,
                    "Repeated Silver throne room position " + position);
        }
        return result;
    }

    private record RoomBlock(CompoundTag state, CompoundTag data) {
        String name() {
            return state.getString("Name");
        }
    }

    private static JsonObject readJson(Path path) throws Exception {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static void verifySolarArmillary() {
        Set<Integer> rays = Set.of(18, 19, 21, 22, 23, 24, 25, 26, 27, 29);
        for (int card = 16; card <= 29; card++) {
            assertTrue(SolarArmillary.isRayCard(card, false) == rays.contains(card), "Ray classification " + card);
            boolean phaseTwo = rays.contains(card) && card != 19 && card != 22;
            assertTrue(SolarArmillary.isRayCard(card, true) == phaseTwo, "Second deck ray classification " + card);
        }
        var clock = new SolarArmillary();
        clock.tick(false, false, false);
        assertTrue(clock.charge(1) == 0 && clock.laserAlignBlend(1) == 0, "Dormant armillary");
        for (int i = 0; i < 32; i++) clock.tick(true, false, false);
        assertTrue(clock.charge(1) == 1, "Awakening must fully charge the conduit");
        for (boolean firing : List.of(true, false)) {
            for (int tick = 0; tick < 12; tick++) {
                float before = clock.laserAlignBlend(1);
                clock.tick(true, firing, false);
                float mid = clock.laserAlignBlend(0.5F);
                float after = clock.laserAlignBlend(1);
                assertTrue(clock.laserAlignBlend(0) == before && Math.abs(after - before) < 0.35F
                                && (firing ? before <= mid && mid <= after : before >= mid && mid >= after),
                        "Focus blend must interpolate continuously through tick " + tick);
            }
            assertTrue(clock.laserAlignBlend(1) == (firing ? 1 : 0), "Focus must reach both exact endpoints");
        }
        for (int tick = 0; tick < 10; tick++) clock.tick(true, false, true);
        assertTrue(clock.frost(1) == 1 && clock.orbitTime(0) == clock.orbitTime(1)
                        && clock.spinTime(0) == clock.spinTime(1), "Frozen rings must stall");

        assertTrue(SolarArmillary.RING_COUNT == 4, "Four armillary rings");
        var axes = new ArrayList<Vector3f>();
        for (int ring = 0; ring < SolarArmillary.RING_COUNT; ring++) {
            assertTrue(SolarArmillary.radius(ring) > (ring == 0 ? 0 : SolarArmillary.radius(ring - 1)),
                    "Ring radii must nest");
            var axis = SolarArmillary.orientation(ring, 0, 0, 0, 0, 0).transform(new Vector3f(0, 0, 1));
            var later = SolarArmillary.orientation(ring, 70, 0, 0, 0, 0).transform(new Vector3f(0, 0, 1));
            assertTrue(axis.distance(later) > 0.01F && axes.stream().noneMatch(a -> a.distance(axis) < 0.01F),
                    "Independent moving axes for ring " + ring);
            axes.add(axis);
            for (float pitch : new float[]{-90, -31, 0, 48, 90}) {
                for (float yaw : new float[]{-179, 0, 57, 180}) {
                    Vec3 aim = Vec3.directionFromRotation(pitch, yaw);
                    for (float time : new float[]{0, 20.5F, 311}) {
                        Vector3f normal = SolarArmillary.orientation(ring, time, time * 3, 1, yaw, pitch)
                                .transform(new Vector3f(0, 0, 1));
                        assertTrue(aim.distanceTo(new Vec3(normal)) < 0.0004,
                                "All focused ring normals must match the aim vector at every spin phase");
                    }
                }
            }
        }
        Vec3 eye = SolarSanctumArenaLoader.eyeAnchor(-512, 1024);
        Vec3 core = new Vec3(-510.5, 67.5, 1034.5);
        assertTrue(SolarArmillary.conduitPoint(eye, core, 0).distanceTo(eye) < 1e-6
                        && SolarArmillary.conduitPoint(eye, core, 1).distanceTo(core) < 1e-6
                        && SolarArmillary.conduitPoint(eye, core, 0.5).y < (eye.y + core.y) * 0.5,
                "Curved energy stream must connect the north pupil to the moving core");
    }

    private static void verifyMixins() throws Exception {
        String metadata = Files.readString(Path.of("src/main/templates/META-INF/neoforge.mods.toml"));
        var configs = java.util.regex.Pattern.compile("\\[\\[mixins]]\\s+config\\s*=\\s*\"([^\"]+)\"").matcher(metadata);
        var classes = new HashSet<String>();
        while (configs.find()) {
            JsonObject config = readJson(Path.of("src/main/resources").resolve(configs.group(1)));
            for (String side : List.of("client", "mixins", "server")) {
                if (config.has(side)) {
                    for (var entry : config.getAsJsonArray(side)) {
                        String name = config.get("package").getAsString() + "." + entry.getAsString();
                        assertTrue(classes.add(name), "Duplicate mixin registration " + name);
                    }
                }
            }
            if (config.has("client")) {
                var plugin = new net.xuwu.aetherreforged.compat.SolarRendererPlugin();
                assertTrue(config.get("plugin").getAsString().equals(plugin.getClass().getName()), "Renderer plugin missing");
                for (String mod : List.of("embeddium", "sodium", "rubidium", "sodiumdynamiclights", "vanilla")) {
                    plugin.configure(id -> id.equals("curios") || id.equals(mod));
                    boolean vanilla = mod.equals("vanilla") || mod.equals("sodiumdynamiclights");
                    for (var entry : config.getAsJsonArray("client")) {
                        String name = entry.getAsString();
                        boolean common = java.util.Set.of(
                                "BossHealthOverlayMixin", "GuardMusicMixin", "MusicManagerMixin", "MinecraftMixin", "LightTextureAccessor",
                                "AetherGuiHooksMixin", "AccessoriesClientMixin").contains(name);
                        assertTrue(plugin.shouldApplyMixin("", config.get("package").getAsString() + "." + name) == (vanilla || common),
                                "Unexpected terrain hook selection for " + mod + " / " + name);
                    }
                }
            }
            MixinVerification.verify(config);
        }
        Path java = Path.of("src/main/java");
        try (var files = Files.walk(java.resolve("net/xuwu/aetherreforged/mixin"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String path = java.relativize(file).toString().replace('\\', '/');
                String name = path.substring(0, path.length() - 5).replace('/', '.');
                assertTrue(classes.contains(name), "Unregistered mixin " + name);
            }
        }
        assertTrue(!classes.isEmpty(), "No mixins registered in NeoForge metadata");
    }

    private static void verifySeamlessTransferCodec() {
        var transfer = new SeamlessTransferPayload(-512, 1024, -0.25, -1.375, 0.5, -135.0F, 89.25F);
        var buffer = Unpooled.buffer();
        try {
            SeamlessTransferPayload.STREAM_CODEC.encode(buffer, transfer);
            assertTrue(transfer.equals(SeamlessTransferPayload.STREAM_CODEC.decode(buffer)) && !buffer.isReadable(),
                    "Pit transfer must preserve the signed slot origin, velocity, yaw and pitch");
            var collapse = new LunarCollapsePayload(7, 9_876_543_210L, 3584.75, -18.125);
            LunarCollapsePayload.STREAM_CODEC.encode(buffer, collapse);
            assertTrue(collapse.equals(LunarCollapsePayload.STREAM_CODEC.decode(buffer)) && !buffer.isReadable(),
                    "Mirror collapse must preserve the slot, long game clock and fractional impact position");
        } finally {
            buffer.release();
        }
    }

    private static void verifyBossRushSliderAssets(Path assets) throws Exception {
        List<String> requiredModels = List.of(
                "slip_magic_stone_asleep", "slip_magic_stone_awake", "slip_magic_stone_awake_glow",
                "slip_magic_stone_critical", "slip_magic_stone_critical_glow",
                "slip_magic_stone_critical_left", "slip_magic_stone_critical_right",
                "little_slider", "little_slider_critical", "slider_impart", "slider_impart_red",
                "blue_ray", "red_ray", "vertical_red_ray",
                "magic_circle", "ray_launcher", "final_ray_launcher", "earthshaker",
                "energy_floor_blue", "energy_floor_red", "energy_ball", "peristele"
        );
        List<String> squarePrismModels = List.of("blue_ray", "red_ray", "vertical_red_ray", "energy_ball");
        for (String modelName : requiredModels) {
            Path p = assets.resolve("models/slider/" + modelName + ".json");
            assertTrue(Files.exists(p), "Missing BossRush Slider model: " + p);
            String raw = Files.readString(p);
            assertTrue(!raw.contains("template:"), "Unremapped template: namespace in " + modelName);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            JsonArray elements = obj.getAsJsonArray("elements");
            assertTrue(elements != null && !elements.isEmpty(),
                    "Empty elements in Slider model: " + modelName);
            if ("peristele".equals(modelName)) {
                assertTrue(raw.contains("aether:block/dungeon/carved_stone")
                                && raw.contains("aether:block/construction/holystone_bricks")
                                && raw.contains("minecraft:block/smooth_stone")
                                && !raw.contains("minecraft:block/stone_bricks")
                                && !raw.contains("pillar_side"),
                        "peristele.json must match Bronze ceiling masonry (carved_stone, holystone, holystone_bricks, smooth_stone)");
            }
            if ("slider_impart".equals(modelName) || "slider_impart_red".equals(modelName)) {
                for (var el : elements) {
                    JsonArray from = el.getAsJsonObject().getAsJsonArray("from");
                    JsonArray to = el.getAsJsonObject().getAsJsonArray("to");
                    assertTrue(from.get(1).getAsDouble() == 0.0 && to.get(1).getAsDouble() > 0.0,
                            modelName + " must sit grounded at Y=0 with positive slab thickness");
                }
            }
            if (squarePrismModels.contains(modelName)) {
                assertTrue(elements.size() == 2,
                        modelName + " must use clean 2-element concentric square prism geometry, got " + elements.size());
                for (var el : elements) {
                    JsonArray from = el.getAsJsonObject().getAsJsonArray("from");
                    JsonArray to = el.getAsJsonObject().getAsJsonArray("to");
                    for (int axis = 0; axis < 3; axis++) {
                        assertTrue(from.get(axis).getAsDouble() < to.get(axis).getAsDouble(),
                                modelName + " must have strictly positive volume (from < to) on axis " + axis);
                    }
                }
            }
        }

        List<String> requiredTextures = List.of(
                "slider_asleep.png", "slider_awake.png", "slider_awake_glow.png",
                "slider_awake_critical.png", "slider_awake_critical_glow.png",
                "sentry.png", "sentry_lit.png", "sentry_critical_lit.png",
                "eye.png", "energy_shell.png", "energy_shell_red.png", "energy_core_red.png"
        );
        for (String tex : requiredTextures) {
            Path p = assets.resolve("textures/item/slider/" + tex);
            assertTrue(Files.exists(p) && Files.size(p) > 80, "Missing or empty BossRush Slider texture: " + p);
            BufferedImage img = ImageIO.read(p.toFile());
            assertTrue(img != null && img.getWidth() > 0 && img.getHeight() > 0, "Unreadable Slider PNG: " + tex);
        }

        // Verify ported BossRush Slider Phase 1 & Phase 2 music OGGs, sounds.json, and Aether boss_music tag
        Path soundsJson = assets.resolve("sounds.json");
        assertTrue(Files.exists(soundsJson), "Missing sounds.json");
        JsonObject soundsObj = JsonParser.parseString(Files.readString(soundsJson)).getAsJsonObject();
        assertTrue(soundsObj.has("music.slider_phase1") && soundsObj.has("music.slider_phase2"),
                "sounds.json must declare music.slider_phase1 and music.slider_phase2");
        assertTrue(Files.exists(assets.resolve("sounds/music/slider_phase1.ogg"))
                        && Files.size(assets.resolve("sounds/music/slider_phase1.ogg")) > 100_000,
                "Missing or invalid slider_phase1.ogg");
        assertTrue(Files.exists(assets.resolve("sounds/music/slider_phase2.ogg"))
                        && Files.size(assets.resolve("sounds/music/slider_phase2.ogg")) > 100_000,
                "Missing or invalid slider_phase2.ogg");
        Path bossMusicTag = assets.getParent().getParent().resolve("data/aether/tags/sound_event/boss_music.json");
        assertTrue(Files.exists(bossMusicTag) && Files.readString(bossMusicTag).contains("aether_reforged:music.slider_phase2"),
                "Aether boss_music tag must register Slider phase 1 & phase 2 music");
    }

    private static void verifyBossRushSunAssetsAndSanctum(Path res, Path assets) throws Exception {
        List<String> sunModels = List.of(
                "scorching_sun_giant_spirit", "frozen_sun_giant_spirit", "shadow_sun_giant_spirit",
                "fireball", "iceball", "fireray", "sun_altar", "sun_stone_tablet", "yellow_ray",
                "altar_fireball", "magical_circle_22", "blue_ray", "magical_circle_23", "stonewall_23",
                "barrier_24", "magical_circle_25", "stone_cone_25", "ice_arrow", "sun_arrow",
                "fireghost", "lava_lake", "lava_ray", "magical_circle_29",
                "stonewall_29_1", "stonewall_29_2", "stonewall_29_3"
        );
        for (String name : sunModels) {
            Path p = assets.resolve("models/sun/" + name + ".json");
            assertTrue(Files.exists(p), "Missing Boss 2 Sun model: " + p);
            String raw = Files.readString(p);
            assertTrue(!raw.contains("template:"), "Unremapped template: namespace in sun model " + name);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            JsonArray elements = obj.getAsJsonArray("elements");
            assertTrue(elements != null && !elements.isEmpty(), "Empty elements in sun model: " + name);
            JsonObject textures = obj.getAsJsonObject("textures");
            for (var material : textures.entrySet()) {
                String location = material.getValue().getAsString();
                if (location.startsWith("aether_reforged:")) {
                    Path texture = assets.resolve("textures/" + location.substring(location.indexOf(':') + 1) + ".png");
                    assertTrue(ImageIO.read(texture.toFile()) != null, "Unreadable Sun Spirit texture " + texture);
                }
            }
            for (var el : elements) {
                for (var face : el.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                    String texture = face.getValue().getAsJsonObject().get("texture").getAsString();
                    assertTrue(!texture.startsWith("#") || textures.has(texture.substring(1)),
                            "Unbound " + texture + " in " + name + " on " + face.getKey());
                }
                JsonArray from = el.getAsJsonObject().getAsJsonArray("from");
                JsonArray to = el.getAsJsonObject().getAsJsonArray("to");
                for (int axis = 0; axis < 3; axis++) {
                    assertTrue(from.get(axis).getAsDouble() <= to.get(axis).getAsDouble(),
                            "Sun model " + name + " has inverted element bounds on axis " + axis);
                }
            }
        }

        // Verify ported Boss 2 music, sounds.json & boss_music tag
        JsonObject soundsObj = JsonParser.parseString(Files.readString(assets.resolve("sounds.json"))).getAsJsonObject();
        assertTrue(soundsObj.has("music.sun_phase1") && soundsObj.has("music.sun_phase2"),
                "sounds.json must declare music.sun_phase1 and music.sun_phase2");
        assertTrue(Files.exists(assets.resolve("sounds/music/sun_phase1.ogg"))
                        && Files.size(assets.resolve("sounds/music/sun_phase1.ogg")) > 100_000,
                "Missing or invalid sun_phase1.ogg");
        assertTrue(Files.exists(assets.resolve("sounds/music/sun_phase2.ogg"))
                        && Files.size(assets.resolve("sounds/music/sun_phase2.ogg")) > 100_000,
                "Missing or invalid sun_phase2.ogg");
        String bossMusicRaw = Files.readString(res.resolve("data/aether/tags/sound_event/boss_music.json"));
        assertTrue(bossMusicRaw.contains("aether_reforged:music.sun_phase1")
                        && bossMusicRaw.contains("aether_reforged:music.sun_phase2"),
                "boss_music.json must include sun_phase1 and sun_phase2");

        // Verify custom dimension solar_sanctum JSONs & blockstates
        JsonObject dimType = JsonParser.parseString(Files.readString(res.resolve("data/aether_reforged/dimension_type/solar_sanctum.json"))).getAsJsonObject();
        assertTrue(dimType.get("min_y").getAsInt() == -64 && dimType.get("height").getAsInt() == 320,
                "solar_sanctum dimension_type must cover Y=-64..255 (height 320)");
        JsonObject dim = JsonParser.parseString(Files.readString(res.resolve("data/aether_reforged/dimension/solar_sanctum.json"))).getAsJsonObject();
        assertTrue("aether_reforged:solar_sanctum".equals(dim.get("type").getAsString()), "solar_sanctum dimension type mismatch");
        assertTrue(Files.exists(assets.resolve("blockstates/solar_sanctum_portal.json")), "Missing solar_sanctum_portal blockstate");
        assertTrue(Files.exists(assets.resolve("blockstates/solar_sanctum_return_portal.json")), "Missing solar_sanctum_return_portal blockstate");

        // Check the arena floor and the north sculpture as well as the ARS3 envelope.
        Path arenaBin = res.resolve("data/aether_reforged/solar_sanctum/arena.bin.gz");
        assertTrue(Files.exists(arenaBin) && Files.size(arenaBin) > 500_000, "Missing or truncated Solar Sanctum arena.bin.gz");
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(arenaBin)))) {
            byte[] magic = new byte[4];
            in.readFully(magic);
            assertTrue("ARS3".equals(new String(magic, StandardCharsets.US_ASCII)), "Invalid arena.bin.gz magic (expected ARS3)");
            int palCount = in.readUnsignedShort();
            assertTrue(palCount >= 20, "Unexpectedly small Solar Sanctum arena palette: " + palCount);
            String[] palette = new String[palCount];
            for (int i = 0; i < palCount; i++) {
                int len = in.readUnsignedShort();
                byte[] b = new byte[len];
                in.readFully(b);
                String st = new String(b, StandardCharsets.UTF_8);
                palette[i] = st;
                assertTrue(!st.contains("command_block"), "arena.bin.gz must not contain command_block: " + st);
            }
            int runCount = in.readInt();
            assertTrue(runCount > 150_000, "Unexpectedly low Solar Sanctum RLE run count: " + runCount);
            int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            var supports = new HashSet<BlockPos>();
            var requiredSupports = new HashSet<BlockPos>();
            for (int i = 0; i < runCount; i++) {
                int x = in.readShort();
                int y = in.readShort();
                int z = in.readShort();
                String state = palette[in.readUnsignedShort()];
                int length = in.readUnsignedShort();
                if ((y == 55 && state.equals("minecraft:terracotta")) || (y == 57 && state.equals("minecraft:stone"))) {
                    for (int j = 0; j < length; j++) supports.add(new BlockPos(x + j, y, z));
                }
                if (state.equals("minecraft:sand") || state.equals("minecraft:gravel")) {
                    for (int j = 0; j < length; j++) requiredSupports.add(new BlockPos(x + j, y - 1, z));
                }
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                if (z < minZ) minZ = z;
                if (z > maxZ) maxZ = z;
            }
            assertTrue(minY == -13 && maxY == 192 && minZ == -101 && maxZ == 99, "Clipped Solar Sanctum shell or shaft");
            assertTrue(requiredSupports.size() == 308 && supports.containsAll(requiredSupports),
                    "All BossRush sand and gravel must have their original supports");
        }
        ListTag scenery = NbtIo.readCompressed(arenaBin.resolveSibling("displays.nbt"), NbtAccounter.unlimitedHeap())
                .getList("Entities", Tag.TAG_COMPOUND);
        int flames = 0, pupils = 0;
        for (int i = 0; i < scenery.size(); i++) {
            CompoundTag entity = scenery.getCompound(i);
            CompoundTag transform = entity.getCompound("transformation");
            if ("minecraft:fire".equals(entity.getCompound("block_state").getString("Name"))) flames++;
            if ("minecraft:black_concrete".equals(entity.getCompound("item").getString("id"))) {
                ListTag pos = entity.getList("Pos", Tag.TAG_DOUBLE);
                ListTag translation = transform.getList("translation", Tag.TAG_FLOAT);
                assertTrue(pos.getDouble(0) + translation.getFloat(0) == 0.5
                                && pos.getDouble(1) + translation.getFloat(1) == 92.5
                                && pos.getDouble(2) + translation.getFloat(2) == -91.5
                                && transform.getList("scale", Tag.TAG_FLOAT).getFloat(1) == 13.0F,
                        "Giant Sun Eye must retain the exact original display anchor and pupil height");
                pupils++;
            }
        }
        assertTrue(scenery.size() == 5 && flames == 4 && pupils == 1, "Missing braziers or transformed Sun Spirit pupil");
        assertTrue(new Vec3(-511.5, 92.5, 932.5).equals(SolarSanctumArenaLoader.eyeAnchor(-512, 1024)),
                "The solar conduit must use the original north eye anchor in every arena slot");
        for (String name : List.of("solar_frost_vignette", "solar_heat_vignette")) {
            assertTrue(Files.notExists(assets.resolve("textures/gui/" + name + ".png")), "Obsolete vignette " + name);
        }
        Path sources = Path.of("src/main/java/net/xuwu/aetherreforged");
        for (String name : List.of("SolarDeityEye", "SolarDeityMesh", "SolarDeityRenderer")) {
            assertTrue(Files.notExists(sources.resolve("client/vfx/" + name + ".java")), "Obsolete renderer " + name);
        }
        String network = Files.readString(sources.resolve("network/ModNetworking.java"));
        assertTrue(!network.contains("SolarDeityEffectPayload") && !network.contains("solar_deity_effect"),
                "Removed solar screen effect must not be networked");
        for (String material : List.of("scorching_core", "frozen_core")) {
            BufferedImage core = ImageIO.read(assets.resolve("textures/item/sun/" + material + ".png").toFile());
            assertTrue(core != null && core.getWidth() == 16 && core.getHeight() == 16,
                    "Expected a pixel-art solar core sprite " + material);
            verifyPaintedTile(core, material, 0, 0, 16, 16);
        }
        BufferedImage atlas = ImageIO.read(assets.resolve("textures/entity/sun_armillary.png").toFile());
        assertTrue(atlas != null && atlas.getWidth() == 64 && atlas.getHeight() == 32,
                "Ring and conduit UVs require the 64x32 armillary texture");
        for (int row : List.of(0, 16)) {
            verifyPaintedTile(atlas, "band", 0, row, 16, 6);
            verifyPaintedTile(atlas, "inlay", 16, row, 16, 6);
            verifyPaintedTile(atlas, "bezel", 8, row + 10, 8, 6);
            verifyPaintedTile(atlas, "corona", 32, row, 16, 16);
        }
        verifyPaintedTile(atlas, "conduit sleeve", 48, 0, 16, 8);
        verifyPaintedTile(atlas, "conduit core", 48, 8, 16, 4);

        // Verify Servant rename in zh_cn.json
        JsonObject zh = JsonParser.parseString(Files.readString(assets.resolve("lang/zh_cn.json"))).getAsJsonObject();
        assertTrue("烈阳巨灵奴仆".equals(zh.get("entity.aether_reforged.remastered_sun_spirit").getAsString()),
                "remastered_sun_spirit must be renamed to 烈阳巨灵奴仆");
        assertTrue("传奇烈阳巨灵".equals(zh.get("entity.aether_reforged.legendary_sun_spirit").getAsString()),
                "legendary_sun_spirit must be named 传奇烈阳巨灵");
    }

    private static void verifyPaintedTile(BufferedImage image, String name, int x, int y, int width, int height) {
        var shades = new HashSet<Integer>();
        for (int row = y; row < y + height; row++) {
            for (int col = x; col < x + width; col++) {
                int pixel = image.getRGB(col, row);
                if ((pixel >>> 24) > 0) shades.add(pixel & 0xFFFFFF);
            }
        }
        assertTrue(shades.size() >= 3, "Empty or flat solar tile " + name);
    }

    private static void verifyBedrockRotationSign(Path animPath, String animName, String boneName,
                                                  boolean expectNegativeX, String message) throws Exception {
        JsonObject animRoot = JsonParser.parseString(Files.readString(animPath)).getAsJsonObject();
        JsonObject rot = animRoot.getAsJsonObject("animations")
                .getAsJsonObject(animName)
                .getAsJsonObject("bones")
                .getAsJsonObject(boneName)
                .getAsJsonObject("rotation");
        double extremeX = 0.0;
        if (rot.has("vector")) {
            extremeX = rot.getAsJsonArray("vector").get(0).getAsDouble();
        } else {
            for (String k : rot.keySet()) {
                JsonObject frame = rot.getAsJsonObject(k);
                JsonArray vec = frame.has("post")
                        ? frame.getAsJsonObject("post").getAsJsonArray("vector")
                        : frame.getAsJsonArray("vector");
                double x = vec.get(0).getAsDouble();
                if (Math.abs(x) > Math.abs(extremeX)) {
                    extremeX = x;
                }
            }
        }
        assertTrue(expectNegativeX ? extremeX < -10.0 : extremeX > 5.0,
                message + " (got peak rotX=" + extremeX + ")");
    }

    private static void verifyGeoBoneRestRotation(Path geoPath, String boneName, int axis, double expectedDeg, String message) throws Exception {
        JsonObject geoRoot = JsonParser.parseString(Files.readString(geoPath)).getAsJsonObject();
        JsonArray bones = geoRoot.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        for (var el : bones) {
            JsonObject b = el.getAsJsonObject();
            if (boneName.equals(b.get("name").getAsString())) {
                JsonArray rot = b.getAsJsonArray("rotation");
                assertTrue(rot != null && Math.abs(rot.get(axis).getAsDouble() - expectedDeg) < 0.01,
                        message + " (expected " + expectedDeg + ", got " + rot + ")");
                return;
            }
        }
        throw new AssertionError("Missing bone in geo.json: " + boneName);
    }

    private static void verifyBossAssets(Path assets, String id, List<String> requiredAnims, List<String> requiredTextures) throws Exception {
        Path geoPath = assets.resolve("geo/entity/" + id + ".geo.json");
        assertTrue(Files.exists(geoPath), "Missing geo.json: " + geoPath);
        JsonObject geoRoot = JsonParser.parseString(Files.readString(geoPath)).getAsJsonObject();
        JsonArray geoms = geoRoot.getAsJsonArray("minecraft:geometry");
        assertTrue(geoms != null && !geoms.isEmpty(), "Empty minecraft:geometry in " + id);
        JsonArray bones = geoms.get(0).getAsJsonObject().getAsJsonArray("bones");
        assertTrue(bones != null && bones.size() >= 8, "Too few articulated bones in " + id);

        Path animPath = assets.resolve("animations/entity/" + id + ".animation.json");
        assertTrue(Files.exists(animPath), "Missing animation.json: " + animPath);
        JsonObject animRoot = JsonParser.parseString(Files.readString(animPath)).getAsJsonObject();
        JsonObject anims = animRoot.getAsJsonObject("animations");
        for (String animName : requiredAnims) {
            assertTrue(anims.has(animName), "Missing required animation '" + animName + "' in " + id);
        }

        for (String tex : requiredTextures) {
            Path texPath = assets.resolve("textures/entity/" + tex);
            assertTrue(Files.exists(texPath) && Files.size(texPath) > 100, "Missing or empty texture: " + texPath);
            if (tex.endsWith("_glowmask.png")) {
                BufferedImage img = ImageIO.read(texPath.toFile());
                assertTrue(img != null, "Unreadable glowmask PNG: " + texPath);
                int litPixels = 0;
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        if (((img.getRGB(x, y) >>> 24) & 0xFF) > 0) {
                            litPixels++;
                        }
                    }
                }
                assertTrue(litPixels > 0, "GeckoLib AutoGlowingGeoLayer requires >= 1 opaque pixel in " + tex);
            }
        }
    }

    private static void verifyStructureOverride(Path jsonPath, String expectedType) throws Exception {
        assertTrue(Files.exists(jsonPath), "Missing structure override: " + jsonPath);
        JsonObject obj = JsonParser.parseString(Files.readString(jsonPath)).getAsJsonObject();
        assertTrue(expectedType.equals(obj.get("type").getAsString()),
                "Structure " + jsonPath + " type mismatch, expected " + expectedType);
    }

    private static void verifyBronzeArenaNbt(Path nbtPath) throws Exception {
        assertTrue(Files.exists(nbtPath) && Files.size(nbtPath) > 50_000,
                "Missing or too small BossRush arena NBT: " + nbtPath);
        CompoundTag root = NbtIo.readCompressed(nbtPath, NbtAccounter.unlimitedHeap());
        assertTrue(root.getInt("DataVersion") == 3955, "Arena NBT DataVersion must be MC 1.21.1 (3955)");
        ListTag size = root.getList("size", Tag.TAG_INT);
        assertTrue(size.size() == 3 && size.getInt(0) == 44 && size.getInt(1) == 29 && size.getInt(2) == 44,
                "Arena NBT size must be exact 44x29x44");
        ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
        boolean hasCarved = false;
        boolean hasLava = false;
        boolean hasBlackstone = false;
        boolean hasSmoothStone = false;
        for (int i = 0; i < palette.size(); i++) {
            String name = palette.getCompound(i).getString("Name");
            assertTrue(!"minecraft:stone_bricks".equals(name),
                    "Arena NBT must replace all minecraft:stone_bricks with Aether Bronze Dungeon stone!");
            if ("aether:locked_carved_stone".equals(name)) hasCarved = true;
            if ("minecraft:lava".equals(name)) hasLava = true;
            if ("minecraft:polished_blackstone".equals(name)) hasBlackstone = true;
            if ("minecraft:smooth_stone".equals(name)) hasSmoothStone = true;
        }
        assertTrue(hasCarved && hasLava && hasBlackstone && hasSmoothStone,
                "Arena NBT must preserve original BossRush arena blocks while swapping stone_bricks -> locked_carved_stone");
        ListTag blocks = root.getList("blocks", Tag.TAG_COMPOUND);
        assertTrue(blocks.size() > 45_000, "Arena NBT block count unexpectedly low: " + blocks.size());

        // Verify East reward doorway opening (tx=39..40, ty=12..17, tz=21..23) is 100% cleared (shifted right to tz=24..29)
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag b = blocks.getCompound(i);
            ListTag pos = b.getList("pos", Tag.TAG_INT);
            int bx = pos.getInt(0), by = pos.getInt(1), bz = pos.getInt(2);
            if ((bx == 39 || bx == 40) && by >= 12 && by <= 17 && bz >= 21 && bz <= 23) {
                String bName = palette.getCompound(b.getInt("state")).getString("Name");
                assertTrue("minecraft:air".equals(bName) || "minecraft:light".equals(bName),
                        "East reward doorway at (" + bx + "," + by + "," + bz + ") must be unobstructed, found: " + bName);
            }
            // Verify ceiling is flush at ty=27 using Bronze Dungeon patterned masonry (zero recessed air pocket)
            if (by == 27 && bx >= 2 && bx <= 41 && bz >= 2 && bz <= 41) {
                String bName = palette.getCompound(b.getInt("state")).getString("Name");
                assertTrue("aether:locked_carved_stone".equals(bName)
                                || "aether:locked_sentry_stone".equals(bName)
                                || "aether:holystone_bricks".equals(bName)
                                || "aether:holystone".equals(bName)
                                || "aether:mossy_holystone".equals(bName)
                                || "minecraft:smooth_stone".equals(bName),
                        "Ceiling ty=27 at (" + bx + "," + bz + ") must be flush Bronze Dungeon masonry, found: " + bName);
            }
            if (by == 28 && bx >= 2 && bx <= 41 && bz >= 2 && bz <= 41) {
                String bName = palette.getCompound(b.getInt("state")).getString("Name");
                assertTrue("aether:locked_carved_stone".equals(bName),
                        "Ceiling cap ty=28 must be locked_carved_stone, found: " + bName);
            }
        }
    }

    private static void verifyCuriosTooltipsAndPatchouli(Path res, Path assets) throws Exception {
        // Curios is optional and a disabled bridge must not supply slots or item tags.
        var plugin = new net.xuwu.aetherreforged.compat.SolarRendererPlugin();
        for (boolean installed : List.of(true, false)) {
            plugin.configure(id -> installed && id.equals("curios"));
            for (String hook : List.of("AetherEquipmentUtilMixin", "AetherPhoenixArmorMixin",
                    "AetherMixinHooksCuriosMixin", "AccessoriesBreakStackMixin", "AccessoriesSlotReferenceMixin",
                    "AccessoriesEventHandlerMixin", "AetherGuiHooksMixin", "AccessoriesClientMixin")) {
                assertTrue(plugin.shouldApplyMixin("", hook) == installed, "Incorrect Curios gate " + hook);
            }
            assertTrue(AccessoryMode.resolve(false, installed) == AccessoryMode.ACCESSORIES,
                    "Disabled Curios must preserve native equipment");
            assertTrue(AccessoryMode.resolve(true, installed)
                    == (installed ? AccessoryMode.CURIOS : AccessoryMode.MISSING_CURIOS),
                    "Missing Curios must fall back with a warning");
        }
        String modsToml = Files.readString(Path.of("src/main/templates/META-INF/neoforge.mods.toml"));
        assertTrue(modsToml.contains("modId=\"curios\"") && modsToml.contains("modId=\"patchouli\""),
                "neoforge.mods.toml must declare curios and patchouli dependencies");
        assertTrue(modsToml.contains("modId=\"curios\"\ntype=\"optional\"")
                        || modsToml.contains("modId=\"curios\"\r\ntype=\"optional\""),
                "Curios dependency must be optional");
        int patchouliIdx = modsToml.indexOf("modId=\"patchouli\"");
        String patchouliBlock = modsToml.substring(patchouliIdx);
        assertTrue(patchouliBlock.contains("type=\"optional\""),
                "Patchouli dependency must be optional");
        assertTrue(!modsToml.contains("modId=\"accessories\""),
                "aether_reforged must not declare accessories as a dependency");

        Path bridge = res.resolve("curios_bridge");
        assertTrue(Files.isRegularFile(bridge.resolve("pack.mcmeta"))
                        && !Files.exists(res.resolve("data/aether_reforged/curios"))
                        && !Files.exists(res.resolve("data/curios")),
                "Curios data must only exist inside its conditional pack");
        JsonObject entityDef = readJson(bridge.resolve("data/aether_reforged/curios/entities/aether_player.json"));
        assertTrue(entityDef.getAsJsonArray("entities").contains(new JsonPrimitive("minecraft:player")),
                "Curios player entity binding missing");
        for (String slot : List.of("hands", "necklace", "ring", "back", "charm", "body")) {
            assertTrue(entityDef.getAsJsonArray("slots").contains(new JsonPrimitive(slot)),
                    "Missing Curios slot in player entity definition: " + slot);
            JsonObject slotDef = readJson(bridge.resolve("data/aether_reforged/curios/slots/" + slot + ".json"));
            int expectedSize = ("ring".equals(slot) || "charm".equals(slot)) ? 2 : 1;
            assertTrue(slotDef.get("size").getAsInt() == expectedSize,
                    "Unexpected Curios slot size for " + slot);
            JsonObject tagDef = readJson(bridge.resolve("data/curios/tags/item/" + slot + ".json"));
            assertTrue(!tagDef.get("replace").getAsBoolean() && tagDef.getAsJsonArray("values").size() > 0,
                    "Invalid Curios item tag for " + slot);
        }

        // 3. Detailed tooltips exist in BOTH zh_cn and en_us
        JsonObject zh = readJson(assets.resolve("lang/zh_cn.json"));
        JsonObject en = readJson(assets.resolve("lang/en_us.json"));
        var tooltips = net.xuwu.aetherreforged.client.compat.AetherTooltipHandler.registeredTooltips();
        assertTrue(tooltips.size() >= 65, "Expected comprehensive Aether equipment/accessory tooltip coverage, got " + tooltips.size());
        for (String mustCover : List.of(
                "aether:regeneration_stone", "aether:shield_of_repulsion", "aether:iron_bubble",
                "aether:golden_feather", "aether:ice_ring", "aether:zanite_ring", "aether:valkyrie_cape",
                "aether:agility_cape", "aether:invisibility_cloak", "aether:swet_cape",
                "aether:phoenix_chestplate", "aether:gravitite_chestplate", "aether:valkyrie_chestplate",
                "aether:neptune_chestplate", "aether:valkyrie_lance", "aether:vampire_blade",
                "aether_reforged:rematch_token", "aether_reforged:seraph_whistle")) {
            assertTrue(tooltips.containsKey(net.minecraft.resources.ResourceLocation.parse(mustCover)),
                    "Missing detailed tooltip entry for " + mustCover);
        }
        for (var entry : tooltips.entrySet()) {
            for (var line : entry.getValue()) {
                assertTrue(zh.has(line.key()) && !zh.get(line.key()).getAsString().isBlank(),
                        "Missing zh_cn tooltip key: " + line.key());
                assertTrue(en.has(line.key()) && !en.get(line.key()).getAsString().isBlank(),
                        "Missing en_us tooltip key: " + line.key());
            }
        }
        for (String extraKey : List.of(
                "tooltip.aether_reforged.book_of_lore.patchouli",
                "tooltip.aether_reforged.book_of_lore.fallback",
                "book.aether_reforged.book_of_lore.name",
                "book.aether_reforged.book_of_lore.subtitle",
                "book.aether_reforged.book_of_lore.landing")) {
            assertTrue(zh.has(extraKey) && en.has(extraKey), "Missing book/tooltip lang key: " + extraKey);
        }

        // 4. Patchouli book.json, bilingual categories/entries parity, and safe optional isolation
        JsonObject book = readJson(res.resolve("data/aether_reforged/patchouli_books/book_of_lore/book.json"));
        assertTrue(book.get("use_resource_pack").getAsBoolean(), "Patchouli book.json must set use_resource_pack=true");
        assertTrue(book.get("dont_generate_book").getAsBoolean(), "Patchouli book.json must set dont_generate_book=true");
        assertTrue("aether:book_of_lore".equals(book.get("custom_book_item").getAsString()),
                "Patchouli custom_book_item must bind to aether:book_of_lore");

        Path bookAssets = assets.resolve("patchouli_books/book_of_lore");
        Set<String> validCategories = new HashSet<>();
        try (var stream = Files.list(bookAssets.resolve("en_us/categories"))) {
            for (Path p : stream.toList()) {
                String fileName = p.getFileName().toString();
                assertTrue(fileName.endsWith(".json"), "Unexpected non-json category: " + p);
                String catId = "aether_reforged:" + fileName.substring(0, fileName.length() - 5);
                validCategories.add(catId);
                readJson(p);
                Path zhCat = bookAssets.resolve("zh_cn/categories").resolve(fileName);
                assertTrue(Files.isRegularFile(zhCat), "Missing zh_cn category: " + fileName);
                readJson(zhCat);
            }
        }
        assertTrue(validCategories.size() == 6, "Expected 6 Patchouli book categories, found " + validCategories.size());

        int entryCount = 0;
        Path enEntriesRoot = bookAssets.resolve("en_us/entries");
        try (var stream = Files.walk(enEntriesRoot)) {
            for (Path p : stream.filter(Files::isRegularFile).toList()) {
                Path rel = enEntriesRoot.relativize(p);
                JsonObject enEntry = readJson(p);
                String cat = enEntry.get("category").getAsString();
                assertTrue(validCategories.contains(cat), "Invalid Patchouli category " + cat + " in " + rel);
                assertTrue(enEntry.getAsJsonArray("pages").size() > 0, "Empty Patchouli entry: " + rel);

                Path zhEntryPath = bookAssets.resolve("zh_cn/entries").resolve(rel);
                assertTrue(Files.isRegularFile(zhEntryPath), "Missing zh_cn Patchouli entry: " + rel);
                JsonObject zhEntry = readJson(zhEntryPath);
                assertTrue(cat.equals(zhEntry.get("category").getAsString()), "Category mismatch in zh_cn entry: " + rel);
                assertTrue(zhEntry.getAsJsonArray("pages").size() == enEntry.getAsJsonArray("pages").size(),
                        "Page count mismatch between en_us and zh_cn for " + rel);
                entryCount++;
            }
        }
        assertTrue(entryCount == 13, "Expected 13 Patchouli entries, found " + entryCount);

        String guideBookSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/compat/patchouli/AetherGuideBook.java"));
        assertTrue(!guideBookSrc.contains("vazkii.patchouli"),
                "AetherGuideBook must not directly reference vazkii.patchouli so Patchouli stays strictly optional");

        // 5. Regression guard: GuiHooks.openAccessoryMenu() runs on EVERY InputEvent.Key; mixin must gate on keybind + screen == null!
        String guiHooksMixinSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/mixin/client/AetherGuiHooksMixin.java"));
        assertTrue(guiHooksMixinSrc.contains("OPEN_ACCESSORY_INVENTORY.consumeClick()")
                        && guiHooksMixinSrc.contains("screen == null"),
                "AetherGuiHooksMixin.openAccessoryMenu must check OPEN_ACCESSORY_INVENTORY.consumeClick() and screen == null");
        String curioRenderersSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/client/compat/AetherCurioRenderers.java"));
        assertTrue(curioRenderersSrc.contains("mc.screen == null"),
                "AetherCurioRenderers.openCuriosScreen must guard against opening when a screen is already active");
    }

    private static void verifySilverLockSunVfxAndShieldFixes(Path res, Path assets) throws Exception {
        // 1. All 6 locked Silver Dungeon masonry/glass blocks have blockstates, wall tag, and bilingual lang keys
        JsonObject zh = readJson(assets.resolve("lang/zh_cn.json"));
        JsonObject en = readJson(assets.resolve("lang/en_us.json"));
        for (String blockId : List.of(
                "locked_quicksoil_glass", "locked_pillar", "locked_pillar_top",
                "locked_angelic_stairs", "locked_angelic_slab", "locked_angelic_wall")) {
            Path bs = assets.resolve("blockstates/" + blockId + ".json");
            assertTrue(Files.isRegularFile(bs), "Missing blockstate JSON: " + bs);
            readJson(bs);
            String langKey = "block.aether_reforged." + blockId;
            assertTrue(zh.has(langKey) && en.has(langKey), "Missing lang key for " + langKey);
        }
        JsonObject wallsTag = readJson(res.resolve("data/minecraft/tags/block/walls.json"));
        assertTrue(wallsTag.getAsJsonArray("values").contains(new JsonPrimitive("aether_reforged:locked_angelic_wall")),
                "minecraft:walls block tag must include aether_reforged:locked_angelic_wall");

        String grandHallSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/worldgen/structure/SilverGrandThroneHallPiece.java"));
        for (String forbidden : List.of(
                "AetherBlocks.QUICKSOIL_GLASS", "AetherBlocks.ANGELIC_STONE", "AetherBlocks.LIGHT_ANGELIC_STONE",
                "AetherBlocks.PILLAR.", "AetherBlocks.PILLAR_TOP", "AetherBlocks.ANGELIC_STAIRS",
                "AetherBlocks.ANGELIC_SLAB", "AetherBlocks.ANGELIC_WALL", "Blocks.BLUE_TERRACOTTA",
                "Blocks.GOLD_BLOCK", "Blocks.GLOWSTONE")) {
            assertTrue(!grandHallSrc.contains(forbidden),
                    "SilverGrandThroneHallPiece must not use breakable block " + forbidden);
        }
        String facadeSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/worldgen/structure/SilverAcropolisFacadePiece.java"));
        for (String forbidden : List.of(
                "AetherBlocks.ANGELIC_STONE", "AetherBlocks.LIGHT_ANGELIC_STONE",
                "AetherBlocks.PILLAR.", "AetherBlocks.PILLAR_TOP", "AetherBlocks.ANGELIC_STAIRS",
                "AetherBlocks.ANGELIC_SLAB", "AetherBlocks.ANGELIC_WALL",
                "Blocks.GOLD_BLOCK", "Blocks.GLOWSTONE")) {
            assertTrue(!facadeSrc.contains(forbidden),
                    "SilverAcropolisFacadePiece must not use breakable block " + forbidden);
        }

        // 2. Sun Spirit Acolyte ground telegraph Y resolution (not buried at roomBounds().minY + 2) & AFTER_ENTITIES rendering
        String servantSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/entity/sunspirit/RemasteredSunSpiritEntity.java"));
        assertTrue(servantSrc.contains("resolveArenaFloorY") && !servantSrc.contains("roomBounds().minY + 2"),
                "RemasteredSunSpiritEntity must resolve true floor surface instead of buried roomBounds().minY + 2");
        String telegraphSrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/client/vfx/TelegraphRenderer.java"));
        assertTrue(telegraphSrc.contains("RenderLevelStageEvent.Stage.AFTER_ENTITIES"),
                "TelegraphRenderer must render in AFTER_ENTITIES for Iris/Fabulous compatibility");

        // 3. Legendary Sun Spirit shield damage: no Long.MIN_VALUE subtraction overflow / chip cooldown blocking non-ice hits!
        String legendarySrc = Files.readString(Path.of("src/main/java/net/xuwu/aetherreforged/entity/sunspirit/LegendarySunSpiritEntity.java"));
        assertTrue(!legendarySrc.contains("lastShieldChipTick") && !legendarySrc.contains("shieldCooldown"),
                "LegendarySunSpiritEntity must not gate Solar Shield damage behind lastShieldChipTick/Long.MIN_VALUE overflow");
        assertTrue(legendarySrc.contains("Math.max(25.0F, Math.min(130.0F, amount * 9.0F))"),
                "LegendarySunSpiritEntity must allow every non-fire melee/ranged hit to chip Solar Shield");
    }

    private static void verifyDiamondDungeonAndCrossLaser(Path res, Path assets) throws Exception {
        // 1. Sun Spirit Skill 20/21 Yellow Cross Laser taller version restored (both visual height & hitbox!)
        assertTrue(SolarAltar.CROSS_HEIGHT == 4.0F && SolarAltar.CROSS_RADIUS == 1.2F,
                "Sun Spirit Skill 20/21 yellow cross laser must be restored to height=4.0, radius=1.2");
        Vec3 crossAxis = new Vec3(1.0, 0.0, 0.0);
        assertTrue(SolarAltar.touchesWall(new Vec3(12.0, 3.6, 0.9), crossAxis, SolarAltar.CROSS_REACH,
                        SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_RADIUS),
                "Restored taller yellow cross laser must hit up to y=4.0 and lateral radius=1.2");
        assertTrue(!SolarAltar.touchesWall(new Vec3(12.0, 4.3, 0.0), crossAxis, SolarAltar.CROSS_REACH,
                        SolarAltar.CROSS_HEIGHT, SolarAltar.CROSS_RADIUS),
                "Above CROSS_HEIGHT=4.0 must not hit");

        DiamondCityPlanTest.verify();

        // 2. Diamond Dungeon night-only logic, open-sky void filter, city height bounds, & colossal city Daylight Dome math
        assertTrue(!net.xuwu.aetherreforged.worldgen.lunar.AetherTimeHelper.isNightFraction(0.25), "Noon must be daytime");
        assertTrue(net.xuwu.aetherreforged.worldgen.lunar.AetherTimeHelper.isNightFraction(0.75), "Midnight must be nighttime");
        assertTrue(DungeonAltitude.isOpenSkyFootprint(0, new int[]{0, 1, 2, 0}),
                "Pure void footprint must pass open-sky filter");
        assertTrue(!DungeonAltitude.isOpenSkyFootprint(0, new int[]{0, 0, 72, 0}),
                "Footprint overlapping an Aether floating island must be rejected");
        RandomSource rng = RandomSource.create(12345L);
        for (int i = 0; i < 200; i++) {
            int y = DungeonAltitude.pickDiamondY(0, 256, rng);
            assertTrue(y - 26 >= 0 && y + 66 < 256 && y + 70 < 256,
                    "Floating Acropolis city & dome must fit cleanly inside Aether 0..256 height limit, got y=" + y);
        }
        BlockPos domeCenter = new BlockPos(0, 14, -2);
        assertTrue(net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.isInsideDome(domeCenter, 0.5, 14.0, -2.0),
                "City center must lie inside colossal Daylight Dome");
        assertTrue(net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.isInsideDome(domeCenter, 0.5, 30.0, 64.0),
                "Parthenon Sanctuary Astral Rift must lie inside colossal Daylight Dome");
        assertTrue(net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.isInsideDome(domeCenter, 0.5, 1.0, -88.0),
                "South Propylaea Gatehouse must lie inside colossal Daylight Dome");
        assertTrue(!net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.isInsideDome(domeCenter, 112.0, 14.0, 0.0),
                "Point beyond city dome perimeter must lie outside");
        Vec3 pushed = net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.pushOutOfDome(domeCenter, 20.0, 16.0, -40.0);
        assertTrue(!net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager.isInsideDome(domeCenter, pushed.x, pushed.y, pushed.z),
                "pushOutOfDome must expel trespassers strictly outside the dome shell");

        for (String texRel : List.of(
                "textures/block/astral_diamond_stone.png",
                "textures/block/light_astral_diamond_stone.png",
                "textures/block/diamond_pillar.png",
                "textures/block/diamond_pillar_end.png",
                "textures/block/diamond_pillar_top_side.png",
                "textures/block/celestial_crystal_glass.png",
                "textures/item/diamond_dungeon_key.png")) {
            BufferedImage img = ImageIO.read(assets.resolve(texRel).toFile());
            assertTrue(img != null && img.getWidth() == 16 && img.getHeight() == 16,
                    "Authentic Aether-style diamond texture must be 16x16: " + texRel);
        }

        // 3. Dimension, Structure, Loot Tables, Blockstates, Models, Lang
        JsonObject lunarDim = readJson(res.resolve("data/aether_reforged/dimension/lunar_expanse.json"));
        assertTrue("aether_reforged:lunar_expanse".equals(lunarDim.get("type").getAsString()), "lunar_expanse dimension type");
        JsonObject lunarType = readJson(res.resolve("data/aether_reforged/dimension_type/lunar_expanse.json"));
        assertTrue("aether_reforged:lunar_expanse".equals(lunarType.get("effects").getAsString())
                && lunarType.get("fixed_time").getAsInt() == 18000, "lunar_expanse sky effects & fixed midnight");
        readJson(res.resolve("data/aether_reforged/worldgen/structure/diamond_dungeon.json"));
        readJson(res.resolve("data/aether_reforged/worldgen/structure_set/diamond_dungeon.json"));
        readJson(res.resolve("data/aether_reforged/loot_table/chests/diamond_dungeon.json"));
        readJson(res.resolve("data/aether_reforged/loot_table/chests/diamond_dungeon_reward.json"));

        JsonObject zh = readJson(assets.resolve("lang/zh_cn.json"));
        JsonObject en = readJson(assets.resolve("lang/en_us.json"));
        for (String b : List.of(
                "astral_diamond_stone", "locked_astral_diamond_stone",
                "light_astral_diamond_stone", "locked_light_astral_diamond_stone",
                "diamond_pillar", "locked_diamond_pillar",
                "diamond_pillar_top", "locked_diamond_pillar_top",
                "diamond_stairs", "locked_diamond_stairs",
                "diamond_slab", "locked_diamond_slab",
                "diamond_wall", "locked_diamond_wall",
                "celestial_crystal_glass", "locked_celestial_crystal_glass",
                "daylight_barrier", "astral_rift", "lunar_return_rift",
                "lunar_mirror_surface")) {
            readJson(assets.resolve("blockstates/" + b + ".json"));
            assertTrue(zh.has("block.aether_reforged." + b) && en.has("block.aether_reforged." + b),
                    "Missing bilingual lang for block " + b);
        }
        assertTrue(zh.has("aether_reforged.diamond_treasure_chest_locked")
                && en.has("aether_reforged.diamond_treasure_chest_locked"),
                "Missing bilingual locked Aether TreasureChest message for diamond dungeon key");

        // 4. Astral Lunaris GeckoLib model (MC Blue Crescent Moon + Grand Magic Circle + Seated Gown), Plan A animations, 256x256 textures, HUD, Full Moon
        JsonObject geo = readJson(assets.resolve("geo/entity/astral_lunaris.geo.json"));
        assertTrue(geo.getAsJsonArray("minecraft:geometry").size() == 1, "astral_lunaris.geo.json valid");
        var gson = KeyFramesAdapter.GEO_GSON;
        var rawLunaris = gson.fromJson(geo, Model.class);
        var bakedLunaris = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(rawLunaris));
        assertTrue(bakedLunaris.topLevelBones().size() >= 1
                && bakedLunaris.getBone("blue_crescent_moon").isPresent()
                && bakedLunaris.getBone("lunar_magic_circle").isPresent()
                && bakedLunaris.getBone("lunar_scepter").isPresent()
                && bakedLunaris.getBone("astrolabe_outer").isPresent()
                && bakedLunaris.getBone("shard_l1").isPresent(),
                "Astral Lunaris GeckoLib model must bake cleanly with Blue Crescent Moon, Magic Circle, Scepter, Astrolabe & 6 Crystal Pinions");
        JsonObject animsRoot = readJson(assets.resolve("animations/entity/astral_lunaris.animation.json"));
        var death = animsRoot.getAsJsonObject("animations").getAsJsonObject("death");
        var fall = death.getAsJsonObject("bones").getAsJsonObject("body").getAsJsonObject("rotation");
        assertTrue("hold_on_last_frame".equals(death.get("loop").getAsString())
                        && death.get("animation_length").getAsFloat() >= 3.6F
                        && Math.abs(fall.getAsJsonObject("1.4").getAsJsonObject("post")
                        .getAsJsonArray("vector").get(2).getAsFloat()) > 80,
                "Lunaris must fall before the cracks and hold the pose until shattering");
        JsonObject anims = animsRoot.getAsJsonObject("animations");
        var parsedAnims = gson.fromJson(anims, BakedAnimations.class);
        assertTrue(parsedAnims != null && parsedAnims.animations().size() >= 30,
                "Astral Lunaris Cataclysm/Rennala GeckoLib animations must deserialize cleanly");
        for (String clip : List.of(
                "ambient_p1", "ambient_p2", "idle", "move", "idle_p2", "move_p2",
                "pinion_volley", "pinion_volley_p2", "crescent_wave", "crescent_wave_p2",
                "tidal_pulse", "tidal_pulse_p2",
                "lunar_mirage", "lunar_mirage_p2",
                "glintblade_array", "glintblade_array_p2",
                "starfall_comet_rain", "starfall_comet_rain_p2",
                "rift_dodge",
                "comet_azur", "rift_gate_barrage", "catalyst_array",
                "rift_triple_echo", "lunar_spirit_summon",
                "crescent_chakram", "astral_cage",
                "total_eclipse", "phase_transition", "staggered", "death")) {
            assertTrue(anims.has(clip), "Missing Astral Lunaris animation clip: " + clip);
        }
        BufferedImage bossTex = ImageIO.read(assets.resolve("textures/entity/astral_lunaris.png").toFile());
        BufferedImage bossGlow = ImageIO.read(assets.resolve("textures/entity/astral_lunaris_glowmask.png").toFile());
        BufferedImage bossTexP2 = ImageIO.read(assets.resolve("textures/entity/astral_lunaris_p2.png").toFile());
        BufferedImage bossGlowP2 = ImageIO.read(assets.resolve("textures/entity/astral_lunaris_p2_glowmask.png").toFile());
        assertTrue(bossTex.getWidth() == 256 && bossTex.getHeight() == 256
                && bossGlow.getWidth() == 256 && bossGlow.getHeight() == 256
                && bossTexP2.getWidth() == 256 && bossTexP2.getHeight() == 256
                && bossGlowP2.getWidth() == 256 && bossGlowP2.getHeight() == 256,
                "Astral Lunaris P1 & P2 256x256 textures");
        int glowPx = 0;
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) if ((bossGlow.getRGB(x, y) >>> 24) > 0) glowPx++;
        assertTrue(glowPx > 300, "Astral Lunaris glowmask must contain glowing pixels");

        BufferedImage diaHud = ImageIO.read(assets.resolve("textures/gui/diamond_boss_bar.png").toFile());
        assertTrue(diaHud.getWidth() == 256 && diaHud.getHeight() == 128, "diamond_boss_bar.png must be 256x128");
        BufferedImage moon = ImageIO.read(assets.resolve("textures/environment/astral_full_moon.png").toFile());
        assertTrue(moon.getWidth() == 512 && moon.getHeight() == 512, "astral_full_moon.png must be high-res 512x512");
        assertTrue(Math.abs(net.xuwu.aetherreforged.client.vfx.LunarExpanseSkyEffects.MOON_ELEV_DEG) < 0.01F
                        && net.xuwu.aetherreforged.client.vfx.LunarExpanseSkyEffects.MOON_DISC_RADIUS >= 60.0F,
                "Colossal 50/50 horizon Full Moon must sit at horizon (0°) with huge radius");
        readJson(assets.resolve("shaders/core/lunar_mirror_water.json"));
        assertTrue(Files.exists(assets.resolve("shaders/core/lunar_mirror_water.vsh"))
                && Files.exists(assets.resolve("shaders/core/lunar_mirror_water.fsh")),
                "Mirror water core shaders must exist");
        readJson(assets.resolve("shaders/core/lunar_spell_energy.json"));
        assertTrue(Files.exists(assets.resolve("shaders/core/lunar_spell_energy.vsh"))
                && Files.exists(assets.resolve("shaders/core/lunar_spell_energy.fsh")),
                "Minecraft Dungeons-style lunar spell energy core shaders must exist");
        readJson(assets.resolve("shaders/core/lunar_arena_barrier.json"));
        assertTrue(Files.exists(assets.resolve("shaders/core/lunar_arena_barrier.vsh"))
                && Files.exists(assets.resolve("shaders/core/lunar_arena_barrier.fsh")),
                "Mirror-Sea proximity arena barrier core shaders must exist");

        // Verify pure MIT-licensed Iron-Elden-Ring-Particle-library sprites load cleanly (zero legacy custom VFX PNGs)
        Path eldenDir = assets.resolve("textures/entity/lunar_vfx/elden");
        assertTrue(Files.exists(eldenDir.resolve("LICENSE_IRON_ELDEN_RING.txt")),
                "Missing MIT license notice for Iron-Elden-Ring-Particle-library");
        for (String eldenTex : List.of(
                "sigil_lunar.png", "sigil_constellation.png", "sigil_octagram.png", "sigil_void.png", "sigil_spiral.png", "sigil_gold.png",
                "comet_azur_corkscrew.png", "comet_azur_vortex.png", "comet_azur_vortex_field.png", "comet_azur_jet_stream.png", "comet_azur_dark_core.png",
                "carian_slash.png", "carian_arc.png", "carian_crescent.png", "carian_needle.png", "carian_crystal.png", "carian_ring.png", "crescent_wake.png",
                "nebula_cloud_rift.png", "nebula_cloud_core.png", "nebula_spiral.png", "gravity_core.png", "gravity_eclipse.png", "gravity_filament.png",
                "holy_crystal.png", "holy_halo.png", "slash_arc.png", "violet_shard.png", "glintstone_shard.png",
                "star_river_ripple_0.png", "star_river_ripple_1.png", "star_river_ripple_2.png")) {
            BufferedImage img = ImageIO.read(eldenDir.resolve(eldenTex).toFile());
            assertTrue(img != null && img.getWidth() >= 16 && img.getHeight() >= 16,
                    "Missing or invalid Elden Ring particle sprite: " + eldenTex);
        }

        // Verify Diamond Treasure Chest UI title & locked prompt translation keys in zh_cn and en_us
        for (String langFile : List.of("lang/zh_cn.json", "lang/en_us.json")) {
            JsonObject lang = readJson(assets.resolve(langFile));
            assertTrue(lang.has("menu.aether_reforged.diamond_treasure_chest")
                            && lang.has("aether_reforged.diamond_treasure_chest_locked"),
                    "Missing Diamond Treasure Chest translation keys in " + langFile);
        }
    }

    private static void assertTrue(boolean cond, String message) {
        if (!cond) {
            throw new AssertionError("Verification failed: " + message);
        }
    }
}
