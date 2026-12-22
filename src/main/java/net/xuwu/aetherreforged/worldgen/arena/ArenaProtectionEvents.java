package net.xuwu.aetherreforged.worldgen.arena;

import com.aetherteam.aether.entity.monster.dungeon.boss.Slider;
import com.aetherteam.aether.entity.monster.dungeon.boss.SunSpirit;
import com.aetherteam.aether.entity.monster.dungeon.boss.ValkyrieQueen;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.DungeonOptions;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles anti-cheese arena protection during active remastered boss encounters
 * and optional seamless upgrade of vanilla Aether boss spawns.
 */
public final class ArenaProtectionEvents {
    private ArenaProtectionEvents() {}

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!AetherReforgedConfig.ENABLE_ANTI_CHEESE_BARRIER.get()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.isCreative() || !(event.getLevel() instanceof Level level) || level.isClientSide()) {
            return;
        }
        if (SolarSanctumManager.isInSolarSanctum(level)
                || LunarExpanseManager.isInLunarExpanse(level)
                || DaylightDomeManager.isInsideActiveDaytimeDome(level, event.getPos())
                || isProtectedFromBreaking(level, event.getPos())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("message.aether_reforged.arena_protected"), true);
        }
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!AetherReforgedConfig.ENABLE_ANTI_CHEESE_BARRIER.get()) {
            return;
        }
        Level level = event.getLevel();
        if (level.isClientSide()) {
            return;
        }
        if (SolarSanctumManager.isInSolarSanctum(level) || LunarExpanseManager.isInLunarExpanse(level)) {
            event.getAffectedBlocks().clear();
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> isProtectedFromBreaking(level, pos));
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!AetherReforgedConfig.ENABLE_ANTI_CHEESE_BARRIER.get()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof Player player) || player.isCreative()) {
            return;
        }
        if (!(event.getLevel() instanceof Level level) || level.isClientSide()) {
            return;
        }
        if (SolarSanctumManager.isInSolarSanctum(level)
                || LunarExpanseManager.isInLunarExpanse(level)
                || DaylightDomeManager.isInsideActiveDaytimeDome(level, event.getPos())
                || isProtectedByActiveBoss(level, event.getPos())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("message.aether_reforged.arena_protected"), true);
        }
    }

    private static boolean isProtectedFromBreaking(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl) {
            for (RemasteredBossEntity<?> boss : RemasteredBossEntity.getLoadedBosses(sl)) {
                if (!boss.isAlive()) continue;
                if (boss.isBossFight() && boss.isPositionInArena(pos)) {
                    return true;
                }
                // Prevent players from mining/blasting directly into Bronze, Gold, or Silver boss rooms (and Silver cupola roof) before defeating the boss!
                if ((boss instanceof RemasteredSliderEntity || boss instanceof RemasteredSunSpiritEntity)
                        && boss.getDungeon() != null && boss.isPositionInArena(pos)) {
                    return true;
                }
                if (boss instanceof RemasteredValkyrieQueenEntity && boss.getDungeon() != null) {
                    AABB b = boss.getDungeon().roomBounds();
                    if (pos.getX() + 0.5 >= b.minX - 4.0 && pos.getX() + 0.5 <= b.maxX + 4.0
                            && pos.getZ() + 0.5 >= b.minZ - 4.0 && pos.getZ() + 0.5 <= b.maxZ + 4.0
                            && pos.getY() + 0.5 >= b.minY && pos.getY() + 0.5 <= b.maxY + 18.0) {
                        return true;
                    }
                }
            }
            return false;
        }
        return isProtectedByActiveBoss(level, pos);
    }

    private static boolean isProtectedByActiveBoss(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl) {
            for (RemasteredBossEntity<?> boss : RemasteredBossEntity.getLoadedBosses(sl)) {
                if (boss.isAlive() && boss.isBossFight() && boss.isPositionInArena(pos)) {
                    return true;
                }
            }
            return false;
        }
        AABB search = new AABB(pos).inflate(40.0);
        var bosses = level.getEntitiesOfClass(
                RemasteredBossEntity.class, search, b -> b.isAlive() && b.isBossFight());
        for (RemasteredBossEntity<?> boss : bosses) {
            if (boss.isPositionInArena(pos)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!AetherReforgedConfig.CONVERT_VANILLA_BOSSES.get() || event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity entity = event.getEntity();
        if (DungeonOptions.BRONZE.enabled() && entity instanceof Slider vanillaSlider) {
            event.setCanceled(true);
            level.getServer().execute(() -> {
                RemasteredSliderEntity remastered = ModRegistries.REMASTERED_SLIDER.get().create(level);
                if (remastered != null) {
                    remastered.moveTo(vanillaSlider.getX(), vanillaSlider.getY(), vanillaSlider.getZ(), vanillaSlider.getYRot(), 0.0F);
                    if (vanillaSlider.getDungeon() != null) {
                        BossRoomTracker<Slider> oldTracker = vanillaSlider.getDungeon();
                        remastered.setDungeon(new BossRoomTracker<>(remastered, oldTracker.originCoordinates(), oldTracker.roomBounds(), new ArrayList<>(oldTracker.dungeonPlayers())));
                    }
                    remastered.finalizeSpawn(level, level.getCurrentDifficultyAt(vanillaSlider.blockPosition()), MobSpawnType.CONVERSION, null, null);
                    level.addFreshEntity(remastered);
                }
            });
        } else if (DungeonOptions.SILVER.enabled() && entity instanceof ValkyrieQueen vanillaQueen) {
            event.setCanceled(true);
            level.getServer().execute(() -> {
                RemasteredValkyrieQueenEntity remastered = ModRegistries.REMASTERED_VALKYRIE_QUEEN.get().create(level);
                if (remastered != null) {
                    remastered.moveTo(vanillaQueen.getX(), vanillaQueen.getY(), vanillaQueen.getZ(), vanillaQueen.getYRot(), 0.0F);
                    if (vanillaQueen.getDungeon() != null) {
                        BossRoomTracker<ValkyrieQueen> oldTracker = vanillaQueen.getDungeon();
                        remastered.setDungeon(new BossRoomTracker<>(remastered, oldTracker.originCoordinates(), oldTracker.roomBounds(), new ArrayList<>(oldTracker.dungeonPlayers())));
                    }
                    remastered.finalizeSpawn(level, level.getCurrentDifficultyAt(vanillaQueen.blockPosition()), MobSpawnType.CONVERSION, null, null);
                    level.addFreshEntity(remastered);
                }
            });
        } else if (DungeonOptions.GOLD.enabled() && entity instanceof SunSpirit vanillaSpirit) {
            event.setCanceled(true);
            level.getServer().execute(() -> {
                RemasteredSunSpiritEntity remastered = ModRegistries.REMASTERED_SUN_SPIRIT.get().create(level);
                if (remastered != null) {
                    remastered.moveTo(vanillaSpirit.getX(), vanillaSpirit.getY(), vanillaSpirit.getZ(), vanillaSpirit.getYRot(), 0.0F);
                    if (vanillaSpirit.getDungeon() != null) {
                        BossRoomTracker<SunSpirit> oldTracker = vanillaSpirit.getDungeon();
                        remastered.setDungeon(new BossRoomTracker<>(remastered, oldTracker.originCoordinates(), oldTracker.roomBounds(), new ArrayList<>(oldTracker.dungeonPlayers())));
                    }
                    remastered.finalizeSpawn(level, level.getCurrentDifficultyAt(vanillaSpirit.blockPosition()), MobSpawnType.CONVERSION, null, null);
                    level.addFreshEntity(remastered);
                }
            });
        }
    }
}
