package net.xuwu.aetherreforged.item;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.entity.monster.dungeon.FireMinion;
import com.aetherteam.aether.world.structurepiece.silverdungeon.SilverTemplePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.lunar.AstralMeteorEntity;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarCrescentWaveEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarMirageEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarOrbEntity;
import net.xuwu.aetherreforged.entity.slider.LittleSliderEntity;
import net.xuwu.aetherreforged.entity.slider.SliderConstructEntity;
import net.xuwu.aetherreforged.entity.slider.SliderStonePlateEntity;
import net.xuwu.aetherreforged.entity.slider.SliderWallMuralEntity;
import net.xuwu.aetherreforged.entity.sunspirit.FrostSundialCrystalEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunConstructEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunFrostOrbEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunMeteorEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunSolarFireballEntity;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieBoomerangLanceEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieFeatherBladeEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieHeavenSpearEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieSeraphCloneEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieThunderOrbEntity;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import net.xuwu.aetherreforged.worldgen.structure.BronzeSanctumStructure;
import net.xuwu.aetherreforged.worldgen.structure.DiamondAcropolisStructure;
import net.xuwu.aetherreforged.worldgen.structure.DungeonBuildHelper;
import net.xuwu.aetherreforged.worldgen.structure.SilverAcropolisStructure;
import net.xuwu.aetherreforged.worldgen.structure.SilverGrandThroneHallPiece;
import net.xuwu.aetherreforged.worldgen.structure.SilverThroneRoomPiece;
import net.xuwu.aetherreforged.worldgen.structure.ThroneRoof;
import net.xuwu.aetherreforged.worldgen.structure.SolarCitadelStructure;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class RematchTokenItem extends Item {
    // Only root tables. Nested loot tables must not roll again.
    private static final Set<String> CHESTS = Set.of("chests/ruined_portal",
            "chests/dungeon/bronze/bronze_dungeon", "chests/dungeon/bronze/bronze_dungeon_reward",
            "chests/dungeon/silver/silver_dungeon", "chests/dungeon/silver/silver_dungeon_reward",
            "chests/dungeon/gold/gold_dungeon_reward");

    public RematchTokenItem(Properties properties) { super(properties); }

    public static void addChestLoot(LootTableLoadEvent event) {
        var id = event.getName();
        if (id.getNamespace().equals("aether") && CHESTS.contains(id.getPath())) {
            event.getTable().addPool(LootPool.lootPool().name("aether_reforged:rematch")
                    .when(LootItemRandomChanceCondition.randomChance(.03F))
                    .add(LootItem.lootTableItem(ModRegistries.REMATCH_TOKEN.get())).build());
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(world instanceof ServerLevel level)) return InteractionResultHolder.success(stack);
        StructurePiece nearest = null;
        StructureStart matchedStart = null;
        double best = 48 * 48;
        var structures = level.structureManager();
        for (var start : structures.startsForStructure(player.chunkPosition(), s ->
                s instanceof BronzeSanctumStructure || s instanceof SilverAcropolisStructure
                        || s instanceof SolarCitadelStructure || s instanceof DiamondAcropolisStructure)) {
            for (var piece : start.getPieces()) {
                if (!(piece instanceof BronzeSanctumStructure.Piece || piece instanceof SilverGrandThroneHallPiece
                        || piece instanceof SilverThroneRoomPiece || piece instanceof SolarCitadelStructure.Piece
                        || piece instanceof DiamondAcropolisStructure.Piece)) continue;
                BoundingBox matchBox = piece instanceof SilverGrandThroneHallPiece grand
                        ? grand.arenaBoundingBox()
                        : (piece instanceof SolarCitadelStructure.Piece gold ? gold.rematchBox()
                        : (piece instanceof DiamondAcropolisStructure.Piece diamond ? diamond.rematchBox() : piece.getBoundingBox()));
                AABB matchArea = AABB.of(matchBox);
                double d = player.distanceToSqr(matchArea.getCenter());
                if (d <= best && matchArea.inflate(4).contains(player.position())) {
                    nearest = piece;
                    matchedStart = start;
                    best = d;
                }
            }
        }
        if (nearest == null) return fail(player, stack, "no_arena");
        if (nearest instanceof DiamondAcropolisStructure.Piece diamond) {
            if (!LunarExpanseManager.resetForRematch(level, diamond.riftPos())) {
                return fail(player, stack, "diamond_rift_wait");
            }
            if (player instanceof ServerPlayer serverPlayer) {
                net.xuwu.aetherreforged.worldgen.lunar.DiamondAdvancements.REMATCH.award(serverPlayer);
            }
            player.getCooldowns().addCooldown(this, 20);
            if (!player.isCreative()) stack.shrink(1);
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4F, 1.15F);
            player.displayClientMessage(Component.translatable("message.aether_reforged.rematch_summoned"), true);
            return InteractionResultHolder.consume(stack);
        }
        BoundingBox box = nearest.getBoundingBox();
        if (nearest instanceof SolarCitadelStructure.Piece gold) {
            box = gold.rematchBox();
        } else if (nearest instanceof SilverGrandThroneHallPiece grand) {
            box = grand.arenaBoundingBox();
        }
        AABB room = AABB.of(box);
        List<LevelChunk> chunks = new ArrayList<>();
        // Finish all availability checks before removing anything.
        Predicate<BlockPos> inside = box::isInside;
        if (nearest instanceof SolarCitadelStructure.Piece gold) inside = gold::inRematchArea;
        if (nearest instanceof BronzeSanctumStructure.Piece bronze) inside = bronze::inRematchArea;
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) return fail(player, stack, "wait_arena");
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) return fail(player, stack, "wait_arena");
                chunks.add(chunk);
            }
        }
        if (nearest instanceof SolarCitadelStructure.Piece gold && !SolarSanctumManager.resetForRematch(level, gold.pitCenter()))
            return fail(player, stack, "wait_arena");

        // Capture legacy Silver throne room's 2x2 boss doorway before replaying throne_room.nbt so the entrance stays open!
        List<BlockPos> legacySilverDoorway = (nearest instanceof SilverThroneRoomPiece && matchedStart != null)
                ? findLegacySilverDoorway(level, matchedStart, box)
                : List.of();

        // Discard bypasses death rewards, advancements and scripted death sequences.
        // A pursuing queen can be outside the area scan but still owns the room's spawn UUID.
        if (nearest instanceof SilverGrandThroneHallPiece grand) {
            if (level.getEntity(grand.queenId(level)) instanceof RemasteredValkyrieQueenEntity queen) {
                queen.setBossFight(false);
                queen.discard();
            }
            for (int slot = 0; slot < ValkyrieGuardEntity.ARENA_GUARD_COUNT; slot++) {
                Entity guard = level.getEntity(grand.guardId(level, slot));
                if (guard != null) {
                    guard.discard();
                }
            }
        } else if (nearest instanceof SilverThroneRoomPiece silver
                && level.getEntity(silver.queenId(level)) instanceof RemasteredValkyrieQueenEntity queen) {
            queen.setBossFight(false);
            queen.discard();
        }
        clearEncounter(level, room, inside);
        for (LevelChunk chunk : chunks) clearStorage(level, chunk, inside);
        nearest.postProcess(level, structures, level.getChunkSource().getGenerator(), RandomSource.create(level.random.nextLong()),
                box, new ChunkPos(box.getCenter()), box.getCenter());
        if (!legacySilverDoorway.isEmpty()) {
            var openAngelicDoor = DungeonBuildHelper.invisibleDoorway(
                    AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get().defaultBlockState());
            for (BlockPos doorPos : legacySilverDoorway) {
                level.setBlock(doorPos, openAngelicDoor, Block.UPDATE_ALL);
            }
        }
        List<RemasteredBossEntity> respawnedBosses = level.getEntitiesOfClass(RemasteredBossEntity.class, room);
        if (respawnedBosses.isEmpty())
            return fail(player, stack, "wait_arena");
        // Guarantee entrance doorway stays OPEN (invisible & passable) after Rematch reset; it only seals when combat starts!
        for (RemasteredBossEntity<?> boss : respawnedBosses) {
            if (boss.getDungeon() != null) {
                boss.openRoom();
            }
        }
        if (nearest instanceof SilverGrandThroneHallPiece || nearest instanceof SilverThroneRoomPiece) {
            ThroneRoof.restore(level, room);
        }
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, room)) {
            if (p.isSpectator() || !inside.test(p.blockPosition())) continue;
            boolean relocate = level.getBlockCollisions(p, p.getBoundingBox()).iterator().hasNext();
            BlockPos safe;
            if (nearest instanceof SolarCitadelStructure.Piece gold) {
                BlockPos pit = gold.pitCenter();
                relocate |= p.getZ() >= pit.getZ() - 7 && Math.abs(p.getX() - pit.getX() - .5) <= 6.5;
                safe = pit.offset(0, 2, -15);
            } else if (nearest instanceof BronzeSanctumStructure.Piece bronze) {
                relocate |= bronze.inVault(p.blockPosition());
                safe = bronze.rematchLanding();
            } else if (nearest instanceof SilverGrandThroneHallPiece grand) {
                safe = grand.rematchLanding();
                relocate |= grand.isInsideTreasureVault(p.blockPosition()) || p.getY() < safe.getY() - 1;
            } else {
                safe = ((SilverThroneRoomPiece) nearest).rematchLanding();
                relocate |= p.getY() < safe.getY() - 1;
            }
            if (relocate) {
                p.teleportTo(safe.getX() + .5, safe.getY() + .05, safe.getZ() + .5);
                p.fallDistance = 0;
            }
        }
        player.getCooldowns().addCooldown(this, 20);
        if (!player.isCreative()) stack.shrink(1);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4F, .9F);
        player.displayClientMessage(Component.translatable("message.aether_reforged.rematch_summoned"), true);
        return InteractionResultHolder.consume(stack);
    }

    public static void clearEncounter(ServerLevel level, AABB area, Predicate<BlockPos> inside) {
        for (Entity e : level.getEntities((Entity) null, area.inflate(2), e -> {
            if (e instanceof ItemEntity || e instanceof ExperienceOrb) return inside.test(e.blockPosition());
            return e instanceof RemasteredBossEntity<?> || e instanceof SliderConstructEntity
                    || e instanceof SliderWallMuralEntity || e instanceof SliderStonePlateEntity
                    || e instanceof LittleSliderEntity little && little.getBossUuid() != null
                    || e instanceof ValkyrieGuardEntity || e instanceof ValkyrieBoomerangLanceEntity
                    || e instanceof ValkyrieFeatherBladeEntity || e instanceof ValkyrieHeavenSpearEntity
                    || e instanceof ValkyrieSeraphCloneEntity || e instanceof ValkyrieThunderOrbEntity
                    || e instanceof FrostSundialCrystalEntity || e instanceof SunConstructEntity
                    || e instanceof SunFrostOrbEntity || e instanceof SunMeteorEntity
                    || e instanceof SunSolarFireballEntity || e instanceof FireMinion
                    || e instanceof AstralPrismEntity || e instanceof LunarOrbEntity
                    || e instanceof LunarMirageEntity || e instanceof AstralMeteorEntity
                    || e instanceof LunarCrescentWaveEntity;
        })) {
            if (e instanceof RemasteredBossEntity<?> boss) boss.setBossFight(false);
            e.discard();
        }
    }

    public static void clearStorage(ServerLevel level, LevelChunk chunk, Predicate<BlockPos> inside) {
        for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
            if (!inside.test(pos)) continue;
            // Detach the old inventory first so replacement cannot roll or scatter its contents.
            level.removeBlockEntity(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    private static List<BlockPos> findLegacySilverDoorway(ServerLevel level, StructureStart start, BoundingBox roomBox) {
        List<BlockPos> found = new ArrayList<>();
        for (StructurePiece sibling : start.getPieces()) {
            if (sibling instanceof SilverTemplePiece) {
                BoundingBox bb = sibling.getBoundingBox();
                if (bb.intersects(roomBox) && bb.getYSpan() == 2 && bb.getXSpan() * bb.getZSpan() == 2
                        && bb.minY() == roomBox.minY() + 2) {
                    for (int x = bb.minX(); x <= bb.maxX(); x++) {
                        for (int y = bb.minY(); y <= bb.maxY(); y++) {
                            for (int z = bb.minZ(); z <= bb.maxZ(); z++) {
                                found.add(new BlockPos(x, y, z));
                            }
                        }
                    }
                    return found;
                }
            }
        }
        // Fallback: preserve any open/doorway 2-tall portal along the perimeter wall at door height
        int y0 = roomBox.minY() + 2;
        int y1 = roomBox.minY() + 3;
        for (int x = roomBox.minX(); x <= roomBox.maxX(); x++) {
            for (int z = roomBox.minZ(); z <= roomBox.maxZ(); z++) {
                boolean onWall = (x == roomBox.minX() || x == roomBox.maxX() || z == roomBox.minZ() || z == roomBox.maxZ());
                if (!onWall) continue;
                for (int y = y0; y <= y1; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    var st = level.getBlockState(p);
                    if (st.isAir()
                            || st.is(AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get())
                            || st.is(AetherBlocks.BOSS_DOORWAY_LIGHT_ANGELIC_STONE.get())) {
                        found.add(p);
                    }
                }
            }
        }
        return found;
    }

    private static InteractionResultHolder<ItemStack> fail(Player player, ItemStack stack, String reason) {
        player.displayClientMessage(Component.translatable("message.aether_reforged." + reason), true);
        return InteractionResultHolder.fail(stack);
    }
}
