package net.xuwu.aetherreforged.entity.lunar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.GuardianSpellVfxTest;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian.Deployment;
import net.xuwu.aetherreforged.worldgen.lunar.StarTrials;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static net.xuwu.aetherreforged.entity.lunar.GuardianSkill.*;

/** Check the server's attack windows against the animations GeckoLib actually loads from the jar. */
public final class StarGuardianTest {
    private static final Set<GuardianSkill> SENTINEL = Set.of(BASH, AEGIS, QUAKE, RELAY, LANCE);
    private static final Set<GuardianSkill> MAGE = Set.of(REFRACT, NOVA, REPULSE);
    private static final Set<GuardianSkill> BLADE = Set.of(CUT, DASH, RIPOSTE);
    private static final Set<String> LOOPS = Set.of("ambient", "idle", "walk");
    private static final double EPSILON = 0.0001;

    public static void verify() throws IOException {
        verifySkills();
        verifyDeployments();
        GuardianSpellVfxTest.verify();
        try (var jar = FileSystems.newFileSystem(Path.of(System.getProperty("reforged.testJar")))) {
            var assets = jar.getPath("/assets/aether_reforged");
            verifySpawnEggs(assets);
            verifyGuardian(assets, "star_sentinel", SENTINEL);
            verifyGuardian(assets, "mirror_mage", MAGE);
            verifyGuardian(assets, "star_blade", BLADE);
        }
    }

    private static void verifyDeployments() {
        var command = Deployment.load(new CompoundTag(), -1);
        require(command.city().isEmpty() && CUT.matches(command.slot()), "Unbound command spawn has no combat kit");
        for (int slot = 0; slot < StarTrials.SPAWNS.size(); slot++) {
            var tag = new CompoundTag();
            tag.putInt("StarSlot", slot);
            var free = Deployment.load(tag, -1);
            require(free.city().isEmpty() && free.slot() == slot, "A slot alone must never claim a trial");

            // A city at the origin is valid. Ownership depends on the presence of the saved city, not its value.
            BlockPos city = slot == 0 ? BlockPos.ZERO : new BlockPos(1325010, 93, -2998089);
            tag.putLong("StarCity", city.asLong());
            var legacy = Deployment.load(tag, -1);
            require(legacy.slot() == slot && legacy.city().orElseThrow().equals(city), "Lost legacy trial binding");
            var saved = new CompoundTag();
            legacy.save(saved);
            require(legacy.equals(Deployment.load(saved, -1)), "Lost trial binding on reload");

            for (int fixed = 0; fixed <= 2; fixed++) {
                var egg = Deployment.load(tag, fixed);
                require(egg.city().isEmpty() && egg.slot() == fixed, "Egg must keep its own role outside trials");
                egg.save(saved);
                require(!saved.contains("StarCity") && egg.equals(Deployment.load(saved, fixed))
                        && egg.equals(Deployment.load(saved, -1)), "Free guardian claimed a city on reload");
            }
        }
        var invalid = new CompoundTag();
        invalid.putLong("StarCity", 0);
        for (int slot : new int[]{-1, StarTrials.SPAWNS.size()}) {
            invalid.putInt("StarSlot", slot);
            require(command.equals(Deployment.load(invalid, -1)), "Invalid slot must fall back to a free blade");
        }
    }

    private static void verifySpawnEggs(Path assets) throws IOException {
        var ids = List.of("star_sentinel", "mirror_mage", "star_blade");
        for (String id : ids) {
            var path = assets.resolve("models/item/" + id + "_spawn_egg.json");
            var model = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            require("minecraft:item/template_spawn_egg".equals(model.get("parent").getAsString()), "Egg model for " + id);
        }
        for (String locale : List.of("zh_cn", "en_us")) {
            var path = assets.resolve("lang/" + locale + ".json");
            var lang = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            for (String id : ids) {
                String name = lang.get("entity.aether_reforged." + id).getAsString();
                String egg = lang.get("item.aether_reforged." + id + "_spawn_egg").getAsString();
                require(!name.isBlank() && egg.contains(name), locale + " mismatched guardian and egg names for " + id);
            }
        }
    }

    private static void verifySkills() {
        require(StarTrials.SPAWNS.size() == 10, "Unexpected number of trial slots");
        for (int slot = 0; slot < StarTrials.SPAWNS.size(); slot++) {
            var kit = switch (slot) {
                case 2 -> SENTINEL;
                case 1, 5, 8, 9 -> MAGE;
                default -> BLADE;
            };
            for (var skill : GuardianSkill.values()) {
                require(skill.matches(slot) == kit.contains(skill), "Wrong trial slot " + slot + " for " + skill);
            }
        }
        require(!NONE.active(0), "Idle guardian must not hit");
        require(BASH.radius() == 4.6F && QUAKE.radius() == 6.8F && LANCE.radius() == 0.42F,
                "Heavy sentinel lost its enlarged attack reach");
        verifyRays();
        for (var skill : GuardianSkill.values()) {
            require(!skill.matches(-1) && !skill.matches(StarTrials.SPAWNS.size()),
                    "Invalid trial slot can use " + skill);
            int impact = switch (skill) {
                case NONE -> 0;
                case AEGIS -> 8;
                case CUT -> 10;
                case BASH, DASH, REPULSE -> 14;
                case RIPOSTE -> 16;
                case REFRACT -> 22;
                case RELAY, LANCE -> 24;
                case QUAKE, NOVA -> 26;
            };
            if (skill == NONE) continue;
            int end = switch (skill) {
                case DASH -> 20;
                case AEGIS -> 32;
                default -> impact;
            };
            require(skill.impact() == impact && skill.activeUntil() == end && end < skill.duration(),
                    "Changed telegraph or hit window for " + skill);
            require(skill.cooldown() > skill.duration(), "Skill can repeat without a cooldown: " + skill);
            for (int tick = 0; tick <= skill.duration(); tick++) {
                require(skill.active(tick) == (tick >= impact && tick <= end),
                        "Wrong active window for " + skill + " at tick " + tick);
            }
        }
        for (var skill : List.of(BASH, CUT, RIPOSTE, QUAKE, NOVA, REPULSE)) {
            require(skill.contains(skill.radius() - 0.01, 1) && !skill.contains(skill.radius() + 0.01, 1),
                    "Incorrect damage radius for " + skill);
            require(skill.contains(1, -1) == Set.of(QUAKE, NOVA, REPULSE).contains(skill),
                    "Rear hit differs from attack shape for " + skill);
        }
        for (var skill : List.of(BASH, CUT, RIPOSTE, AEGIS)) {
            double edge = Math.toRadians(skill.halfAngle());
            require(skill.contains(1, Math.cos(edge - 0.01)) && !skill.contains(1, Math.cos(edge + 0.01)),
                    "Wrong sector edge for " + skill);
        }
        require(!AEGIS.contains(0, 1) && !AEGIS.contains(1, -1), "Shield must allow flanking");
    }

    private static void verifyRays() {
        require(LANCE.rayCount() == 5 && LANCE.primaryRay() == 2 && REFRACT.rayCount() == 2
                && REFRACT.primaryRay() == 0, "Incorrect number or order of locked rays");
        Vec3 start = new Vec3(61.5, 88.55, -116.5);
        Vec3 aim = new Vec3(0, -.13, 1).normalize().scale(24);
        var player = new UUID(0, 1);
        var struck = new HashSet<UUID>();
        AABB near = AABB.ofSize(start.add(0, -.7, .6), .6, 1.8, .6);
        int hits = 0;
        for (int i = 0; i < LANCE.rayCount(); i++) {
            Vec3 dir = GuardianCombat.lanceRay(aim, i);
            double yaw = Math.toDegrees(Math.atan2(dir.x, dir.z));
            require(Math.abs(yaw - (i - 2) * 16) < 1e-8 && dir.y == aim.y
                    && Math.abs(dir.length() - 24) < 1e-8, "Incorrect fan bearing or reach at ray " + i);
            var ray = new GuardianCombat.LockedRay(start, start.add(dir), LANCE.radius());
            AABB far = AABB.ofSize(start.add(dir.scale(.87)), .6, 1.8, .6);
            require(ray.bounds().intersects(far) && ray.canHit(player, far, Set.of()), "Unreachable ray " + i);
            var clipped = new GuardianCombat.LockedRay(start, start.add(dir.scale(.5)), LANCE.radius());
            require(!clipped.canHit(player, far, Set.of()), "Ray hit through cover");
            require(ray.canHit(player, near, Set.of()), "Expected overlap near emitter");
            if (ray.canHit(player, near, struck)) {
                hits++;
                struck.add(player);
            }
            require(ray.canHit(new UUID(0, 2), near, struck), "One target blocked another target");
        }
        require(hits == 1, "The five rays must share a single hit per target");
    }

    private static void verifyGuardian(Path assets, String id, Set<GuardianSkill> skills) throws IOException {
        var gson = KeyFramesAdapter.GEO_GSON;
        var raw = gson.fromJson(Files.readString(assets.resolve("geo/entity/" + id + ".geo.json")), Model.class);
        require(raw.minecraftGeometry().length == 1, "Expected one model for " + id);
        var geometry = raw.minecraftGeometry()[0];
        var model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
        var names = new HashSet<String>();
        int cubes = 0;
        for (var bone : geometry.bones()) {
            String name = bone.name();
            require(!name.isBlank() && names.add(name), id + " duplicate or unnamed bone " + name);
            var part = model.getBone(name).orElseThrow(() -> new AssertionError(id + " detached bone " + name));
            require(!part.getCubes().isEmpty() || !part.getChildBones().isEmpty(), id + " empty bone " + name);
            cubes += part.getCubes().size();
            for (var cube : part.getCubes()) {
                for (var face : cube.quads()) {
                    if (face == null) continue;
                    for (var v : face.vertices()) {
                        require(v.position().isFinite() && v.texU() >= 0 && v.texU() <= 1
                                        && v.texV() >= 0 && v.texV() <= 1,
                                id + " invalid vertex or UV on " + name);
                    }
                }
            }
        }
        require(cubes > 0 && names.contains("head"), "Missing geometry or head bone in " + id);
        var tip = model.getBone("weapon_tip").orElseThrow(() -> new AssertionError("Missing weapon tip in " + id));
        require(!tip.getCubes().isEmpty() && tip.getParent() != null && tip.getParent().getName().equals("weapon"),
                "Invalid weapon trail anchor in " + id);
        if (id.equals("star_sentinel")) {
            // The 1.25x scale is baked into the rig. A stale export displaces the hammer trail.
            require(model.getBone("root").orElseThrow().getPivotY() == 20
                            && model.getBone("head").orElseThrow().getPivotY() == 37.75F
                            && tip.getPivotY() == 20 && tip.getPivotZ() == -19.25F,
                    "Sentinel rig or hammer anchor has reverted to its smaller size");
        }
        var clips = JsonParser.parseString(Files.readString(assets.resolve("animations/entity/" + id + ".animation.json")))
                .getAsJsonObject().getAsJsonObject("animations");
        var baked = gson.fromJson(clips, BakedAnimations.class).animations();
        require(baked.keySet().equals(clips.keySet()) && baked.keySet().containsAll(LOOPS) && baked.containsKey("death"),
                "Missing or unparseable animations in " + id);
        var ambient = clips.getAsJsonObject("ambient").getAsJsonObject("bones").keySet();
        for (var clip : baked.values()) {
            var animated = clips.getAsJsonObject(clip.name()).getAsJsonObject("bones").keySet();
            require(!animated.isEmpty() && names.containsAll(animated), id + " invalid bone track in " + clip.name());
            if (!clip.name().equals("ambient") && !clip.name().equals("death")) {
                require(ambient.stream().noneMatch(animated::contains), id + " conflicting controllers in " + clip.name());
            }
            require((clip.loopType() == Animation.LoopType.LOOP) == LOOPS.contains(clip.name()),
                    id + " incorrect loop type for " + clip.name());
            verifyFrames(clip, skills.stream().filter(s -> s.clip().equals(clip.name())).findFirst().orElse(NONE));
        }
        for (var skill : skills) {
            var clip = baked.get(skill.clip());
            require(clip != null && Math.abs(clip.length() - skill.duration()) < EPSILON,
                    id + " missing clip or wrong duration for " + skill);
        }
        var project = JsonParser.parseString(Files.readString(Path.of("modeling", id + ".bbmodel"))).getAsJsonObject();
        verifyProject(id, project, model, names, baked);
        var props = geometry.modelProperties();
        verifyTextures(assets, id, props.textureWidth(), props.textureHeight(), embeddedTexture(id, project));
        System.out.printf("%s verified: %d bones, %d cubes, %d clips%n", id, names.size(), cubes, baked.size());
    }

    private static void verifyProject(String id, JsonObject project, BakedGeoModel model, Set<String> bones,
                                      Map<String, Animation> clips) {
        require(project.getAsJsonObject("meta").get("model_format").getAsString().equals("geckolib_model"),
                "Wrong Blockbench format for " + id);
        var remaining = new HashSet<>(bones);
        for (var entry : project.getAsJsonArray("groups")) {
            var group = entry.getAsJsonObject();
            String name = group.get("name").getAsString();
            require(remaining.remove(name), id + " duplicate or unexported group " + name);
            // Baking maps Bedrock's mirrored X coordinate back into Blockbench space.
            var bone = model.getBone(name).orElseThrow();
            var origin = group.getAsJsonArray("origin");
            require(Math.abs(origin.get(0).getAsDouble() - bone.getPivotX()) < EPSILON
                            && Math.abs(origin.get(1).getAsDouble() - bone.getPivotY()) < EPSILON
                            && Math.abs(origin.get(2).getAsDouble() - bone.getPivotZ()) < EPSILON,
                    id + " project and jar disagree on pivot " + name);
        }
        require(remaining.isEmpty(), id + " missing Blockbench groups " + remaining);
        var expected = new HashSet<>(clips.keySet());
        for (var entry : project.getAsJsonArray("animations")) {
            var animation = entry.getAsJsonObject();
            String name = animation.get("name").getAsString();
            require(expected.remove(name) && Math.abs(20 * animation.get("length").getAsDouble()
                            - clips.get(name).length()) < EPSILON, id + " Blockbench clip differs from jar " + name);
        }
        require(expected.isEmpty(), id + " missing Blockbench clips " + expected);
    }

    private static BufferedImage embeddedTexture(String id, JsonObject project) throws IOException {
        for (var entry : project.getAsJsonArray("textures")) {
            var atlas = entry.getAsJsonObject();
            if (!atlas.get("name").getAsString().equals(id + ".png") || !atlas.has("source")) continue;
            String data = atlas.get("source").getAsString();
            var pixels = Base64.getDecoder().decode(data.substring(data.indexOf(',') + 1));
            return ImageIO.read(new ByteArrayInputStream(pixels));
        }
        throw new AssertionError(id + " missing embedded texture");
    }

    private static void verifyFrames(Animation clip, GuardianSkill skill) {
        require(clip.length() > 0 && Double.isFinite(clip.length()), "Invalid length in " + clip.name());
        // Grounding keys occur every tick. Only the attacking hand or shield can certify timing.
        String focus = skill == AEGIS ? "shield" : "weapon";
        boolean hasImpact = false, hasRelease = false;
        for (var bone : clip.boneAnimations()) {
            String track = clip.name() + "/" + bone.boneName();
            for (var channel : List.of(bone.rotationKeyFrames(), bone.positionKeyFrames(), bone.scaleKeyFrames())) {
                for (var axis : List.of(channel.xKeyframes(), channel.yKeyframes(), channel.zKeyframes())) {
                    if (axis.isEmpty()) continue;
                    double tick = 0;
                    for (var frame : axis) {
                        tick += frame.length();
                        require(frame.length() >= 0 && tick <= clip.length() + EPSILON
                                        && Double.isFinite(frame.endValue().get()),
                                "Invalid keyframe in " + track + " at tick " + tick);
                        if (skill != NONE && bone.boneName().equals(focus) && channel == bone.rotationKeyFrames()) {
                            hasImpact |= Math.abs(tick - skill.impact()) < EPSILON;
                            hasRelease |= Math.abs(tick - skill.activeUntil()) < EPSILON;
                        }
                    }
                    if (LOOPS.contains(clip.name()) || skill != NONE) {
                        double gap = axis.getLast().endValue().get() - axis.getFirst().startValue().get();
                        if (channel == bone.rotationKeyFrames()) gap = Math.IEEEremainder(gap, 2 * Math.PI);
                        require(Math.abs(gap) < EPSILON, "Pose jumps at " + track);
                    }
                }
            }
        }
        require(skill == NONE || hasImpact && hasRelease, "Missing active window on " + focus + " for " + skill);
    }

    private static void verifyTextures(Path assets, String id, double width, double height,
                                       BufferedImage embedded) throws IOException {
        var textures = assets.resolve("textures/entity");
        var base = image(textures.resolve(id + ".png"));
        var glow = image(textures.resolve(id + "_glowmask.png"));
        require(width > 0 && height > 0 && base.getWidth() * height == base.getHeight() * width
                        && base.getWidth() == glow.getWidth() && base.getHeight() == glow.getHeight(),
                "UV atlas, texture and glowmask disagree for " + id);
        require(embedded != null && embedded.getWidth() == base.getWidth() && embedded.getHeight() == base.getHeight(),
                id + " invalid embedded atlas");
        int lit = 0, painted = 0;
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int pixel = base.getRGB(x, y);
                if (pixel != embedded.getRGB(x, y))
                    throw new AssertionError(id + " embedded texture differs from jar at " + x + "," + y);
                boolean opaque = (pixel >>> 24) != 0;
                if (opaque) painted++;
                if ((glow.getRGB(x, y) >>> 24) != 0) {
                    require(opaque, "Glow outside texture for " + id);
                    lit++;
                }
            }
        }
        require(lit > 0 && lit < painted, "Missing or fully emissive glowmask for " + id);
    }

    private static BufferedImage image(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            var image = ImageIO.read(in);
            require(image != null, "Unreadable image " + file);
            return image;
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
