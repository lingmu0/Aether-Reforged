package net.xuwu.aetherreforged.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarCrescentWaveEntity;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;

import java.util.ArrayList;
import java.util.List;

/** Client-thread membership only. The main view and reflections read live positions and states. */
public final class LunarRenderEntities {
    private static final List<AstralLunarisEntity> BOSSES = new ArrayList<>();
    private static final List<LunarCrescentWaveEntity> WAVES = new ArrayList<>();
    private static final List<AstralPrismEntity> PRISMS = new ArrayList<>();

    private LunarRenderEntities() {}

    static void join(Entity entity) {
        if (entity instanceof AstralLunarisEntity boss) BOSSES.add(boss);
        else if (entity instanceof LunarCrescentWaveEntity wave) WAVES.add(wave);
        else if (entity instanceof AstralPrismEntity prism) PRISMS.add(prism);
    }

    static void leave(Entity entity) {
        if (entity instanceof AstralLunarisEntity) BOSSES.removeIf(e -> e == entity);
        else if (entity instanceof LunarCrescentWaveEntity) WAVES.removeIf(e -> e == entity);
        else if (entity instanceof AstralPrismEntity) PRISMS.removeIf(e -> e == entity);
    }

    static void unload(Level level) {
        BOSSES.removeIf(e -> e.level() == level);
        WAVES.removeIf(e -> e.level() == level);
        PRISMS.removeIf(e -> e.level() == level);
    }

    static void clear() {
        BOSSES.clear();
        WAVES.clear();
        PRISMS.clear();
    }

    public static float eclipseProgress(Level level, AABB bounds) {
        float progress = 0;
        for (var boss : BOSSES) {
            if (boss.level() == level && !boss.isRemoved() && bounds.intersects(boss.getBoundingBox())) {
                progress = Math.max(progress, boss.getEclipseProgress());
            }
        }
        return progress;
    }

    public static AstralLunarisEntity boss(Level level, AABB bounds) {
        for (var boss : BOSSES) {
            if (boss.level() == level && boss.isAlive()
                    && (bounds == null || bounds.intersects(boss.getBoundingBox()))) return boss;
        }
        return null;
    }

    public static LunarCrescentWaveEntity fallingMoon(Level level, AABB bounds) {
        for (var wave : WAVES) {
            if (wave.level() == level && wave.isAlive() && wave.getMode() == LunarCrescentWaveEntity.MODE_FALLING_MOON
                    && bounds.intersects(wave.getBoundingBox())) return wave;
        }
        return null;
    }

    public static List<AstralPrismEntity> relays(StarGuardian guard) {
        if (PRISMS.isEmpty()) return List.of();
        AABB bounds = guard.prismRange();
        List<AstralPrismEntity> relays = null;
        for (var prism : PRISMS) {
            if (prism.level() != guard.level() || prism.isRemoved() || prism.isShattered()
                    || !prism.ownedBy(guard.getUUID()) || !bounds.intersects(prism.getBoundingBox())) continue;
            if (relays == null) relays = new ArrayList<>(2);
            relays.add(prism);
        }
        return relays == null ? List.of() : relays;
    }

    public static AstralPrismEntity neighbor(AstralPrismEntity source, int slot, AABB bounds) {
        for (var prism : PRISMS) {
            if (prism != source && prism.level() == source.level() && prism.isAlive() && !prism.isShattered()
                    && prism.isCatalyst() && prism.getSlotIndex() == slot && bounds.intersects(prism.getBoundingBox())) {
                return prism;
            }
        }
        return null;
    }
}
